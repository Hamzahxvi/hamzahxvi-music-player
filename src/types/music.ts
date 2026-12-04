export interface LyricEntry {
  language: string;
  content: string;
}

export interface Track {
  path: string;
  folderRoot: string;
  title: string;
  artist: string;
  album: string;
  genre: string;
  durationMs: number;
  lyrics: string;
  lyricEntries: LyricEntry[];
  coverHash: string | null;
  format: string;
  fileSize: number;
  modifiedMs: number;
  addedAt: number;
  customOrder: number;
  isFavourite: boolean;
}

export interface Playlist {
  id: number;
  name: string;
  description: string;
  coverHash: string | null;
  trackPaths: string[];
  createdAt: number;
}

export interface PlaylistUpdate {
  id: number;
  name: string;
  description: string;
  coverImagePath?: string;
  coverImageBytes?: number[];
  coverImageMime?: string;
  removeCover: boolean;
}

export interface ClipboardImage {
  bytes: number[];
  mime: string;
  previewUrl: string;
}

export interface LibrarySnapshot {
  folders: string[];
  tracks: Track[];
  playlists: Playlist[];
}

export type RepeatMode = "off" | "all" | "one";

export interface PlaybackState {
  currentPath: string | null;
  isPlaying: boolean;
  positionMs: number;
  durationMs: number;
  volume: number;
  shuffle: boolean;
  repeatMode: RepeatMode;
  queueLen: number;
}

export interface PlaybackPosition {
  positionMs: number;
  durationMs: number;
  isPlaying: boolean;
}

export interface TagUpdate {
  path: string;
  title?: string;
  artist?: string;
  album?: string;
  genre?: string;
  lyrics?: string;
  lyricEntries?: LyricEntry[];
  coverImagePath?: string;
  coverImageBytes?: number[];
  coverImageMime?: string;
}

export interface BatchTagUpdate {
  paths: string[];
  artist?: string;
  album?: string;
  genre?: string;
}

export interface DownloaderStatus {
  ytDlpInstalled: boolean;
  ytDlpPath: string | null;
  ytDlpVersion: string | null;
  ffmpegInstalled: boolean;
  ffmpegPath: string | null;
  downloadFolder: string;
}

export type DownloadJobStatus =
  | "queued"
  | "downloading"
  | "converting"
  | "completed"
  | "failed";

export interface DownloadJob {
  id: string;
  url: string;
  title: string | null;
  quality: string;
  status: DownloadJobStatus;
  progress: number;
  detail: string;
  outputPath: string | null;
  error: string | null;
}

export interface DownloadRequest {
  urls: string[];
  quality: string;
  allowPlaylist: boolean;
}

export interface SongSearchCandidate {
  id: string;
  title: string;
  channel: string;
  durationSecs: number;
  url: string;
  thumbnail: string | null;
  isOfficialTopic: boolean;
}

export interface SongSearchResponse {
  query: string;
  candidates: SongSearchCandidate[];
  filteredOutCount: number;
}

export interface SetupProgressEvent {
  active: boolean;
  message: string;
  error: string | null;
}

export interface OnlineLyricResult {
  id: number;
  trackName: string;
  artistName: string;
  albumName: string;
  durationSecs: number;
  detectedLanguage: string;
  lyrics: string;
}

export interface TranslateLyricsResult {
  translatedText: string;
  romanizedText: string | null;
  detectedSourceLang: string;
}

export interface BatchFetchLyricsRequest {
  paths: string[];
  overwriteExisting: boolean;
  translateToCode?: string;
  translateToLabel?: string;
  includeRomaji: boolean;
}

export interface BatchFetchLyricsSummary {
  updatedTracks: Track[];
  fetchedCount: number;
  skippedCount: number;
  notFoundCount: number;
}

export interface SyncExportSummary {
  filePath: string;
  favouritesCount: number;
  playlistsCount: number;
  tracksOrderedCount: number;
}

export interface SyncImportSummary {
  snapshot: LibrarySnapshot;
  favouritesRestored: number;
  playlistsMerged: number;
  tracksMatched: number;
  tracksUnmatched: number;
}

export interface WifiSyncStatus {
  running: boolean;
  ip: string;
  port: number;
  pin: string;
  pcName: string;
  trackCount: number;
}

export type LibraryView =
  | { type: "home" }
  | { type: "all" }
  | { type: "favourites" }
  | { type: "downloads" }
  | { type: "folder"; path: string }
  | { type: "playlist"; id: number };

export interface FolderTreeNode {
  name: string;
  fullPath: string;
  isRoot: boolean;
  trackCount: number;
  children: FolderTreeNode[];
}

export type SortField =
  | "custom"
  | "title"
  | "recent"
  | "listens"
  | "artist"
  | "album"
  | "duration";
export type SortDirection = "asc" | "desc";
