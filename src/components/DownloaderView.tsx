import React, { useEffect, useMemo, useRef, useState } from "react";
import {
  AlertCircle,
  Check,
  CheckCircle2,
  ChevronDown,
  Download,
  ExternalLink,
  Folder,
  FolderInput,
  FolderOpen,
  Heart,
  ListPlus,
  Loader2,
  Music2,
  Play,
  RefreshCw,
  Search,
  ShieldCheck,
  Square,
  Trash2,
  Volume2,
  Wrench,
  X,
} from "lucide-react";

import type {
  DownloadJob,
  DownloaderStatus,
  Playlist,
  SetupProgressEvent,
  SongSearchCandidate,
  SongSearchResponse,
  Track,
} from "../types/music";
import { api, getCoverUrl, pickMusicFolder } from "../lib/api";
import {
  formatDuration,
  formatFileSize,
  getFolderDisplayName,
  normalizePath,
} from "../lib/format";
import { PlaylistMenu } from "./PlaylistMenu";

interface DownloaderViewProps {
  status: DownloaderStatus | null;
  jobs: DownloadJob[];
  setupProgress: SetupProgressEvent | null;
  libraryFolders: string[];
  downloadedTracks: Track[];
  currentPlayingPath: string | null;
  isPlaying: boolean;
  selectedPaths: Set<string>;
  playlists: Playlist[];
  onRefreshStatus: () => Promise<void>;
  onChangeDownloadFolder: (path: string) => Promise<void>;
  onInstallTools: () => Promise<void>;
  onUpdateYtDlp: () => Promise<string>;
  onEnqueueDownloads: (urls: string[], quality: string, allowPlaylist: boolean) => Promise<void>;
  onClearFinishedJobs: () => Promise<void>;
  onSelectTrack: (
    path: string,
    index: number,
    modifiers: { ctrl: boolean; shift: boolean }
  ) => void;
  onPlayTrack: (track: Track) => void;
  onEditTrackDetails: (paths: string[]) => void;
  onOpenTrackLyrics: (path: string) => void;
  onToggleFavourite: (path: string) => void;
  onAddToPlaylist: (playlistId: number, paths: string[]) => Promise<void>;
  onCreatePlaylistAndAdd: (name: string, paths: string[]) => Promise<void>;
  onMoveTrack: (trackPath: string, destFolder: string) => Promise<void>;
  onDeleteTrack: (trackPath: string) => Promise<void>;
}

const MP3_QUALITIES = [
  { value: "best", label: "Best MP3 (V0)" },
  { value: "320k", label: "320 kbps MP3" },
  { value: "256k", label: "256 kbps MP3" },
  { value: "192k", label: "192 kbps MP3" },
  { value: "128k", label: "128 kbps MP3" },
];

export const DownloaderView: React.FC<DownloaderViewProps> = ({
  status,
  jobs,
  setupProgress,
  libraryFolders,
  downloadedTracks,
  currentPlayingPath,
  isPlaying,
  selectedPaths,
  playlists,
  onChangeDownloadFolder,
  onInstallTools,
  onUpdateYtDlp,
  onEnqueueDownloads,
  onClearFinishedJobs,
  onSelectTrack,
  onPlayTrack,
  onEditTrackDetails,
  onOpenTrackLyrics,
  onToggleFavourite,
  onAddToPlaylist,
  onCreatePlaylistAndAdd,
  onMoveTrack,
  onDeleteTrack,
}) => {
  const [urlInput, setUrlInput] = useState("");
  const [quality, setQuality] = useState("best");
  const [allowPlaylist, setAllowPlaylist] = useState(false);
  const [avoidMvLiveCover, setAvoidMvLiveCover] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [searchingSong, setSearchingSong] = useState(false);
  const [searchModal, setSearchModal] = useState<SongSearchResponse | null>(null);
  const [selectedCandidateId, setSelectedCandidateId] = useState<string | null>(null);
  const [installing, setInstalling] = useState(false);
  const [updatingYtDlp, setUpdatingYtDlp] = useState(false);
  const [notice, setNotice] = useState<{ type: "info" | "error"; text: string } | null>(
    null
  );
  const [confirmDeletePath, setConfirmDeletePath] = useState<string | null>(null);
  const [movedJobFolders, setMovedJobFolders] = useState<Record<string, string>>({});
  const [moveMenu, setMoveMenu] = useState<{
    x: number;
    y: number;
    trackPath: string;
    jobId?: string;
  } | null>(null);
  const moveMenuRef = useRef<HTMLDivElement>(null);
  const [menuState, setMenuState] = useState<{
    x: number;
    y: number;
    paths: string[];
    showTrackActions: boolean;
  } | null>(null);

  // Close Move-to folder menu on outside click or Escape
  useEffect(() => {
    if (!moveMenu) return;
    const onPointerDown = (e: MouseEvent) => {
      if (moveMenuRef.current && !moveMenuRef.current.contains(e.target as Node)) {
        setMoveMenu(null);
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setMoveMenu(null);
    };
    window.addEventListener("mousedown", onPointerDown);
    window.addEventListener("keydown", onKeyDown);
    return () => {
      window.removeEventListener("mousedown", onPointerDown);
      window.removeEventListener("keydown", onKeyDown);
    };
  }, [moveMenu]);

  // Library folders excluding the current Downloads folder
  const targetMoveFolders = useMemo(() => {
    const dlNorm = status?.downloadFolder ? normalizePath(status.downloadFolder) : "";
    return libraryFolders.filter((f) => normalizePath(f) !== dlNorm);
  }, [libraryFolders, status?.downloadFolder]);

  // Song preview audio state inside Confirm Download modal
  const previewAudioRef = useRef<HTMLAudioElement | null>(null);
  const previewUrlCacheRef = useRef<Map<string, string>>(new Map());
  const [previewState, setPreviewState] = useState<{
    candidateId: string;
    status: "loading" | "playing" | "error";
    error?: string;
  } | null>(null);

  const stopPreview = () => {
    if (previewAudioRef.current) {
      previewAudioRef.current.pause();
      previewAudioRef.current.src = "";
      previewAudioRef.current = null;
    }
    setPreviewState(null);
  };

  useEffect(() => {
    if (!searchModal) {
      stopPreview();
    }
    return () => {
      stopPreview();
    };
  }, [searchModal]);

  const handleTogglePreview = async (cand: SongSearchCandidate) => {
    if (previewState?.candidateId === cand.id && previewState.status !== "error") {
      stopPreview();
      return;
    }
    stopPreview();
    setSelectedCandidateId(cand.id);
    setPreviewState({ candidateId: cand.id, status: "loading" });

    try {
      // Pause main library player if currently playing so preview doesn't overlap
      if (isPlaying) {
        api.togglePlayPause().catch(() => {});
      }
      let streamUrl = previewUrlCacheRef.current.get(cand.id);
      if (!streamUrl) {
        streamUrl = await api.getSongPreviewUrl(cand.url);
        previewUrlCacheRef.current.set(cand.id, streamUrl);
      }

      const audio = new Audio(streamUrl);
      audio.volume = 0.85;
      audio.onended = () => setPreviewState(null);
      audio.onerror = () =>
        setPreviewState({
          candidateId: cand.id,
          status: "error",
          error: "Preview stream could not be played",
        });
      previewAudioRef.current = audio;
      await audio.play();
      setPreviewState({ candidateId: cand.id, status: "playing" });
    } catch (err) {
      setPreviewState({
        candidateId: cand.id,
        status: "error",
        error: err instanceof Error ? err.message : String(err),
      });
    }
  };

  const parsedLines = useMemo(() => {
    const seen = new Set<string>();
    return urlInput
      .split(/\r?\n/)
      .map((line) => line.trim())
      .filter((line) => {
        if (!line || seen.has(line)) return false;
        seen.add(line);
        return true;
      });
  }, [urlInput]);

  const isUrlInput = useMemo(
    () =>
      parsedLines.length > 0 &&
      parsedLines.every((line) => /^https?:\/\//i.test(line)),
    [parsedLines]
  );

  const isSongSearchMode = parsedLines.length > 0 && !isUrlInput;

  const toolsReady = Boolean(status?.ytDlpInstalled && status?.ffmpegInstalled);
  const hasFinishedJobs = jobs.some(
    (j) => j.status === "completed" || j.status === "failed"
  );

  const handleDownloadSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (parsedLines.length === 0 || !toolsReady) return;
    setNotice(null);

    // Song name search mode -> show confirmation popup with filtered studio results
    if (isSongSearchMode) {
      const query = parsedLines.join(" ");
      setSearchingSong(true);
      try {
        const res = await api.searchSongsForDownload(query, avoidMvLiveCover);
        setSearchModal(res);
        setSelectedCandidateId(res.candidates[0]?.id ?? null);
      } catch (err) {
        setNotice({
          type: "error",
          text: err instanceof Error ? err.message : String(err),
        });
      } finally {
        setSearchingSong(false);
      }
      return;
    }

    // Direct URL(s) download mode
    setSubmitting(true);
    try {
      await onEnqueueDownloads(parsedLines, quality, allowPlaylist);
      setUrlInput("");
    } catch (err) {
      setNotice({
        type: "error",
        text: err instanceof Error ? err.message : String(err),
      });
    } finally {
      setSubmitting(false);
    }
  };

  const handleConfirmCandidateDownload = async (candidate: SongSearchCandidate) => {
    setSubmitting(true);
    setNotice(null);
    try {
      await onEnqueueDownloads([candidate.url], quality, false);
      setSearchModal(null);
      setSelectedCandidateId(null);
      setUrlInput("");
    } catch (err) {
      setNotice({
        type: "error",
        text: err instanceof Error ? err.message : String(err),
      });
    } finally {
      setSubmitting(false);
    }
  };

  const handlePickDownloadFolder = async () => {
    const picked = await pickMusicFolder("Select MP3 Downloads Folder");
    if (!picked) return;
    try {
      await onChangeDownloadFolder(picked);
      setNotice({ type: "info", text: `Downloads folder updated to ${picked}` });
    } catch (err) {
      setNotice({
        type: "error",
        text: err instanceof Error ? err.message : String(err),
      });
    }
  };

  const handleInstall = async () => {
    setInstalling(true);
    setNotice(null);
    try {
      await onInstallTools();
      setNotice({ type: "info", text: "yt-dlp and ffmpeg installed successfully." });
    } catch (err) {
      setNotice({
        type: "error",
        text: err instanceof Error ? err.message : String(err),
      });
    } finally {
      setInstalling(false);
    }
  };

  const handleUpdate = async () => {
    setUpdatingYtDlp(true);
    setNotice(null);
    try {
      const msg = await onUpdateYtDlp();
      setNotice({ type: "info", text: msg });
    } catch (err) {
      setNotice({
        type: "error",
        text: err instanceof Error ? err.message : String(err),
      });
    } finally {
      setUpdatingYtDlp(false);
    }
  };

  const executeMoveToFolder = async (
    trackPath: string,
    destFolder: string,
    jobId?: string
  ) => {
    setMoveMenu(null);
    try {
      await onMoveTrack(trackPath, destFolder);
      const folderName = getFolderDisplayName(destFolder);
      if (jobId) {
        setMovedJobFolders((prev) => ({ ...prev, [jobId]: folderName }));
      }
      setNotice({ type: "info", text: `Moved track to ${folderName}` });
    } catch (err) {
      setNotice({
        type: "error",
        text: err instanceof Error ? err.message : String(err),
      });
    }
  };

  const handleBrowseAndMove = async (trackPath: string, jobId?: string) => {
    setMoveMenu(null);
    const dest = await pickMusicFolder("Move MP3 to Folder");
    if (!dest) return;
    await executeMoveToFolder(trackPath, dest, jobId);
  };

  return (
    <div className="flex-1 overflow-y-auto p-5 space-y-5 bg-slate-950">
      {/* Tools & Folder Status Card */}
      <div className="rounded-lg bg-slate-900/75 border border-slate-800/90 p-4 space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2 text-xs">
            <span className="font-semibold text-slate-200">MP3 Audio Downloader</span>
            <span className="px-2 py-0.5 rounded bg-teal-500/15 text-teal-300 border border-teal-500/30 text-[11px] font-medium">
              MP3 Only
            </span>
            <span
              className={`px-2 py-0.5 rounded text-[11px] border ${
                status?.ytDlpInstalled
                  ? "bg-emerald-500/10 text-emerald-300 border-emerald-500/30"
                  : "bg-amber-500/10 text-amber-300 border-amber-500/30"
              }`}
            >
              yt-dlp {status?.ytDlpInstalled ? status.ytDlpVersion ?? "ready" : "missing"}
            </span>
            <span
              className={`px-2 py-0.5 rounded text-[11px] border ${
                status?.ffmpegInstalled
                  ? "bg-emerald-500/10 text-emerald-300 border-emerald-500/30"
                  : "bg-amber-500/10 text-amber-300 border-amber-500/30"
              }`}
            >
              ffmpeg {status?.ffmpegInstalled ? "ready" : "missing"}
            </span>
          </div>

          <div className="flex items-center gap-2">
            {!toolsReady ? (
              <button
                type="button"
                onClick={handleInstall}
                disabled={installing}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-xs font-medium bg-teal-500 hover:bg-teal-400 text-slate-950 disabled:opacity-60 transition-colors cursor-pointer"
              >
                {installing ? (
                  <Loader2 className="w-3.5 h-3.5 animate-spin" />
                ) : (
                  <Wrench className="w-3.5 h-3.5" />
                )}
                <span>
                  {installing ? "Installing Tools..." : "Install Tools (yt-dlp + ffmpeg)"}
                </span>
              </button>
            ) : (
              <button
                type="button"
                onClick={handleUpdate}
                disabled={updatingYtDlp}
                className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-md text-xs bg-slate-800 hover:bg-slate-700 text-slate-300 border border-slate-700/80 transition-colors disabled:opacity-50 cursor-pointer"
                title="Update yt-dlp to latest release"
              >
                <RefreshCw
                  className={`w-3 h-3 ${updatingYtDlp ? "animate-spin text-teal-400" : ""}`}
                />
                <span>{updatingYtDlp ? "Updating..." : "Update yt-dlp"}</span>
              </button>
            )}
          </div>
        </div>

        {setupProgress?.active && (
          <div className="flex items-center gap-2 px-3 py-2 rounded-md bg-teal-500/10 border border-teal-500/30 text-xs text-teal-300">
            <Loader2 className="w-3.5 h-3.5 animate-spin shrink-0" />
            <span>{setupProgress.message}</span>
          </div>
        )}

        {/* Dedicated Downloads Folder Row */}
        <div className="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-slate-800/80">
          <div className="flex items-center gap-2 min-w-0 text-xs">
            <FolderOpen className="w-4 h-4 text-teal-400 shrink-0" />
            <span className="text-slate-400 shrink-0">Downloads Folder:</span>
            <span
              className="text-slate-200 font-mono text-[11px] truncate"
              title={status?.downloadFolder}
            >
              {status?.downloadFolder ?? "Loading..."}
            </span>
          </div>
          <div className="flex items-center gap-1.5 shrink-0">
            <button
              type="button"
              onClick={handlePickDownloadFolder}
              className="px-2.5 py-1 rounded text-xs bg-slate-800 hover:bg-slate-700 text-slate-200 border border-slate-700/80 transition-colors cursor-pointer"
            >
              Change Folder
            </button>
            <button
              type="button"
              onClick={() =>
                status?.downloadFolder &&
                api.openFolderInExplorer(status.downloadFolder).catch(console.error)
              }
              className="p-1.5 rounded bg-slate-800 hover:bg-slate-700 text-slate-300 border border-slate-700/80 transition-colors cursor-pointer"
              title="Open downloads folder in Windows Explorer"
            >
              <ExternalLink className="w-3.5 h-3.5" />
            </button>
          </div>
        </div>
      </div>

      {notice && (
        <div
          className={`px-3.5 py-2 rounded-md text-xs flex items-center justify-between gap-3 border ${
            notice.type === "error"
              ? "bg-rose-500/10 border-rose-500/30 text-rose-300"
              : "bg-teal-500/10 border-teal-500/30 text-teal-300"
          }`}
        >
          <div className="flex items-center gap-2 min-w-0">
            {notice.type === "error" ? (
              <AlertCircle className="w-4 h-4 shrink-0" />
            ) : (
              <CheckCircle2 className="w-4 h-4 shrink-0" />
            )}
            <span className="truncate">{notice.text}</span>
          </div>
          <button
            type="button"
            onClick={() => setNotice(null)}
            className="text-slate-400 hover:text-slate-100 cursor-pointer"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>
      )}

      {/* Reclip-style Song Search OR Bulk URL Box (MP3 Only) */}
      <form
        onSubmit={handleDownloadSubmit}
        className="rounded-lg bg-slate-900/75 border border-slate-800/90 p-4 space-y-3"
      >
        <div className="flex items-center justify-between gap-2">
          <label className="text-xs font-medium text-slate-200">
            Type a song name to search, or paste URLs (one per line for bulk MP3 download)
          </label>
          {parsedLines.length > 0 && (
            <span className="text-[11px] text-teal-400 font-medium tabular-nums shrink-0">
              {isSongSearchMode
                ? "Song search mode"
                : `${parsedLines.length} unique ${parsedLines.length === 1 ? "URL" : "URLs"}`}
            </span>
          )}
        </div>

        <textarea
          value={urlInput}
          onChange={(e) => setUrlInput(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === "Enter" && !e.shiftKey && isSongSearchMode && parsedLines.length === 1) {
              e.preventDefault();
              void handleDownloadSubmit(e);
            }
          }}
          rows={3}
          placeholder="e.g. au revoir malice mizer&#10;or paste https://www.youtube.com/watch?v=... (one per line)"
          className="w-full px-3 py-2 rounded-md bg-slate-950 border border-slate-800 text-xs text-slate-100 placeholder-slate-600 focus:outline-none focus:border-teal-500/60 resize-y font-mono"
        />

        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-3.5">
            <div className="flex items-center gap-2 text-xs">
              <span className="text-slate-400">Quality:</span>
              <select
                value={quality}
                onChange={(e) => setQuality(e.target.value)}
                className="px-2.5 py-1.5 rounded-md bg-slate-950 border border-slate-800 text-xs text-slate-200 focus:outline-none focus:border-teal-500/60"
              >
                {MP3_QUALITIES.map((q) => (
                  <option key={q.value} value={q.value}>
                    {q.label}
                  </option>
                ))}
              </select>
            </div>

            <label
              className="inline-flex items-center gap-1.5 text-xs text-slate-300 cursor-pointer"
              title="Automatically hides Music Videos, Concerts/Live performances, Covers, Karaoke & Nightcore when searching by song name"
            >
              <input
                type="checkbox"
                checked={avoidMvLiveCover}
                onChange={(e) => setAvoidMvLiveCover(e.target.checked)}
                className="accent-teal-500 rounded"
              />
              <span>Avoid MV, Concert & Covers</span>
            </label>

            {!isSongSearchMode && (
              <label className="inline-flex items-center gap-1.5 text-xs text-slate-400 cursor-pointer">
                <input
                  type="checkbox"
                  checked={allowPlaylist}
                  onChange={(e) => setAllowPlaylist(e.target.checked)}
                  className="accent-teal-500 rounded"
                />
                <span>Allow full playlist URLs</span>
              </label>
            )}
          </div>

          <button
            type="submit"
            disabled={!toolsReady || parsedLines.length === 0 || submitting || searchingSong}
            className="inline-flex items-center gap-2 px-4 py-1.5 rounded-md text-xs font-medium bg-teal-500 hover:bg-teal-400 text-slate-950 disabled:bg-slate-800 disabled:text-slate-500 transition-colors cursor-pointer"
          >
            {searchingSong || submitting ? (
              <Loader2 className="w-3.5 h-3.5 animate-spin" />
            ) : isSongSearchMode ? (
              <Search className="w-3.5 h-3.5" />
            ) : (
              <Download className="w-3.5 h-3.5" />
            )}
            <span>
              {searchingSong
                ? "Searching..."
                : isSongSearchMode
                ? "Search Song"
                : `Download MP3${parsedLines.length > 1 ? ` (${parsedLines.length})` : ""}`}
            </span>
          </button>
        </div>
      </form>

      {/* Active Download Queue */}
      {jobs.length > 0 && (
        <div className="rounded-lg bg-slate-900/75 border border-slate-800/90 overflow-hidden">
          <div className="px-4 py-2.5 border-b border-slate-800/80 flex items-center justify-between">
            <span className="text-xs font-semibold text-slate-200">
              Download Queue ({jobs.length})
            </span>
            {hasFinishedJobs && (
              <button
                type="button"
                onClick={onClearFinishedJobs}
                className="text-[11px] text-slate-400 hover:text-slate-200 cursor-pointer"
              >
                Clear finished
              </button>
            )}
          </div>
          <div className="divide-y divide-slate-800/60 max-h-56 overflow-y-auto">
            {jobs.map((job) => (
              <div key={job.id} className="px-4 py-2.5 space-y-1.5">
                <div className="flex items-center justify-between gap-3 text-xs">
                  <div className="min-w-0 flex-1">
                    <p className="text-slate-200 font-medium truncate">
                      {job.title ?? job.url}
                    </p>
                    <p className="text-[11px] text-slate-500 truncate">
                      {job.error ? job.error : job.detail}
                    </p>
                  </div>
                  <div className="flex items-center gap-2 shrink-0">
                    {job.status === "completed" && job.outputPath && (
                      movedJobFolders[job.id] ? (
                        <span className="px-2 py-0.5 rounded bg-slate-800 text-teal-300 border border-slate-700 text-[10px] font-medium">
                          Moved to {movedJobFolders[job.id]}
                        </span>
                      ) : (
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setMoveMenu({
                              x: e.clientX,
                              y: e.clientY,
                              trackPath: job.outputPath!,
                              jobId: job.id,
                            });
                          }}
                          className="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] font-medium bg-slate-800 hover:bg-slate-700 text-teal-300 border border-slate-700/80 transition-colors cursor-pointer"
                          title="Move downloaded MP3 to a library folder"
                        >
                          <FolderInput className="w-3 h-3" />
                          <span>Move to...</span>
                          <ChevronDown className="w-3 h-3 text-slate-400" />
                        </button>
                      )
                    )}
                    <span
                      className={`px-2 py-0.5 rounded text-[10px] font-semibold uppercase tracking-wider shrink-0 ${
                        job.status === "completed"
                          ? "bg-emerald-500/15 text-emerald-300"
                          : job.status === "failed"
                          ? "bg-rose-500/15 text-rose-300"
                          : "bg-teal-500/15 text-teal-300"
                      }`}
                    >
                      {job.status}
                    </span>
                  </div>
                </div>

                {(job.status === "downloading" || job.status === "converting") && (
                  <div className="w-full h-1 rounded-full bg-slate-800 overflow-hidden">
                    <div
                      className="h-full bg-teal-400 transition-all duration-200"
                      style={{ width: `${Math.round(job.progress)}%` }}
                    />
                  </div>
                )}
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Downloaded Songs Management List */}
      <div className="rounded-lg bg-slate-900/60 border border-slate-800/90 overflow-hidden">
        <div className="px-4 py-3 border-b border-slate-800/80 flex items-center justify-between">
          <div>
            <h3 className="text-xs font-semibold text-slate-100">
              Downloaded Songs ({downloadedTracks.length})
            </h3>
            <p className="text-[11px] text-slate-500">
              Click a track to edit tags & multi-language lyrics, double-click to play, or
              move/delete files.
            </p>
          </div>
        </div>

        {downloadedTracks.length === 0 ? (
          <div className="p-8 text-center">
            <Music2 className="w-8 h-8 text-slate-700 mx-auto mb-2" />
            <p className="text-xs text-slate-400">No downloaded MP3s yet</p>
            <p className="text-[11px] text-slate-500 mt-1">
              Songs downloaded above are automatically saved to your Downloads folder and
              appear here ready to play & manage.
            </p>
          </div>
        ) : (
          <div className="divide-y divide-slate-800/60">
            {downloadedTracks.map((track, idx) => {
              const isCurrent = currentPlayingPath === track.path;
              const isSelected = selectedPaths.has(track.path);
              const coverUrl = getCoverUrl(track.coverHash);
              const isConfirmDelete = confirmDeletePath === track.path;

              return (
                <div
                  key={track.path}
                  onClick={(e) =>
                    onSelectTrack(track.path, idx, {
                      ctrl: e.ctrlKey || e.metaKey,
                      shift: e.shiftKey,
                    })
                  }
                  onDoubleClick={() => onPlayTrack(track)}
                  onContextMenu={(e) => {
                    e.preventDefault();
                    e.stopPropagation();
                    setMenuState({
                      x: e.clientX,
                      y: e.clientY,
                      paths: [track.path],
                      showTrackActions: true,
                    });
                  }}
                  className={`group flex items-center gap-3 px-4 py-2.5 transition-colors cursor-default ${
                    isSelected
                      ? "bg-teal-500/15"
                      : isCurrent
                      ? "bg-slate-900"
                      : "hover:bg-slate-900/80"
                  }`}
                >
                  {/* Thumbnail */}
                  <div className="relative w-9 h-9 rounded bg-slate-800 border border-slate-700/60 overflow-hidden shrink-0 flex items-center justify-center">
                    {coverUrl ? (
                      <img src={coverUrl} alt="" className="w-full h-full object-cover" />
                    ) : (
                      <Music2 className="w-4 h-4 text-slate-600" />
                    )}
                    {isCurrent && isPlaying ? (
                      <div className="absolute inset-0 bg-slate-950/65 flex items-end justify-center gap-0.5 pb-2">
                        <span className="w-0.5 bg-teal-400 rounded-full eq-bar-1" />
                        <span className="w-0.5 bg-teal-300 rounded-full eq-bar-2" />
                        <span className="w-0.5 bg-teal-400 rounded-full eq-bar-3" />
                      </div>
                    ) : (
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          onPlayTrack(track);
                        }}
                        className="absolute inset-0 bg-slate-950/65 opacity-0 group-hover:opacity-100 flex items-center justify-center transition-opacity cursor-pointer"
                        title="Play MP3"
                      >
                        <Play className="w-3.5 h-3.5 text-teal-400 fill-teal-400 ml-0.5" />
                      </button>
                    )}
                  </div>

                  {/* Metadata */}
                  <div className="min-w-0 flex-1">
                    <p
                      className={`text-xs font-medium truncate ${
                        isCurrent ? "text-teal-400" : "text-slate-100"
                      }`}
                      title={track.title}
                    >
                      {track.title}
                    </p>
                    <p className="text-[11px] text-slate-400 truncate">
                      {track.artist} · {formatDuration(track.durationMs)} ·{" "}
                      {formatFileSize(track.fileSize)}
                    </p>
                  </div>

                  {/* Management Actions */}
                  <div
                    className="flex items-center gap-1 shrink-0"
                    onClick={(e) => e.stopPropagation()}
                  >
                    <button
                      type="button"
                      onClick={() => onToggleFavourite(track.path)}
                      className={`p-1.5 rounded-md transition-colors cursor-pointer ${
                        track.isFavourite
                          ? "text-teal-400 hover:bg-teal-500/15"
                          : "text-slate-500 hover:text-slate-200 hover:bg-slate-800"
                      }`}
                      title="Toggle Favourite"
                    >
                      <Heart
                        className={`w-3.5 h-3.5 ${
                          track.isFavourite ? "fill-teal-400" : ""
                        }`}
                      />
                    </button>

                    <button
                      type="button"
                      onClick={(e) =>
                        setMenuState({
                          x: e.clientX,
                          y: e.clientY,
                          paths: [track.path],
                          showTrackActions: false,
                        })
                      }
                      className="p-1.5 rounded-md text-slate-500 hover:text-slate-100 hover:bg-slate-800 transition-colors cursor-pointer"
                      title="Add to Playlist"
                    >
                      <ListPlus className="w-3.5 h-3.5" />
                    </button>

                    <button
                      type="button"
                      onClick={(e) =>
                        setMoveMenu({
                          x: e.clientX,
                          y: e.clientY,
                          trackPath: track.path,
                        })
                      }
                      className="inline-flex items-center gap-1 px-2 py-1 rounded-md text-[11px] font-medium bg-slate-800/80 hover:bg-slate-700 text-slate-200 hover:text-teal-300 border border-slate-700/70 transition-colors cursor-pointer"
                      title="Move MP3 to another library folder"
                    >
                      <FolderInput className="w-3 h-3 text-teal-400" />
                      <span>Move to...</span>
                    </button>

                    <button
                      type="button"
                      onClick={() =>
                        api.revealInExplorer(track.path).catch(console.error)
                      }
                      className="p-1.5 rounded-md text-slate-500 hover:text-slate-200 hover:bg-slate-800 transition-colors cursor-pointer"
                      title="Show file in Windows Explorer"
                    >
                      <ExternalLink className="w-3.5 h-3.5" />
                    </button>

                    {isConfirmDelete ? (
                      <div className="flex items-center gap-0.5 pl-1">
                        <button
                          type="button"
                          onClick={async () => {
                            await onDeleteTrack(track.path);
                            setConfirmDeletePath(null);
                          }}
                          className="p-1 rounded text-rose-400 hover:bg-rose-500/20 cursor-pointer"
                          title="Confirm permanent delete"
                        >
                          <Check className="w-3.5 h-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setConfirmDeletePath(null)}
                          className="p-1 rounded text-slate-400 hover:bg-slate-800 cursor-pointer"
                          title="Cancel"
                        >
                          <X className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    ) : (
                      <button
                        type="button"
                        onClick={() => setConfirmDeletePath(track.path)}
                        className="p-1.5 rounded-md text-slate-500 hover:text-rose-400 hover:bg-slate-800 transition-colors cursor-pointer"
                        title="Delete MP3 from disk"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {menuState && (
        <PlaylistMenu
          x={menuState.x}
          y={menuState.y}
          trackPaths={menuState.paths}
          playlists={playlists}
          activePlaylistId={null}
          showTrackActions={menuState.showTrackActions}
          onClose={() => setMenuState(null)}
          onPlayTrackPath={(path) => {
            const target = downloadedTracks.find((t) => t.path === path);
            if (target) onPlayTrack(target);
          }}
          onEditTrackDetails={onEditTrackDetails}
          onOpenTrackLyrics={onOpenTrackLyrics}
          onAddToPlaylist={onAddToPlaylist}
          onRemoveFromPlaylist={async () => {}}
          onCreateAndAdd={onCreatePlaylistAndAdd}
        />
      )}

      {/* Compact "Move to..." Folder Selector Popover */}
      {moveMenu && (
        <div
          ref={moveMenuRef}
          style={{
            left: Math.max(8, Math.min(moveMenu.x - 180, window.innerWidth - 230)),
            top: Math.max(8, Math.min(moveMenu.y + 6, window.innerHeight - 260)),
            width: 220,
          }}
          className="fixed z-50 rounded-lg bg-slate-900 border border-slate-700/90 shadow-2xl shadow-black/70 py-1.5 text-xs text-slate-200"
          onClick={(e) => e.stopPropagation()}
        >
          <div className="px-3 py-1 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
            Move MP3 to Folder
          </div>

          <div className="max-h-48 overflow-y-auto py-0.5">
            {targetMoveFolders.length === 0 ? (
              <div className="px-3 py-1.5 text-[11px] text-slate-500">
                No other library folders added
              </div>
            ) : (
              targetMoveFolders.map((folder) => (
                <button
                  key={folder}
                  type="button"
                  onClick={() =>
                    void executeMoveToFolder(
                      moveMenu.trackPath,
                      folder,
                      moveMenu.jobId
                    )
                  }
                  className="w-full flex items-center gap-2 px-3 py-1.5 text-left hover:bg-slate-800 transition-colors cursor-pointer"
                  title={folder}
                >
                  <Folder className="w-3.5 h-3.5 text-teal-400 shrink-0" />
                  <span className="truncate flex-1">
                    {getFolderDisplayName(folder)}
                  </span>
                </button>
              ))
            )}
          </div>

          <div className="border-t border-slate-800 my-1" />
          <button
            type="button"
            onClick={() =>
              void handleBrowseAndMove(moveMenu.trackPath, moveMenu.jobId)
            }
            className="w-full flex items-center gap-2 px-3 py-1.5 text-left text-teal-400 hover:bg-slate-800 transition-colors cursor-pointer"
          >
            <FolderOpen className="w-3.5 h-3.5 shrink-0" />
            <span>Browse other folder...</span>
          </button>
        </div>
      )}

      {/* Confirmation Popup Modal for Song Search Results */}
      {searchModal && (
        <div
          className="fixed inset-0 z-50 bg-slate-950/85 backdrop-blur-sm flex items-center justify-center p-4"
          onClick={() => !submitting && setSearchModal(null)}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-2xl max-h-[82vh] bg-slate-900 border border-slate-800 rounded-xl shadow-2xl shadow-black/75 flex flex-col overflow-hidden"
          >
            <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between gap-3 shrink-0">
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-slate-100 truncate">
                  Confirm Song to Download (MP3)
                </h3>
                <p className="text-[11px] text-slate-400 truncate mt-0.5">
                  Results for &ldquo;{searchModal.query}&rdquo;
                  {searchModal.filteredOutCount > 0 && (
                    <span className="text-teal-400">
                      {" "}
                      · {searchModal.filteredOutCount} MV / Concert / Cover{" "}
                      {searchModal.filteredOutCount === 1 ? "result" : "results"} hidden
                    </span>
                  )}
                </p>
              </div>
              <button
                type="button"
                onClick={() => setSearchModal(null)}
                className="p-1.5 rounded-md text-slate-400 hover:text-slate-100 hover:bg-slate-800 cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {searchModal.candidates.length === 0 ? (
              <div className="p-8 text-center space-y-2">
                <Music2 className="w-9 h-9 text-slate-700 mx-auto" />
                <p className="text-xs font-medium text-slate-300">
                  No clean studio audio matches found
                </p>
                <p className="text-[11px] text-slate-500 max-w-sm mx-auto">
                  All search results were Music Videos, Live Concerts, or Covers. Try adding
                  &ldquo;audio&rdquo; to your query or unchecking &ldquo;Avoid MV, Concert &amp;
                  Covers&rdquo;.
                </p>
              </div>
            ) : (
              <div className="flex-1 overflow-y-auto divide-y divide-slate-800/70">
                {searchModal.candidates.map((cand) => {
                  const isPicked = selectedCandidateId === cand.id;
                  return (
                    <div
                      key={cand.id}
                      onClick={() => setSelectedCandidateId(cand.id)}
                      className={`px-4 py-3 flex items-center gap-3.5 cursor-pointer transition-colors ${
                        isPicked
                          ? "bg-teal-500/15 ring-1 ring-inset ring-teal-500/35"
                          : "hover:bg-slate-800/60"
                      }`}
                    >
                      <div className="w-16 h-12 rounded-md bg-slate-950 border border-slate-800 overflow-hidden shrink-0 flex items-center justify-center">
                        {cand.thumbnail ? (
                          <img
                            src={cand.thumbnail}
                            alt=""
                            className="w-full h-full object-cover"
                          />
                        ) : (
                          <Music2 className="w-5 h-5 text-slate-700" />
                        )}
                      </div>

                      <div className="min-w-0 flex-1">
                        <div className="flex items-center gap-2">
                          <p
                            className={`text-xs font-medium truncate ${
                              isPicked ? "text-teal-300" : "text-slate-100"
                            }`}
                            title={cand.title}
                          >
                            {cand.title}
                          </p>
                          {cand.isOfficialTopic && (
                            <span className="inline-flex items-center gap-1 px-1.5 py-0.5 rounded bg-teal-500/20 text-teal-300 border border-teal-500/30 text-[10px] font-semibold shrink-0">
                              <ShieldCheck className="w-3 h-3" />
                              Official Audio
                            </span>
                          )}
                        </div>
                        <p className="text-[11px] text-slate-400 truncate mt-0.5">
                          {cand.channel} ·{" "}
                          <span className="tabular-nums">
                            {formatDuration(cand.durationSecs * 1000)}
                          </span>
                          {previewState?.candidateId === cand.id &&
                            previewState.status === "error" && (
                              <span className="text-rose-400 ml-2">
                                {previewState.error || "Preview failed"}
                              </span>
                            )}
                        </p>
                      </div>

                      {/* Song Preview Play/Stop Button */}
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          void handleTogglePreview(cand);
                        }}
                        className={`inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-md text-[11px] font-medium border transition-colors shrink-0 cursor-pointer ${
                          previewState?.candidateId === cand.id &&
                          previewState.status === "playing"
                            ? "bg-teal-500 text-slate-950 border-teal-400"
                            : "bg-slate-950/90 hover:bg-slate-800 text-teal-300 border-slate-700"
                        }`}
                        title="Listen to song preview before downloading"
                      >
                        {previewState?.candidateId === cand.id &&
                        previewState.status === "loading" ? (
                          <>
                            <Loader2 className="w-3 h-3 animate-spin" />
                            <span>Loading...</span>
                          </>
                        ) : previewState?.candidateId === cand.id &&
                          previewState.status === "playing" ? (
                          <>
                            <Square className="w-2.5 h-2.5 fill-current" />
                            <span>Stop</span>
                          </>
                        ) : (
                          <>
                            <Volume2 className="w-3 h-3" />
                            <span>Preview</span>
                          </>
                        )}
                      </button>

                      <div
                        className={`w-4 h-4 rounded-full border flex items-center justify-center shrink-0 ${
                          isPicked
                            ? "border-teal-400 bg-teal-500 text-slate-950"
                            : "border-slate-600"
                        }`}
                      >
                        {isPicked && <Check className="w-3 h-3 stroke-[3]" />}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}

            <div className="px-5 py-3 bg-slate-950/70 border-t border-slate-800 flex items-center justify-between gap-3 shrink-0">
              <span className="text-[11px] text-slate-500 truncate">
                Format: <strong className="text-slate-300">MP3 ({quality})</strong> · Saves
                to Downloads folder
              </span>
              <div className="flex items-center gap-2 shrink-0">
                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => setSearchModal(null)}
                  className="px-3 py-1.5 rounded-md text-xs text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors cursor-pointer"
                >
                  Cancel
                </button>
                <button
                  type="button"
                  disabled={
                    submitting ||
                    !searchModal.candidates.some((c) => c.id === selectedCandidateId)
                  }
                  onClick={() => {
                    stopPreview();
                    const chosen = searchModal.candidates.find(
                      (c) => c.id === selectedCandidateId
                    );
                    if (chosen) void handleConfirmCandidateDownload(chosen);
                  }}
                  className="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-md text-xs font-medium bg-teal-500 hover:bg-teal-400 text-slate-950 disabled:bg-slate-800 disabled:text-slate-500 transition-colors cursor-pointer"
                >
                  {submitting ? (
                    <Loader2 className="w-3.5 h-3.5 animate-spin" />
                  ) : (
                    <Download className="w-3.5 h-3.5" />
                  )}
                  <span>Confirm &amp; Download MP3</span>
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
