import React, { useEffect, useMemo, useRef, useState } from "react";
import { AnimatePresence, motion } from "motion/react";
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
  Search,
  ShieldCheck,
  Trash2,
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
  initialSearchQuery?: string | null;
  onInitialSearchConsumed?: () => void;
}

const DEFAULT_QUALITY = "best";
let autoUpdatedYtDlpOnce = false;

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
  initialSearchQuery,
  onInitialSearchConsumed,
}) => {
  const [urlInput, setUrlInput] = useState("");
  const [allowPlaylist, setAllowPlaylist] = useState(false);
  const [avoidMvLiveCover, setAvoidMvLiveCover] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [searchingSong, setSearchingSong] = useState(false);
  const [searchModal, setSearchModal] = useState<SongSearchResponse | null>(null);
  const [selectedCandidateId, setSelectedCandidateId] = useState<string | null>(null);
  const [installing, setInstalling] = useState(false);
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

  // Only display active/pending/failed queue items (completed jobs auto-clear)
  const visibleQueueJobs = useMemo(
    () => jobs.filter((j) => j.status !== "completed"),
    [jobs]
  );
  const hasFailedJobs = visibleQueueJobs.some((j) => j.status === "failed");

  // Automatically clear completed jobs from backend queue once finished
  useEffect(() => {
    const hasCompleted = jobs.some((j) => j.status === "completed");
    if (hasCompleted) {
      onClearFinishedJobs().catch(() => {});
    }
  }, [jobs, onClearFinishedJobs]);

  // Silently update yt-dlp in the background once per session when opening Song Downloader
  useEffect(() => {
    if (!status?.ytDlpInstalled || autoUpdatedYtDlpOnce) return;
    autoUpdatedYtDlpOnce = true;
    onUpdateYtDlp().catch(() => {});
  }, [status?.ytDlpInstalled, onUpdateYtDlp]);

  const runSongSearch = async (query: string) => {
    const clean = query.trim();
    if (!clean || !toolsReady) return;
    setNotice(null);
    setSearchingSong(true);
    try {
      const res = await api.searchSongsForDownload(clean, avoidMvLiveCover);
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
  };

  // Pre-fill and auto-search when navigated from an empty library search suggestion
  useEffect(() => {
    const q = initialSearchQuery?.trim();
    if (!q) return;
    setUrlInput(q);
    onInitialSearchConsumed?.();
    if (toolsReady) {
      void runSongSearch(q);
    }
  }, [initialSearchQuery, toolsReady]);

  const handleDownloadSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (parsedLines.length === 0 || !toolsReady) return;
    setNotice(null);

    // Song name search mode -> show confirmation popup with filtered studio results
    if (isSongSearchMode) {
      await runSongSearch(parsedLines.join(" "));
      return;
    }

    // Direct URL(s) download mode (always best quality)
    setSubmitting(true);
    try {
      await onEnqueueDownloads(parsedLines, DEFAULT_QUALITY, allowPlaylist);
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
      await onEnqueueDownloads([candidate.url], DEFAULT_QUALITY, false);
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
    const picked = await pickMusicFolder("Select Downloads Folder");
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
      setNotice({ type: "info", text: "Downloader tools installed successfully." });
    } catch (err) {
      setNotice({
        type: "error",
        text: err instanceof Error ? err.message : String(err),
      });
    } finally {
      setInstalling(false);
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
    <div className="flex-1 overflow-y-auto px-6 pt-16 pb-32 space-y-5">
      {/* Song Downloader Header & Folder Card (Tier 1 Clear Liquid Glass) */}
      <div className="rounded-2xl bg-white/[0.045] backdrop-blur-md border border-white/[0.08] p-5 space-y-3.5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h1 className="text-xl font-bold tracking-tight text-white">
              Song Downloader
            </h1>
            <p className="text-xs text-slate-400 mt-0.5">
              Search by song title or paste links — best quality &amp; auto-enriched metadata
            </p>
          </div>

          {!toolsReady && (
            <button
              type="button"
              onClick={handleInstall}
              disabled={installing}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-full text-xs font-semibold bg-white hover:bg-white/90 text-black active:scale-[0.98] disabled:opacity-50 transition-all cursor-pointer"
            >
              {installing ? (
                <Loader2 className="w-3.5 h-3.5 animate-spin" />
              ) : (
                <Wrench className="w-3.5 h-3.5" />
              )}
              <span>
                {installing ? "Installing Tools..." : "Install Downloader Tools"}
              </span>
            </button>
          )}
        </div>

        {setupProgress?.active && (
          <div className="flex items-center gap-2 px-3.5 py-2.5 rounded-xl bg-white/[0.07] border border-white/12 text-xs text-slate-200">
            <Loader2 className="w-3.5 h-3.5 animate-spin shrink-0 text-white" />
            <span>{setupProgress.message}</span>
          </div>
        )}

        {/* Dedicated Downloads Folder Row */}
        <div className="flex flex-wrap items-center justify-between gap-2 pt-3 border-t border-white/[0.06]">
          <div className="flex items-center gap-2 min-w-0 text-xs">
            <FolderOpen className="w-4 h-4 text-slate-300 shrink-0" />
            <span className="text-slate-400 shrink-0">Downloads Folder:</span>
            <span
              className="text-slate-100 font-mono text-[11px] truncate"
              title={status?.downloadFolder}
            >
              {status?.downloadFolder ?? "Loading..."}
            </span>
          </div>
          <div className="flex items-center gap-1.5 shrink-0">
            <button
              type="button"
              onClick={handlePickDownloadFolder}
              className="px-3 py-1.5 rounded-full text-xs font-medium bg-white/[0.08] hover:bg-white/[0.15] text-white border border-white/10 active:scale-[0.97] transition-all cursor-pointer"
            >
              Change Folder
            </button>
            <button
              type="button"
              onClick={() =>
                status?.downloadFolder &&
                api.openFolderInExplorer(status.downloadFolder).catch(console.error)
              }
              className="p-2 rounded-full bg-white/[0.08] hover:bg-white/[0.15] text-slate-200 border border-white/10 active:scale-[0.97] transition-all cursor-pointer"
              title="Open downloads folder in Windows Explorer"
            >
              <ExternalLink className="w-3.5 h-3.5" />
            </button>
          </div>
        </div>
      </div>

      {notice && (
        <div
          className={`px-4 py-2.5 rounded-2xl text-xs flex items-center justify-between gap-3 border backdrop-blur-md ${
            notice.type === "error"
              ? "bg-rose-500/15 border-rose-400/30 text-rose-200"
              : "bg-white/[0.08] border-white/15 text-slate-100"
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
            className="text-slate-300 hover:text-white cursor-pointer"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>
      )}

      {/* Song Search OR Bulk URL Box (Clear Liquid Glass Input Well) */}
      <form
        onSubmit={handleDownloadSubmit}
        className="rounded-2xl bg-white/[0.045] backdrop-blur-md border border-white/[0.08] p-5 space-y-3.5"
      >
        <div className="flex items-center justify-between gap-2">
          <label className="text-xs font-medium text-slate-200">
            Type a song name to search, or paste URLs (one per line for bulk download)
          </label>
          {parsedLines.length > 0 && (
            <span className="px-2.5 py-0.5 rounded-full bg-white/[0.1] text-[11px] text-white font-medium tabular-nums shrink-0">
              {isSongSearchMode
                ? "Song search"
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
          className="w-full px-4 py-3 rounded-2xl bg-white/[0.055] border border-white/10 text-xs text-white placeholder-slate-400/70 focus:outline-none focus:border-white/30 transition-colors resize-y font-mono"
        />

        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-4">
            <label
              className="inline-flex items-center gap-2 text-xs text-slate-300 cursor-pointer select-none"
              title="Automatically hides Music Videos, Concerts/Live performances, Covers, Karaoke & Nightcore when searching by song name"
            >
              <input
                type="checkbox"
                checked={avoidMvLiveCover}
                onChange={(e) => setAvoidMvLiveCover(e.target.checked)}
                className="accent-white rounded"
              />
              <span>Avoid MV, Concert &amp; Covers</span>
            </label>

            {!isSongSearchMode && (
              <label className="inline-flex items-center gap-2 text-xs text-slate-400 cursor-pointer select-none">
                <input
                  type="checkbox"
                  checked={allowPlaylist}
                  onChange={(e) => setAllowPlaylist(e.target.checked)}
                  className="accent-white rounded"
                />
                <span>Allow full playlist URLs</span>
              </label>
            )}
          </div>

          <button
            type="submit"
            disabled={!toolsReady || parsedLines.length === 0 || submitting || searchingSong}
            className="inline-flex items-center gap-2 px-5 py-2 rounded-full text-xs font-semibold bg-white hover:bg-white/90 text-black active:scale-[0.98] disabled:bg-white/10 disabled:text-slate-500 transition-all cursor-pointer"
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
                : `Download Song${parsedLines.length > 1 ? `s (${parsedLines.length})` : ""}`}
            </span>
          </button>
        </div>
      </form>

      {/* Active Download Queue (only active/queued/failed; completed items clear automatically) */}
      {visibleQueueJobs.length > 0 && (
        <div className="rounded-2xl bg-white/[0.045] backdrop-blur-md border border-white/[0.08] overflow-hidden">
          <div className="px-5 py-3 border-b border-white/[0.06] flex items-center justify-between">
            <span className="text-xs font-semibold text-white">
              Download Queue ({visibleQueueJobs.length})
            </span>
            {hasFailedJobs && (
              <button
                type="button"
                onClick={onClearFinishedJobs}
                className="px-2.5 py-1 rounded-full text-[11px] bg-white/[0.07] hover:bg-white/[0.14] text-slate-200 active:scale-[0.97] transition-all cursor-pointer"
              >
                Clear failed
              </button>
            )}
          </div>
          <div className="divide-y divide-white/[0.06] max-h-56 overflow-y-auto">
            {visibleQueueJobs.map((job) => (
              <div key={job.id} className="px-5 py-3 space-y-2">
                <div className="flex items-center justify-between gap-3 text-xs">
                  <div className="min-w-0 flex-1">
                    <p className="text-white font-medium truncate">
                      {job.title ?? job.url}
                    </p>
                    <p className="text-[11px] text-slate-400 truncate">
                      {job.error ? job.error : job.detail}
                    </p>
                  </div>
                  <div className="flex items-center gap-2 shrink-0">
                    {job.status === "completed" && job.outputPath && (
                      movedJobFolders[job.id] ? (
                        <span className="px-2.5 py-0.5 rounded-full bg-white/[0.1] text-white border border-white/15 text-[10px] font-medium">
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
                          className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-medium bg-white/[0.08] hover:bg-white/[0.16] text-white border border-white/10 active:scale-[0.97] transition-all cursor-pointer"
                          title="Move downloaded MP3 to a library folder"
                        >
                          <FolderInput className="w-3 h-3" />
                          <span>Move to...</span>
                          <ChevronDown className="w-3 h-3 text-slate-300" />
                        </button>
                      )
                    )}
                    <span
                      className={`px-2.5 py-0.5 rounded-full text-[10px] font-semibold uppercase tracking-wider shrink-0 ${
                        job.status === "completed"
                          ? "bg-emerald-500/20 text-emerald-200"
                          : job.status === "failed"
                          ? "bg-rose-500/20 text-rose-200"
                          : "bg-white/[0.12] text-white"
                      }`}
                    >
                      {job.status}
                    </span>
                  </div>
                </div>

                {(job.status === "downloading" || job.status === "converting") && (
                  <div className="w-full h-1.5 rounded-full bg-white/[0.12] overflow-hidden">
                    <div
                      className="h-full rounded-full bg-white transition-[width] duration-200 ease-out"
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
      <div className="rounded-2xl bg-white/[0.045] backdrop-blur-md border border-white/[0.08] overflow-hidden">
        <div className="px-5 py-3.5 border-b border-white/[0.06] flex items-center justify-between">
          <div>
            <h3 className="text-xs font-semibold text-white">
              Downloaded Songs ({downloadedTracks.length})
            </h3>
            <p className="text-[11px] text-slate-400">
              Click a track to select, double-click to play, or move/delete files.
            </p>
          </div>
        </div>

        {downloadedTracks.length === 0 ? (
          <div className="p-8 text-center">
            <Music2 className="w-8 h-8 text-slate-500 mx-auto mb-2" />
            <p className="text-xs text-slate-300">No downloaded MP3s yet</p>
            <p className="text-[11px] text-slate-400 mt-1">
              Songs downloaded above are automatically saved to your Downloads folder and
              appear here ready to play &amp; manage.
            </p>
          </div>
        ) : (
          <div className="divide-y divide-white/[0.06]">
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
                  className={`group flex items-center gap-3 px-5 py-2.5 transition-colors cursor-default ${
                    isSelected
                      ? "bg-white/[0.12]"
                      : isCurrent
                      ? "bg-white/[0.08]"
                      : "hover:bg-white/[0.05]"
                  }`}
                >
                  {/* Thumbnail */}
                  <div className="relative w-10 h-10 rounded-xl bg-white/[0.06] border border-white/10 overflow-hidden shrink-0 flex items-center justify-center">
                    {coverUrl ? (
                      <img src={coverUrl} alt="" className="w-full h-full object-cover" />
                    ) : (
                      <Music2 className="w-4 h-4 text-slate-500" />
                    )}
                    {isCurrent && isPlaying ? (
                      <div className="absolute inset-0 bg-black/60 flex items-end justify-center gap-0.5 pb-2">
                        <span className="w-0.5 bg-white rounded-full eq-bar-1" />
                        <span className="w-0.5 bg-white/80 rounded-full eq-bar-2" />
                        <span className="w-0.5 bg-white rounded-full eq-bar-3" />
                      </div>
                    ) : (
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          onPlayTrack(track);
                        }}
                        className="absolute inset-0 bg-black/60 opacity-0 group-hover:opacity-100 flex items-center justify-center transition-opacity cursor-pointer"
                        title="Play MP3"
                      >
                        <Play className="w-3.5 h-3.5 text-white fill-white ml-0.5" />
                      </button>
                    )}
                  </div>

                  {/* Metadata */}
                  <div className="min-w-0 flex-1">
                    <p
                      className={`text-xs font-medium truncate ${
                        isCurrent ? "text-white font-semibold" : "text-slate-100"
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
                      className={`p-1.5 rounded-full active:scale-[0.94] transition-all cursor-pointer ${
                        track.isFavourite
                          ? "text-rose-400 hover:bg-rose-500/15"
                          : "text-slate-400 hover:text-white hover:bg-white/[0.1]"
                      }`}
                      title="Toggle Favourite"
                    >
                      <Heart
                        className={`w-3.5 h-3.5 ${
                          track.isFavourite ? "fill-rose-400" : ""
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
                      className="p-1.5 rounded-full text-slate-400 hover:text-white hover:bg-white/[0.1] active:scale-[0.94] transition-all cursor-pointer"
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
                      className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-medium bg-white/[0.08] hover:bg-white/[0.16] text-white border border-white/10 active:scale-[0.97] transition-all cursor-pointer"
                      title="Move MP3 to another library folder"
                    >
                      <FolderInput className="w-3 h-3 text-slate-200" />
                      <span>Move to...</span>
                    </button>

                    <button
                      type="button"
                      onClick={() =>
                        api.revealInExplorer(track.path).catch(console.error)
                      }
                      className="p-1.5 rounded-full text-slate-400 hover:text-white hover:bg-white/[0.1] active:scale-[0.94] transition-all cursor-pointer"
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
                          className="p-1 rounded-full text-rose-400 hover:bg-rose-500/20 cursor-pointer"
                          title="Confirm permanent delete"
                        >
                          <Check className="w-3.5 h-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setConfirmDeletePath(null)}
                          className="p-1 rounded-full text-slate-400 hover:bg-white/[0.1] cursor-pointer"
                          title="Cancel"
                        >
                          <X className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    ) : (
                      <button
                        type="button"
                        onClick={() => setConfirmDeletePath(track.path)}
                        className="p-1.5 rounded-full text-slate-400 hover:text-rose-400 hover:bg-white/[0.1] active:scale-[0.94] transition-all cursor-pointer"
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

      {/* Compact "Move to..." Folder Selector Popover (Clear Liquid Glass) */}
      <AnimatePresence>
        {moveMenu && (
          <motion.div
            ref={moveMenuRef}
            initial={{ opacity: 0, scale: 0.96, y: -4 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.96, y: -4 }}
            transition={{ duration: 0.16, ease: [0.22, 1, 0.36, 1] }}
            style={{
              left: Math.max(8, Math.min(moveMenu.x - 180, window.innerWidth - 230)),
              top: Math.max(8, Math.min(moveMenu.y + 6, window.innerHeight - 260)),
              width: 220,
            }}
            className="fixed z-50 liquid-glass-popover py-1.5 text-xs text-slate-200"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="px-3 py-1 text-[10px] font-semibold uppercase tracking-wider text-slate-400">
              Move MP3 to Folder
            </div>

            <div className="max-h-48 overflow-y-auto py-0.5">
              {targetMoveFolders.length === 0 ? (
                <div className="px-3 py-1.5 text-[11px] text-slate-400">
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
                    className="w-full flex items-center gap-2 px-3 py-1.5 text-left hover:bg-white/[0.1] transition-colors cursor-pointer"
                    title={folder}
                  >
                    <Folder className="w-3.5 h-3.5 text-slate-300 shrink-0" />
                    <span className="truncate flex-1">
                      {getFolderDisplayName(folder)}
                    </span>
                  </button>
                ))
              )}
            </div>

            <div className="border-t border-white/[0.08] my-1" />
            <button
              type="button"
              onClick={() =>
                void handleBrowseAndMove(moveMenu.trackPath, moveMenu.jobId)
              }
              className="w-full flex items-center gap-2 px-3 py-1.5 text-left text-white hover:bg-white/[0.1] transition-colors cursor-pointer"
            >
              <FolderOpen className="w-3.5 h-3.5 shrink-0" />
              <span>Browse other folder...</span>
            </button>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Confirmation Popup Modal for Song Search Results (Clear Liquid Glass Tier 2) */}
      <AnimatePresence>
        {searchModal && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            className="fixed inset-0 z-50 bg-black/65 flex items-center justify-center p-4"
            onClick={() => !submitting && setSearchModal(null)}
          >
            <motion.div
              initial={{ opacity: 0, scale: 0.96, y: 8 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={{ opacity: 0, scale: 0.96, y: 6 }}
              transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
              onClick={(e) => e.stopPropagation()}
              className="liquid-glass-popover w-full max-w-2xl max-h-[82vh] flex flex-col overflow-hidden"
            >
              <div className="px-5 py-4 border-b border-white/[0.08] flex items-center justify-between gap-3 shrink-0">
                <div className="min-w-0">
                  <h3 className="text-sm font-semibold text-white truncate">
                    Confirm Song to Download
                  </h3>
                  <p className="text-[11px] text-slate-400 truncate mt-0.5">
                    Results for &ldquo;{searchModal.query}&rdquo;
                    {searchModal.filteredOutCount > 0 && (
                      <span className="text-slate-200">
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
                  className="p-1.5 rounded-full text-slate-400 hover:text-white hover:bg-white/[0.1] active:scale-[0.95] transition-all cursor-pointer"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              {searchModal.candidates.length === 0 ? (
                <div className="p-8 text-center space-y-2">
                  <Music2 className="w-9 h-9 text-slate-500 mx-auto" />
                  <p className="text-xs font-medium text-slate-200">
                    No clean studio audio matches found
                  </p>
                  <p className="text-[11px] text-slate-400 max-w-sm mx-auto">
                    All search results were Music Videos, Live Concerts, or Covers. Try adding
                    &ldquo;audio&rdquo; to your query or unchecking &ldquo;Avoid MV, Concert &amp;
                    Covers&rdquo;.
                  </p>
                </div>
              ) : (
                <div className="flex-1 overflow-y-auto divide-y divide-white/[0.06]">
                  {searchModal.candidates.map((cand) => {
                    const isPicked = selectedCandidateId === cand.id;
                    return (
                      <div
                        key={cand.id}
                        onClick={() => setSelectedCandidateId(cand.id)}
                        className={`px-5 py-3 flex items-center gap-3.5 cursor-pointer transition-colors ${
                          isPicked
                            ? "bg-white/[0.12]"
                            : "hover:bg-white/[0.06]"
                        }`}
                      >
                        <div className="w-16 h-12 rounded-xl bg-white/[0.06] border border-white/10 overflow-hidden shrink-0 flex items-center justify-center">
                          {cand.thumbnail ? (
                            <img
                              src={cand.thumbnail}
                              alt=""
                              className="w-full h-full object-cover"
                            />
                          ) : (
                            <Music2 className="w-5 h-5 text-slate-500" />
                          )}
                        </div>

                        <div className="min-w-0 flex-1">
                          <div className="flex items-center gap-2">
                            <p
                              className={`text-xs font-medium truncate ${
                                isPicked ? "text-white font-semibold" : "text-slate-100"
                              }`}
                              title={cand.title}
                            >
                              {cand.title}
                            </p>
                            {cand.isOfficialTopic && (
                              <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-white/[0.12] text-white border border-white/15 text-[10px] font-semibold shrink-0">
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
                          </p>
                        </div>

                        <div
                          className={`w-4 h-4 rounded-full border flex items-center justify-center shrink-0 transition-colors ${
                            isPicked
                              ? "border-white bg-white text-black"
                              : "border-white/30"
                          }`}
                        >
                          {isPicked && <Check className="w-3 h-3 stroke-[3]" />}
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}

              <div className="px-5 py-3.5 border-t border-white/[0.08] flex items-center justify-between gap-3 shrink-0">
                <span className="text-[11px] text-slate-400 truncate">
                  Best quality · Saves to Downloads folder
                </span>
                <div className="flex items-center gap-2 shrink-0">
                  <button
                    type="button"
                    disabled={submitting}
                    onClick={() => setSearchModal(null)}
                    className="px-3.5 py-1.5 rounded-full text-xs text-slate-300 hover:text-white hover:bg-white/[0.1] active:scale-[0.97] transition-all cursor-pointer"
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
                      const chosen = searchModal.candidates.find(
                        (c) => c.id === selectedCandidateId
                      );
                      if (chosen) void handleConfirmCandidateDownload(chosen);
                    }}
                    className="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-full text-xs font-semibold bg-white hover:bg-white/90 text-black active:scale-[0.98] disabled:bg-white/10 disabled:text-slate-500 transition-all cursor-pointer"
                  >
                    {submitting ? (
                      <Loader2 className="w-3.5 h-3.5 animate-spin" />
                    ) : (
                      <Download className="w-3.5 h-3.5" />
                    )}
                    <span>Download Song</span>
                  </button>
                </div>
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
};
