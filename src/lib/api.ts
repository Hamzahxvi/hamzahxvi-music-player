import { invoke } from "@tauri-apps/api/core";
import { listen, type UnlistenFn } from "@tauri-apps/api/event";
import { open } from "@tauri-apps/plugin-dialog";

import type {
  BatchFetchLyricsRequest,
  BatchFetchLyricsSummary,
  BatchTagUpdate,
  ClipboardImage,
  DownloadJob,
  DownloadRequest,
  DownloaderStatus,
  LibrarySnapshot,
  OnlineLyricResult,
  PlaybackPosition,
  PlaybackState,
  Playlist,
  PlaylistUpdate,
  RepeatMode,
  SetupProgressEvent,
  SongSearchResponse,
  SyncExportSummary,
  SyncImportSummary,
  TagUpdate,
  Track,
  TranslateLyricsResult,
  WifiSyncStatus,
} from "../types/music";

const isWindows =
  typeof navigator !== "undefined" && /windows/i.test(navigator.userAgent);

export function getCoverUrl(coverHash: string | null | undefined): string | null {
  if (!coverHash) return null;
  const encoded = encodeURIComponent(coverHash);
  return isWindows ? `http://cover.localhost/${encoded}` : `cover://localhost/${encoded}`;
}

export async function pickMusicFolder(title = "Select Music Folder"): Promise<string | null> {
  const selected = await open({
    directory: true,
    multiple: false,
    title,
  });
  return typeof selected === "string" ? selected : null;
}

export async function pickCoverImage(): Promise<string | null> {
  const selected = await open({
    directory: false,
    multiple: false,
    title: "Select Cover Image",
    filters: [
      {
        name: "Images",
        extensions: ["jpg", "jpeg", "png", "gif", "bmp", "webp"],
      },
    ],
  });
  return typeof selected === "string" ? selected : null;
}

export async function readCoverImageFile(path: string): Promise<ClipboardImage> {
  const [bytes, mime] = await invoke<[number[], string]>("read_image_file", { path });
  const blob = new Blob([new Uint8Array(bytes)], { type: mime || "image/png" });
  return blobToClipboardImage(blob);
}

const LOFTY_SAFE_MIMES = new Set([
  "image/png",
  "image/jpeg",
  "image/jpg",
  "image/gif",
  "image/bmp",
]);

function blobToDataUrl(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => reject(reader.error ?? new Error("Failed to read image"));
    reader.readAsDataURL(blob);
  });
}

async function convertBlobToPng(blob: Blob): Promise<Blob> {
  const bitmap = await createImageBitmap(blob);
  const canvas = document.createElement("canvas");
  canvas.width = bitmap.width;
  canvas.height = bitmap.height;
  const ctx = canvas.getContext("2d");
  if (!ctx) throw new Error("Canvas 2D context unavailable");
  ctx.drawImage(bitmap, 0, 0);
  bitmap.close();
  return new Promise((resolve, reject) => {
    canvas.toBlob(
      (out) => (out ? resolve(out) : reject(new Error("Failed to encode PNG"))),
      "image/png"
    );
  });
}

export async function blobToClipboardImage(blob: Blob): Promise<ClipboardImage> {
  const normalizedBlob = LOFTY_SAFE_MIMES.has(blob.type.toLowerCase())
    ? blob
    : await convertBlobToPng(blob);
  const buffer = await normalizedBlob.arrayBuffer();
  const bytes = Array.from(new Uint8Array(buffer));
  const previewUrl = await blobToDataUrl(normalizedBlob);
  return {
    bytes,
    mime: normalizedBlob.type || "image/png",
    previewUrl,
  };
}

export async function readImageFromClipboard(): Promise<ClipboardImage | null> {
  if (!navigator.clipboard || !navigator.clipboard.read) {
    throw new Error("Clipboard image read API is unavailable. Try pressing Ctrl+V.");
  }
  const items = await navigator.clipboard.read();
  for (const item of items) {
    const imageType = item.types.find((t) => t.startsWith("image/"));
    if (imageType) {
      const blob = await item.getType(imageType);
      return blobToClipboardImage(blob);
    }
  }
  return null;
}

export async function extractImageFromClipboardData(
  data: DataTransfer | null
): Promise<ClipboardImage | null> {
  if (!data) return null;
  for (const item of Array.from(data.items)) {
    if (item.type.startsWith("image/")) {
      const file = item.getAsFile();
      if (file) {
        return blobToClipboardImage(file);
      }
    }
  }
  return null;
}

export const api = {
  getLibrary: () => invoke<LibrarySnapshot>("get_library"),
  addMusicFolder: (path: string) => invoke<LibrarySnapshot>("add_music_folder", { path }),
  removeMusicFolder: (path: string) => invoke<LibrarySnapshot>("remove_music_folder", { path }),
  rescanLibrary: () => invoke<LibrarySnapshot>("rescan_library"),

  toggleFavourite: (path: string) => invoke<boolean>("toggle_favourite", { path }),

  createPlaylist: (name: string) => invoke<Playlist>("create_playlist", { name }),
  renamePlaylist: (id: number, name: string) => invoke<void>("rename_playlist", { id, name }),
  updatePlaylistDetails: (update: PlaylistUpdate) =>
    invoke<Playlist>("update_playlist_details", { update }),
  deletePlaylist: (id: number) => invoke<void>("delete_playlist", { id }),
  addTracksToPlaylist: (playlistId: number, paths: string[]) =>
    invoke<void>("add_tracks_to_playlist", { playlistId, paths }),
  removeTrackFromPlaylist: (playlistId: number, path: string) =>
    invoke<void>("remove_track_from_playlist", { playlistId, path }),

  reorderFolders: (paths: string[]) => invoke<void>("reorder_folders", { paths }),
  reorderPlaylists: (ids: number[]) => invoke<void>("reorder_playlists", { ids }),
  reorderTracks: (paths: string[]) => invoke<void>("reorder_tracks", { paths }),
  reorderPlaylistTracks: (playlistId: number, paths: string[]) =>
    invoke<void>("reorder_playlist_tracks", { playlistId, paths }),

  saveTrackTags: (update: TagUpdate) => invoke<Track>("save_track_tags", { update }),
  batchSaveTags: (update: BatchTagUpdate) => invoke<Track[]>("batch_save_tags", { update }),

  // Online Lyrics & Translation
  searchOnlineLyrics: (
    title: string,
    artist: string,
    album: string,
    durationMs: number
  ) =>
    invoke<OnlineLyricResult[]>("search_online_lyrics", {
      title,
      artist,
      album,
      durationMs,
    }),
  translateLyrics: (text: string, targetLangCode: string) =>
    invoke<TranslateLyricsResult>("translate_lyrics", { text, targetLangCode }),
  batchFetchLyrics: (request: BatchFetchLyricsRequest) =>
    invoke<BatchFetchLyricsSummary>("batch_fetch_lyrics", { request }),

  // MP3 Downloader & Downloaded Song Management
  getDownloaderStatus: () => invoke<DownloaderStatus>("get_downloader_status"),
  setDownloadFolder: (path: string) => invoke<DownloaderStatus>("set_download_folder", { path }),
  installDownloaderTools: () => invoke<DownloaderStatus>("install_downloader_tools"),
  updateYtDlp: () => invoke<string>("update_yt_dlp"),
  searchSongsForDownload: (query: string, avoidMvLiveCover: boolean) =>
    invoke<SongSearchResponse>("search_songs_for_download", {
      query,
      avoidMvLiveCover,
    }),
  getSongPreviewUrl: (url: string) =>
    invoke<string>("get_song_preview_url", { url }),
  enqueueMp3Downloads: (request: DownloadRequest) =>
    invoke<DownloadJob[]>("enqueue_mp3_downloads", { request }),
  getDownloadJobs: () => invoke<DownloadJob[]>("get_download_jobs"),
  clearFinishedDownloads: () => invoke<DownloadJob[]>("clear_finished_downloads"),
  revealInExplorer: (path: string) => invoke<void>("reveal_in_explorer", { path }),
  openFolderInExplorer: (path: string) => invoke<void>("open_folder_in_explorer", { path }),
  moveTrackToFolder: (trackPath: string, destFolder: string) =>
    invoke<LibrarySnapshot>("move_track_to_folder", { trackPath, destFolder }),
  deleteTrackFile: (trackPath: string) =>
    invoke<LibrarySnapshot>("delete_track_file", { trackPath }),

  // Portable Cross-Device Library Sync (Wi-Fi Sync + File Backup)
  getWifiSyncStatus: () => invoke<WifiSyncStatus>("get_wifi_sync_status"),
  startWifiSync: () => invoke<WifiSyncStatus>("start_wifi_sync"),
  stopWifiSync: () => invoke<WifiSyncStatus>("stop_wifi_sync"),
  getSyncFolder: () => invoke<string | null>("get_sync_folder"),
  setSyncFolder: (path: string) => invoke<string>("set_sync_folder", { path }),
  exportSyncBundle: (folder: string) =>
    invoke<SyncExportSummary>("export_sync_bundle", { folder }),
  importSyncBundle: (folder: string) =>
    invoke<SyncImportSummary>("import_sync_bundle", { folder }),

  // Playback
  playTrack: (path: string, queue: string[]) => invoke<void>("play_track", { path, queue }),
  playNext: (path: string) => invoke<void>("play_next", { path }),
  addToQueue: (path: string) => invoke<void>("add_to_queue", { path }),
  restorePlayback: (
    path: string,
    queue: string[],
    positionMs: number,
    volume: number,
    shuffle: boolean,
    repeatMode: RepeatMode
  ) =>
    invoke<void>("restore_playback", {
      path,
      queue,
      positionMs: Math.round(positionMs),
      volume,
      shuffle,
      repeatMode,
    }),
  checkWindowsUpdate: () =>
    invoke<{
      currentVersion: string;
      remoteVersion: string;
      updateAvailable: boolean;
      downloadUrl: string;
      assetUpdatedAt: string | null;
    }>("check_windows_update"),
  downloadAndRunInstaller: (url: string) =>
    invoke<string>("download_and_run_installer", { url }),
  openExternalUrl: (url: string) => invoke<void>("open_external_url", { url }),
  togglePlayPause: () => invoke<void>("toggle_play_pause"),
  seekTrack: (positionMs: number) =>
    invoke<void>("seek_track", { positionMs: Math.round(positionMs) }),
  nextTrack: () => invoke<void>("next_track"),
  previousTrack: () => invoke<void>("previous_track"),
  setVolume: (volume: number) => invoke<void>("set_volume", { volume }),
  setShuffle: (shuffle: boolean) => invoke<void>("set_shuffle", { shuffle }),
  setRepeatMode: (mode: RepeatMode) => invoke<void>("set_repeat_mode", { mode }),
  getPlaybackState: () => invoke<PlaybackState>("get_playback_state"),

  // Events
  onPlaybackState: (cb: (state: PlaybackState) => void): Promise<UnlistenFn> =>
    listen<PlaybackState>("playback-state", (e) => cb(e.payload)),
  onPlaybackPosition: (cb: (pos: PlaybackPosition) => void): Promise<UnlistenFn> =>
    listen<PlaybackPosition>("playback-position", (e) => cb(e.payload)),
  onLibraryUpdated: (cb: (snapshot: LibrarySnapshot) => void): Promise<UnlistenFn> =>
    listen<LibrarySnapshot>("library-updated", (e) => cb(e.payload)),
  onDownloadJobs: (cb: (jobs: DownloadJob[]) => void): Promise<UnlistenFn> =>
    listen<DownloadJob[]>("download-jobs", (e) => cb(e.payload)),
  onDownloaderSetup: (cb: (ev: SetupProgressEvent) => void): Promise<UnlistenFn> =>
    listen<SetupProgressEvent>("downloader-setup", (e) => cb(e.payload)),
};
