import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { AnimatePresence, motion } from "motion/react";

import type {
  BatchFetchLyricsRequest,
  BatchTagUpdate,
  DownloadJob,
  DownloaderStatus,
  LibraryView,
  PlaybackState,
  Playlist,
  PlaylistUpdate,
  RepeatMode,
  SetupProgressEvent,
  SortDirection,
  SortField,
  TagUpdate,
  Track,
} from "./types/music";
import { api, getCoverUrl, pickMusicFolder } from "./lib/api";
import { reorderByInsertion } from "./lib/reorder";
import {
  buildFolderTree,
  formatTotalDuration,
  getFolderDisplayName,
  isPathInsideFolder,
  normalizePath,
} from "./lib/format";
import { Sidebar } from "./components/Sidebar";
import { TopBar } from "./components/TopBar";
import { TrackList } from "./components/TrackList";
import { PlaybackBar } from "./components/PlaybackBar";
import { LyricsStudio } from "./components/LyricsStudio";
import { DownloaderView } from "./components/DownloaderView";
import { PlaylistHeader } from "./components/PlaylistHeader";
import { TrackEditorModal } from "./components/TrackEditorModal";
import { LyricsSidebar, type RightPanelTab } from "./components/LyricsSidebar";
import { WindowControlsPill } from "./components/TitleBar";
import { GlassSurfaceProvider } from "@/components/liquid-glass";
import { GlassToaster, toast } from "@/components/liquid-glass/glass-toast";
import { SyncModal } from "./components/SyncModal";
import { SettingsModal } from "./components/SettingsModal";
import {
  UpdateAvailableModal,
  type PendingUpdateInfo,
} from "./components/UpdateAvailableModal";
import { HomeView } from "./components/HomeView";
import { NowPlayingModal } from "./components/NowPlayingModal";
import { DigitalEqualizerBackdrop } from "./components/DigitalEqualizerBackdrop";
import {
  computeTrackListenCounts,
  loadListeningLog,
  recordListeningProgress,
  type ListeningLogEntry,
} from "./lib/analytics";
import {
  applyGlassSettings,
  applyTheme,
  loadGlassSettings,
  loadSavedTheme,
  type AppThemeId,
  type GlassSettings,
} from "./lib/theme";

const LAST_PLAYBACK_STORAGE_KEY = "hamzahxvi_last_playback_v1";

interface SavedPlaybackBookmark {
  path: string;
  positionMs: number;
  queue: string[];
  volume: number;
  shuffle: boolean;
  repeatMode: RepeatMode;
}

function loadPlaybackBookmark(): SavedPlaybackBookmark | null {
  try {
    const raw = localStorage.getItem(LAST_PLAYBACK_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<SavedPlaybackBookmark>;
    if (!parsed || typeof parsed.path !== "string" || !parsed.path) return null;
    return {
      path: parsed.path,
      positionMs: typeof parsed.positionMs === "number" && parsed.positionMs >= 0 ? parsed.positionMs : 0,
      queue: Array.isArray(parsed.queue) ? parsed.queue.filter((x): x is string => typeof x === "string") : [],
      volume: typeof parsed.volume === "number" ? parsed.volume : 0.85,
      shuffle: Boolean(parsed.shuffle),
      repeatMode:
        parsed.repeatMode === "all" || parsed.repeatMode === "one" ? parsed.repeatMode : "off",
    };
  } catch {
    return null;
  }
}

function savePlaybackBookmark(bookmark: SavedPlaybackBookmark) {
  try {
    localStorage.setItem(LAST_PLAYBACK_STORAGE_KEY, JSON.stringify(bookmark));
  } catch {
    // Ignore storage quota errors
  }
}

const INITIAL_PLAYBACK: PlaybackState = {
  currentPath: null,
  isPlaying: false,
  positionMs: 0,
  durationMs: 0,
  volume: 0.85,
  shuffle: false,
  repeatMode: "off",
  queueLen: 0,
};

export const App: React.FC = () => {
  const [folders, setFolders] = useState<string[]>([]);
  const [tracks, setTracks] = useState<Track[]>([]);
  const [playlists, setPlaylists] = useState<Playlist[]>([]);

  const [sidebarCollapsed, setSidebarCollapsed] = useState<boolean>(() => {
    try {
      return localStorage.getItem("hamzahxvi_sidebar_collapsed_v1") === "1";
    } catch {
      return false;
    }
  });
  useEffect(() => {
    try {
      localStorage.setItem(
        "hamzahxvi_sidebar_collapsed_v1",
        sidebarCollapsed ? "1" : "0"
      );
    } catch {
      // ignore
    }
  }, [sidebarCollapsed]);

  const [lyricsPanelOpen, setLyricsPanelOpen] = useState(true);
  const [rightPanelTab, setRightPanelTab] = useState<RightPanelTab>("lyrics");
  const [activeQueuePaths, setActiveQueuePaths] = useState<string[]>([]);
  const [queueSourceLabel, setQueueSourceLabel] = useState<string>("From Library");
  const [navHistory, setNavHistory] = useState<LibraryView[]>([{ type: "home" }]);
  const [navIndex, setNavIndex] = useState(0);
  const activeView = navHistory[navIndex] ?? { type: "home" };
  const canGoBack = navIndex > 0;
  const canGoForward = navIndex < navHistory.length - 1;

  const setActiveView = useCallback((nextView: LibraryView) => {
    setNavHistory((prev) => {
      const current = prev[navIndex];
      const same =
        current &&
        current.type === nextView.type &&
        (current.type !== "playlist" ||
          (nextView.type === "playlist" && current.id === nextView.id)) &&
        (current.type !== "folder" ||
          (nextView.type === "folder" && current.path === nextView.path));
      if (same) return prev;
      const truncated = prev.slice(0, navIndex + 1);
      const next = [...truncated, nextView];
      setNavIndex(next.length - 1);
      return next;
    });
  }, [navIndex]);

  const handleGoBack = useCallback(() => {
    setNavIndex((idx) => Math.max(0, idx - 1));
    setSelectedPaths(new Set());
  }, []);

  const handleGoForward = useCallback(() => {
    setNavIndex((idx) => Math.min(navHistory.length - 1, idx + 1));
    setSelectedPaths(new Set());
  }, [navHistory.length]);

  const [listeningLog, setListeningLog] = useState<ListeningLogEntry[]>(() =>
    loadListeningLog()
  );
  const lastTrackedPathRef = useRef<string | null>(null);

  const [themeId, setThemeId] = useState<AppThemeId>(() => loadSavedTheme());
  const [glassSettings, setGlassSettings] = useState<GlassSettings>(() =>
    loadGlassSettings()
  );
  const [settingsModalOpen, setSettingsModalOpen] = useState(false);
  const [availableUpdate, setAvailableUpdate] = useState<PendingUpdateInfo | null>(
    null
  );
  const [pendingUpdate, setPendingUpdate] = useState<PendingUpdateInfo | null>(
    null
  );

  // Silent startup update check (populates Settings card + subtle Sidebar dot; never interrupts Home)
  useEffect(() => {
    let active = true;
    const timer = window.setTimeout(() => {
      api
        .checkWindowsUpdate()
        .then((res) => {
          if (active && res.updateAvailable && res.downloadUrl) {
            setAvailableUpdate({
              remoteVersion: res.remoteVersion,
              currentVersion: res.currentVersion,
              downloadUrl: res.downloadUrl,
            });
          }
        })
        .catch(() => {});
    }, 3500);
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, []);

  useEffect(() => {
    applyTheme(themeId);
  }, [themeId]);

  useEffect(() => {
    applyGlassSettings(glassSettings, themeId);
  }, [glassSettings, themeId]);
  const [searchQuery, setSearchQuery] = useState("");
  const [sortField, setSortField] = useState<SortField>(() => {
    const saved = localStorage.getItem("hamzahxvi_sort_field");
    if (
      saved === "custom" ||
      saved === "title" ||
      saved === "recent" ||
      saved === "artist" ||
      saved === "album" ||
      saved === "duration"
    ) {
      return saved;
    }
    return "custom";
  });
  const [sortDirection, setSortDirection] = useState<SortDirection>(() => {
    const saved = localStorage.getItem("hamzahxvi_sort_dir");
    return saved === "desc" ? "desc" : "asc";
  });

  useEffect(() => {
    localStorage.setItem("hamzahxvi_sort_field", sortField);
    localStorage.setItem("hamzahxvi_sort_dir", sortDirection);
  }, [sortField, sortDirection]);

  const [selectedPaths, setSelectedPaths] = useState<Set<string>>(new Set());
  const lastClickedIndexRef = useRef<number | null>(null);

  // Centered popup modal for editing track details (single or batch)
  const [editorTrackPaths, setEditorTrackPaths] = useState<string[] | null>(null);
  const [syncModalOpen, setSyncModalOpen] = useState(false);
  const [nowPlayingModalOpen, setNowPlayingModalOpen] = useState(false);

  const [isScanning, setIsScanning] = useState(false);
  const [errorBanner, setErrorBanner] = useState<string | null>(null);

  const [playback, setPlayback] = useState<PlaybackState>(INITIAL_PLAYBACK);
  const playbackRef = useRef<PlaybackState>(INITIAL_PLAYBACK);
  const lastPositionMsRef = useRef<number>(0);
  const lastQueueRef = useRef<string[]>([]);

  const persistCurrentBookmark = useCallback((state?: PlaybackState, posMs?: number) => {
    const pb = state ?? playbackRef.current;
    if (!pb.currentPath) return;
    const effectivePos = typeof posMs === "number" ? posMs : lastPositionMsRef.current;
    savePlaybackBookmark({
      path: pb.currentPath,
      positionMs: Math.max(0, Math.round(effectivePos)),
      queue: lastQueueRef.current,
      volume: pb.volume,
      shuffle: pb.shuffle,
      repeatMode: pb.repeatMode,
    });
  }, []);

  // Record listening time every 5 seconds while a track is actively playing
  useEffect(() => {
    if (!playback.isPlaying || !playback.currentPath) return;
    const currentPath = playback.currentPath;
    if (lastTrackedPathRef.current !== currentPath) {
      lastTrackedPathRef.current = currentPath;
      setListeningLog(recordListeningProgress(currentPath, 5, true));
    }
    const timer = window.setInterval(() => {
      setListeningLog(recordListeningProgress(currentPath, 5, false));
    }, 5000);
    return () => window.clearInterval(timer);
  }, [playback.isPlaying, playback.currentPath]);

  // Multi-language Lyrics Studio modal
  const [lyricsStudio, setLyricsStudio] = useState<{
    trackPath: string;
    layout: "single" | "side-by-side";
  } | null>(null);

  // Song Downloader state
  const [downloaderStatus, setDownloaderStatus] = useState<DownloaderStatus | null>(null);
  const [downloadJobs, setDownloadJobs] = useState<DownloadJob[]>([]);
  const [setupProgress, setSetupProgress] = useState<SetupProgressEvent | null>(null);
  const [pendingDownloaderSearch, setPendingDownloaderSearch] = useState<string | null>(null);
  const seenCompletedJobsRef = useRef<Set<string>>(new Set());

  // Suppress default WebView2 browser context menu ("Back", "Refresh", "Save as", "Print", "More tools")
  // everywhere except editable inputs/textareas so Copy/Paste still works cleanly.
  useEffect(() => {
    const onGlobalContextMenu = (e: MouseEvent) => {
      const target = e.target as HTMLElement | null;
      if (
        target &&
        (target.tagName === "INPUT" ||
          target.tagName === "TEXTAREA" ||
          target.isContentEditable)
      ) {
        return;
      }
      e.preventDefault();
    };
    window.addEventListener("contextmenu", onGlobalContextMenu);
    return () => window.removeEventListener("contextmenu", onGlobalContextMenu);
  }, []);

  const applySnapshot = useCallback(
    (snapshot: { folders: string[]; tracks: Track[]; playlists: Playlist[] }) => {
      setFolders(snapshot.folders);
      setTracks(snapshot.tracks);
      setPlaylists(snapshot.playlists);
    },
    []
  );

  // Initial load + Rust event subscriptions
  useEffect(() => {
    let mounted = true;
    const unlisteners: Array<() => void> = [];

    (async () => {
      try {
        const [snapshot, pbState, dlStatus, dlJobs] = await Promise.all([
          api.getLibrary(),
          api.getPlaybackState(),
          api.getDownloaderStatus(),
          api.getDownloadJobs(),
        ]);
        if (mounted) {
          applySnapshot(snapshot);
          playbackRef.current = pbState;
          lastPositionMsRef.current = pbState.positionMs;
          setPlayback(pbState);
          setDownloaderStatus(dlStatus);
          setDownloadJobs(dlJobs);
          dlJobs.forEach((j) => {
            if (j.status === "completed") seenCompletedJobsRef.current.add(j.id);
          });

          // Restore last played track & timestamp if the player started idle
          if (!pbState.currentPath && snapshot.tracks.length > 0) {
            const bookmark = loadPlaybackBookmark();
            const existingSet = new Set(snapshot.tracks.map((t) => t.path));
            if (bookmark && existingSet.has(bookmark.path)) {
              const filteredQueue = bookmark.queue.filter((p) => existingSet.has(p));
              const restoredQueue =
                filteredQueue.length > 0
                  ? filteredQueue
                  : snapshot.tracks.map((t) => t.path);
              lastQueueRef.current = restoredQueue;
              setActiveQueuePaths(restoredQueue);
              setQueueSourceLabel("From Library");
              lastPositionMsRef.current = bookmark.positionMs;
              api
                .restorePlayback(
                  bookmark.path,
                  restoredQueue,
                  bookmark.positionMs,
                  bookmark.volume,
                  bookmark.shuffle,
                  bookmark.repeatMode
                )
                .catch(console.error);
            }
          }
        }
      } catch (err) {
        if (mounted) {
          setErrorBanner(`Failed to initialize library: ${String(err)}`);
        }
      }

      let lastSavedTickAt = 0;
      const [unState, unPos, unLib, unJobs, unSetup] = await Promise.all([
        api.onPlaybackState((state) => {
          if (!mounted) return;
          playbackRef.current = state;
          lastPositionMsRef.current = state.positionMs;
          setPlayback(state);
          persistCurrentBookmark(state, state.positionMs);
        }),
        api.onPlaybackPosition((pos) => {
          if (!mounted) return;
          lastPositionMsRef.current = pos.positionMs;
          const now = Date.now();
          if (now - lastSavedTickAt >= 2000) {
            lastSavedTickAt = now;
            persistCurrentBookmark(undefined, pos.positionMs);
          }
        }),
        api.onLibraryUpdated((snapshot) => {
          if (mounted) applySnapshot(snapshot);
        }),
        api.onDownloadJobs((jobs) => {
          if (!mounted) return;
          setDownloadJobs(jobs);
          let hasNewCompletion = false;
          for (const job of jobs) {
            if (
              job.status === "completed" &&
              !seenCompletedJobsRef.current.has(job.id)
            ) {
              seenCompletedJobsRef.current.add(job.id);
              hasNewCompletion = true;
            }
          }
          if (hasNewCompletion) {
            toast.success("Download complete", {
              description: "Added to your library",
            });
            api
              .rescanLibrary()
              .then((snap) => {
                if (mounted) applySnapshot(snap);
              })
              .catch(console.error);
          }
        }),
        api.onDownloaderSetup((ev) => {
          if (mounted) setSetupProgress(ev);
        }),
      ]);

      if (mounted) {
        unlisteners.push(unState, unPos, unLib, unJobs, unSetup);
      } else {
        unState();
        unPos();
        unLib();
        unJobs();
        unSetup();
      }
    })();

    const onBeforeUnload = () => {
      persistCurrentBookmark();
    };
    window.addEventListener("beforeunload", onBeforeUnload);

    return () => {
      mounted = false;
      window.removeEventListener("beforeunload", onBeforeUnload);
      persistCurrentBookmark();
      unlisteners.forEach((fn) => fn());
    };
  }, [applySnapshot, persistCurrentBookmark]);

  // Auto-refresh library quietly when the window regains focus (throttled to 20s)
  const lastAutoRescanRef = useRef<number>(Date.now());
  useEffect(() => {
    const onFocus = () => {
      const now = Date.now();
      if (now - lastAutoRescanRef.current < 20_000) return;
      lastAutoRescanRef.current = now;
      api
        .rescanLibrary()
        .then((snap) => applySnapshot(snap))
        .catch(() => {});
    };
    window.addEventListener("focus", onFocus);
    return () => window.removeEventListener("focus", onFocus);
  }, [applySnapshot]);

  // Global in-window keyboard shortcuts
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement | null;
      const isTyping =
        target &&
        (target.tagName === "INPUT" ||
          target.tagName === "TEXTAREA" ||
          target.tagName === "SELECT" ||
          target.isContentEditable);

      if (isTyping) return;

      if (e.code === "Space") {
        e.preventDefault();
        api.togglePlayPause().catch(console.error);
      } else if (e.ctrlKey && e.key === "ArrowRight") {
        e.preventDefault();
        api.nextTrack().catch(console.error);
      } else if (e.ctrlKey && e.key === "ArrowLeft") {
        e.preventDefault();
        api.previousTrack().catch(console.error);
      } else if (e.key === "Escape") {
        if (lyricsStudio) {
          setLyricsStudio(null);
        } else if (editorTrackPaths) {
          setEditorTrackPaths(null);
        } else {
          setSelectedPaths(new Set());
        }
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [lyricsStudio, editorTrackPaths]);

  const trackByPath = useMemo(() => {
    const map = new Map<string, Track>();
    for (const t of tracks) {
      map.set(t.path, t);
    }
    return map;
  }, [tracks]);

  const downloadedTracksAll = useMemo(() => {
    const dlFolder = downloaderStatus?.downloadFolder;
    if (!dlFolder) return [];
    return tracks.filter((t) => isPathInsideFolder(t.path, dlFolder));
  }, [tracks, downloaderStatus?.downloadFolder]);

  const activeDownloadsCount = useMemo(
    () =>
      downloadJobs.filter(
        (j) =>
          j.status === "queued" ||
          j.status === "downloading" ||
          j.status === "converting"
      ).length,
    [downloadJobs]
  );

  const folderTree = useMemo(() => buildFolderTree(folders, tracks), [folders, tracks]);

  const activePlaylist = useMemo(
    () =>
      activeView.type === "playlist"
        ? playlists.find((p) => p.id === activeView.id) ?? null
        : null,
    [activeView, playlists]
  );

  // Visible tracks for current view + search + sort
  const listenCountByPath = useMemo(
    () => computeTrackListenCounts(listeningLog, tracks),
    [listeningLog, tracks]
  );

  const visibleTracks = useMemo(() => {
    let base: Track[];
    switch (activeView.type) {
      case "home":
      case "all":
        base = tracks;
        break;
      case "favourites":
        base = tracks.filter((t) => t.isFavourite);
        break;
      case "downloads":
        base = downloadedTracksAll;
        break;
      case "folder":
        base = tracks.filter((t) => isPathInsideFolder(t.path, activeView.path));
        break;
      case "playlist": {
        if (!activePlaylist) {
          base = [];
        } else {
          base = activePlaylist.trackPaths
            .map((p) => trackByPath.get(p))
            .filter((t): t is Track => t !== undefined);
        }
        break;
      }
    }

    const q = searchQuery.trim().toLowerCase();
    const filtered = q
      ? base.filter(
          (t) =>
            t.title.toLowerCase().includes(q) ||
            t.artist.toLowerCase().includes(q) ||
            t.album.toLowerCase().includes(q)
        )
      : [...base];

    if (activeView.type === "downloads") {
      filtered.sort((a, b) => b.modifiedMs - a.modifiedMs);
      return filtered;
    }

    if (sortField === "custom") {
      // Playlists already come in exact playlist_tracks.position order
      if (activeView.type !== "playlist") {
        filtered.sort((a, b) => a.customOrder - b.customOrder);
      }
      return filtered;
    }

    const dir = sortDirection === "asc" ? 1 : -1;
    filtered.sort((a, b) => {
      switch (sortField) {
        case "title":
          return a.title.localeCompare(b.title, undefined, { sensitivity: "base" }) * dir;
        case "recent": {
          const aTime = a.addedAt || a.modifiedMs;
          const bTime = b.addedAt || b.modifiedMs;
          return (aTime - bTime) * dir;
        }
        case "listens": {
          const aCount = listenCountByPath.get(a.path) ?? 0;
          const bCount = listenCountByPath.get(b.path) ?? 0;
          if (aCount !== bCount) return (aCount - bCount) * dir;
          return a.title.localeCompare(b.title, undefined, { sensitivity: "base" });
        }
        case "artist": {
          const cmp = a.artist.localeCompare(b.artist, undefined, { sensitivity: "base" });
          if (cmp !== 0) return cmp * dir;
          return a.album.localeCompare(b.album, undefined, { sensitivity: "base" }) * dir;
        }
        case "album": {
          const cmp = a.album.localeCompare(b.album, undefined, { sensitivity: "base" });
          if (cmp !== 0) return cmp * dir;
          return a.title.localeCompare(b.title, undefined, { sensitivity: "base" }) * dir;
        }
        case "duration":
          return (a.durationMs - b.durationMs) * dir;
      }
    });

    return filtered;
  }, [
    activeView,
    activePlaylist,
    tracks,
    downloadedTracksAll,
    trackByPath,
    searchQuery,
    sortField,
    sortDirection,
    listenCountByPath,
  ]);

  const currentPlayingTrack = useMemo(
    () => (playback.currentPath ? trackByPath.get(playback.currentPath) ?? null : null),
    [playback.currentPath, trackByPath]
  );

  const selectedTracks = useMemo(() => {
    if (selectedPaths.size === 0) return [];
    const list: Track[] = [];
    for (const p of selectedPaths) {
      const t = trackByPath.get(p);
      if (t) list.push(t);
    }
    return list;
  }, [selectedPaths, trackByPath]);

  const editorTracks = useMemo(() => {
    if (!editorTrackPaths || editorTrackPaths.length === 0) return [];
    return editorTrackPaths
      .map((p) => trackByPath.get(p))
      .filter((t): t is Track => t !== undefined);
  }, [editorTrackPaths, trackByPath]);

  const lyricsStudioTrack = useMemo(
    () => (lyricsStudio ? trackByPath.get(lyricsStudio.trackPath) ?? null : null),
    [lyricsStudio, trackByPath]
  );

  const viewHeader = useMemo(() => {
    const totalMs = visibleTracks.reduce((acc, t) => acc + t.durationMs, 0);
    const countLabel = `${visibleTracks.length} ${
      visibleTracks.length === 1 ? "track" : "tracks"
    }${visibleTracks.length > 0 ? ` · ${formatTotalDuration(totalMs)}` : ""}`;

    switch (activeView.type) {
      case "home":
        return { title: "Home", subtitle: `${tracks.length} songs in library` };
      case "all":
        return { title: "All Songs", subtitle: countLabel };
      case "favourites":
        return { title: "Favourite", subtitle: countLabel };
      case "downloads":
        return {
          title: "Song Downloader",
          subtitle: `${countLabel} in Download Folder`,
        };
      case "folder":
        return {
          title: getFolderDisplayName(activeView.path),
          subtitle: `${countLabel} · ${activeView.path}`,
        };
      case "playlist":
        return {
          title: activePlaylist?.name ?? "Playlist",
          subtitle: countLabel,
        };
    }
  }, [activeView, activePlaylist, visibleTracks]);

  // Handlers
  const handleSelectView = useCallback(
    (view: LibraryView) => {
      setActiveView(view);
      setSelectedPaths(new Set());
      lastClickedIndexRef.current = null;
    },
    [setActiveView]
  );

  const handleAddMusicFolder = useCallback(async () => {
    try {
      const folder = await pickMusicFolder();
      if (!folder) return;
      setIsScanning(true);
      setErrorBanner(null);
      const snapshot = await api.addMusicFolder(folder);
      applySnapshot(snapshot);
    } catch (err) {
      setErrorBanner(`Failed to add music folder: ${String(err)}`);
    } finally {
      setIsScanning(false);
    }
  }, [applySnapshot]);

  const handleRemoveMusicFolder = useCallback(
    async (folderPath: string) => {
      try {
        setErrorBanner(null);
        const snapshot = await api.removeMusicFolder(folderPath);
        applySnapshot(snapshot);
        if (
          activeView.type === "folder" &&
          isPathInsideFolder(activeView.path, folderPath)
        ) {
          setActiveView({ type: "all" });
        }
      } catch (err) {
        setErrorBanner(`Failed to remove folder: ${String(err)}`);
      }
    },
    [applySnapshot, activeView]
  );

  const handleToggleFavourite = useCallback(async (path: string) => {
    try {
      const isFav = await api.toggleFavourite(path);
      setTracks((prev) =>
        prev.map((t) => (t.path === path ? { ...t, isFavourite: isFav } : t))
      );
    } catch (err) {
      setErrorBanner(`Failed to update favourite: ${String(err)}`);
    }
  }, []);

  const handleCreatePlaylist = useCallback(async (name: string) => {
    try {
      const created = await api.createPlaylist(name);
      setPlaylists((prev) => [...prev, created]);
    } catch (err) {
      setErrorBanner(`Failed to create playlist: ${String(err)}`);
    }
  }, []);

  const handleUpdatePlaylistDetails = useCallback(async (update: PlaylistUpdate) => {
    const updated = await api.updatePlaylistDetails(update);
    setPlaylists((prev) => prev.map((p) => (p.id === updated.id ? updated : p)));
  }, []);

  const handleDeletePlaylist = useCallback(
    async (id: number) => {
      try {
        await api.deletePlaylist(id);
        setPlaylists((prev) => prev.filter((p) => p.id !== id));
        if (activeView.type === "playlist" && activeView.id === id) {
          setActiveView({ type: "all" });
        }
      } catch (err) {
        setErrorBanner(`Failed to delete playlist: ${String(err)}`);
      }
    },
    [activeView]
  );

  const handleAddToPlaylist = useCallback(async (playlistId: number, paths: string[]) => {
    try {
      await api.addTracksToPlaylist(playlistId, paths);
      setPlaylists((prev) =>
        prev.map((p) => {
          if (p.id !== playlistId) return p;
          const existing = new Set(p.trackPaths);
          const merged = [...p.trackPaths];
          for (const path of paths) {
            if (!existing.has(path)) {
              existing.add(path);
              merged.push(path);
            }
          }
          return { ...p, trackPaths: merged };
        })
      );
    } catch (err) {
      setErrorBanner(`Failed to add tracks to playlist: ${String(err)}`);
    }
  }, []);

  const handleCreatePlaylistAndAdd = useCallback(
    async (name: string, paths: string[]) => {
      try {
        const created = await api.createPlaylist(name);
        await api.addTracksToPlaylist(created.id, paths);
        setPlaylists((prev) => [...prev, { ...created, trackPaths: [...paths] }]);
      } catch (err) {
        setErrorBanner(`Failed to create playlist: ${String(err)}`);
      }
    },
    []
  );

  const handleRemoveFromPlaylist = useCallback(async (playlistId: number, path: string) => {
    try {
      await api.removeTrackFromPlaylist(playlistId, path);
      setPlaylists((prev) =>
        prev.map((p) =>
          p.id === playlistId
            ? { ...p, trackPaths: p.trackPaths.filter((tp) => tp !== path) }
            : p
        )
      );
    } catch (err) {
      setErrorBanner(`Failed to remove track from playlist: ${String(err)}`);
    }
  }, []);

  const handleSelectTrack = useCallback(
    (path: string, index: number, modifiers: { ctrl: boolean; shift: boolean }) => {
      if (modifiers.shift && lastClickedIndexRef.current !== null) {
        const start = Math.min(lastClickedIndexRef.current, index);
        const end = Math.max(lastClickedIndexRef.current, index);
        const range = visibleTracks.slice(start, end + 1).map((t) => t.path);
        setSelectedPaths((prev) => {
          const next = modifiers.ctrl ? new Set(prev) : new Set<string>();
          range.forEach((p) => next.add(p));
          return next;
        });
      } else if (modifiers.ctrl) {
        setSelectedPaths((prev) => {
          const next = new Set(prev);
          if (next.has(path)) next.delete(path);
          else next.add(path);
          return next;
        });
        lastClickedIndexRef.current = index;
      } else {
        setSelectedPaths(new Set([path]));
        lastClickedIndexRef.current = index;
      }
    },
    [visibleTracks]
  );

  const handlePlayTrack = useCallback(
    async (track: Track) => {
      try {
        const queue = visibleTracks.map((t) => t.path);
        lastQueueRef.current = queue;
        setActiveQueuePaths(queue);
        setQueueSourceLabel(`From ${viewHeader.title}`);
        await api.playTrack(track.path, queue);
      } catch (err) {
        setErrorBanner(`Playback error: ${String(err)}`);
      }
    },
    [visibleTracks, viewHeader.title]
  );

  const handleToggleRightPanelTab = useCallback(
    (tab: RightPanelTab) => {
      if (lyricsPanelOpen && rightPanelTab === tab) {
        setLyricsPanelOpen(false);
      } else {
        setRightPanelTab(tab);
        setLyricsPanelOpen(true);
      }
    },
    [lyricsPanelOpen, rightPanelTab]
  );

  const queueTracks = useMemo(() => {
    const sourcePaths =
      activeQueuePaths.length > 0
        ? activeQueuePaths
        : visibleTracks.map((t) => t.path);
    return sourcePaths
      .map((p) => trackByPath.get(p))
      .filter((t): t is Track => t !== undefined);
  }, [activeQueuePaths, visibleTracks, trackByPath]);

  const handleSaveTrackTags = useCallback(async (update: TagUpdate) => {
    const oldNorm = normalizePath(update.path);
    const updated = await api.saveTrackTags(update);
    const newNorm = normalizePath(updated.path);
    setTracks((prev) =>
      prev.map((t) =>
        normalizePath(t.path) === oldNorm || normalizePath(t.path) === newNorm
          ? updated
          : t
      )
    );
    if (oldNorm !== newNorm) {
      setPlaylists((prev) =>
        prev.map((pl) => ({
          ...pl,
          trackPaths: pl.trackPaths.map((p) =>
            normalizePath(p) === oldNorm ? updated.path : p
          ),
        }))
      );
      setSelectedPaths((prev) => {
        if (!prev.has(update.path)) return prev;
        const next = new Set(prev);
        next.delete(update.path);
        next.add(updated.path);
        return next;
      });
      setEditorTrackPaths((prev) =>
        prev ? prev.map((p) => (normalizePath(p) === oldNorm ? updated.path : p)) : prev
      );
    }
  }, []);

  const handleBatchSaveTags = useCallback(async (update: BatchTagUpdate) => {
    const updatedList = await api.batchSaveTags(update);
    const updatedMap = new Map(updatedList.map((t) => [normalizePath(t.path), t]));
    setTracks((prev) => prev.map((t) => updatedMap.get(normalizePath(t.path)) ?? t));
  }, []);

  const handleBatchFetchLyrics = useCallback(
    async (request: BatchFetchLyricsRequest) => {
      const summary = await api.batchFetchLyrics(request);
      if (summary.updatedTracks.length > 0) {
        const updatedMap = new Map(
          summary.updatedTracks.map((t) => [normalizePath(t.path), t])
        );
        setTracks((prev) =>
          prev.map((t) => updatedMap.get(normalizePath(t.path)) ?? t)
        );
      }
      return summary;
    },
    []
  );

  const handleQuickFetchLyrics = useCallback(
    async (track: Track): Promise<boolean> => {
      const summary = await handleBatchFetchLyrics({
        paths: [track.path],
        overwriteExisting: false,
        translateToCode: "en",
        translateToLabel: "English",
        includeRomaji: true,
      });
      return summary.fetchedCount > 0;
    },
    [handleBatchFetchLyrics]
  );

  // Downloader handlers
  const handleRefreshDownloaderStatus = useCallback(async () => {
    const status = await api.getDownloaderStatus();
    setDownloaderStatus(status);
  }, []);

  const handleChangeDownloadFolder = useCallback(
    async (path: string) => {
      const status = await api.setDownloadFolder(path);
      setDownloaderStatus(status);
      const snapshot = await api.getLibrary();
      applySnapshot(snapshot);
    },
    [applySnapshot]
  );

  const handleInstallTools = useCallback(async () => {
    const status = await api.installDownloaderTools();
    setDownloaderStatus(status);
  }, []);

  const handleUpdateYtDlp = useCallback(async () => {
    const msg = await api.updateYtDlp();
    const status = await api.getDownloaderStatus();
    setDownloaderStatus(status);
    return msg;
  }, []);

  const handleEnqueueDownloads = useCallback(
    async (urls: string[], quality: string, allowPlaylist: boolean) => {
      const jobs = await api.enqueueMp3Downloads({ urls, quality, allowPlaylist });
      setDownloadJobs(jobs);
    },
    []
  );

  const handleClearFinishedJobs = useCallback(async () => {
    const jobs = await api.clearFinishedDownloads();
    setDownloadJobs(jobs);
  }, []);

  const handleMoveTrack = useCallback(
    async (trackPath: string, destFolder: string) => {
      const snapshot = await api.moveTrackToFolder(trackPath, destFolder);
      applySnapshot(snapshot);
      setSelectedPaths(new Set());
    },
    [applySnapshot]
  );

  const handleDeleteTrack = useCallback(
    async (trackPath: string) => {
      const snapshot = await api.deleteTrackFile(trackPath);
      applySnapshot(snapshot);
      setSelectedPaths((prev) => {
        const next = new Set(prev);
        next.delete(trackPath);
        return next;
      });
    },
    [applySnapshot]
  );

  const handleToggleSort = useCallback((field: SortField) => {
    if (field === "custom") {
      setSortField("custom");
      setSortDirection("asc");
      return;
    }
    setSortField((prevField) => {
      if (prevField === field) {
        setSortDirection((d) => (d === "asc" ? "desc" : "asc"));
        return prevField;
      }
      setSortDirection(field === "recent" || field === "listens" ? "desc" : "asc");
      return field;
    });
  }, []);

  const handleReorderPlaylists = useCallback((orderedIds: number[]) => {
    setPlaylists((prev) => {
      const map = new Map(prev.map((p) => [p.id, p]));
      const next = orderedIds
        .map((id) => map.get(id))
        .filter((p): p is Playlist => p !== undefined);
      return next.length === prev.length ? next : prev;
    });
    api.reorderPlaylists(orderedIds).catch((err) => {
      setErrorBanner(`Failed to save playlist order: ${String(err)}`);
    });
  }, []);

  const handleReorderTracks = useCallback(
    (fromIndex: number, insertIndex: number) => {
      const reorderedVisible = reorderByInsertion(
        visibleTracks,
        fromIndex,
        insertIndex
      );
      if (reorderedVisible === visibleTracks) return;

      if (activeView.type === "playlist" && activePlaylist) {
        const newPaths = reorderedVisible.map((t) => t.path);
        const playlistId = activePlaylist.id;
        setPlaylists((prev) =>
          prev.map((p) =>
            p.id === playlistId ? { ...p, trackPaths: newPaths } : p
          )
        );
        setSortField("custom");
        setSortDirection("asc");
        api.reorderPlaylistTracks(playlistId, newPaths).catch((err) => {
          setErrorBanner(`Failed to save playlist track order: ${String(err)}`);
        });
        return;
      }

      // Library view (All Tracks / Favourites / Folder): slot reordered subset back into full order
      const visiblePathSet = new Set(visibleTracks.map((t) => t.path));
      const baseOrdered = [...tracks].sort((a, b) => a.customOrder - b.customOrder);
      let visCursor = 0;
      const merged = baseOrdered.map((t) => {
        if (visiblePathSet.has(t.path)) {
          return reorderedVisible[visCursor++];
        }
        return t;
      });
      const updatedWithOrder = merged.map((t, idx) => ({
        ...t,
        customOrder: idx,
      }));
      setTracks(updatedWithOrder);
      setSortField("custom");
      setSortDirection("asc");
      api
        .reorderTracks(updatedWithOrder.map((t) => t.path))
        .catch((err) => {
          setErrorBanner(`Failed to save custom song order: ${String(err)}`);
        });
    },
    [visibleTracks, activeView, activePlaylist, tracks]
  );

  const handleCycleRepeat = useCallback(() => {
    const order: RepeatMode[] = ["off", "all", "one"];
    const next = order[(order.indexOf(playback.repeatMode) + 1) % order.length];
    api.setRepeatMode(next).catch(console.error);
  }, [playback.repeatMode]);

  const handleEditTrackDetails = useCallback((paths: string[]) => {
    if (paths.length === 0) return;
    setSelectedPaths(new Set(paths));
    setEditorTrackPaths(paths);
  }, []);

  const handleOpenTrackLyrics = useCallback(
    (path: string) => {
      const target = trackByPath.get(path);
      if (!target) return;
      setLyricsStudio({
        trackPath: target.path,
        layout: target.lyricEntries.length >= 2 ? "side-by-side" : "single",
      });
    },
    [trackByPath]
  );

  const lyricsSidebarTrack = currentPlayingTrack ?? selectedTracks[0] ?? null;
  const ambientCoverUrl = getCoverUrl(currentPlayingTrack?.coverHash);
  const activeViewKey =
    activeView.type === "playlist"
      ? `playlist-${activeView.id}`
      : activeView.type === "folder"
      ? `folder-${activeView.path}`
      : activeView.type;

  const isPlayingActivePlaylist =
    activeView.type === "playlist" &&
    playback.isPlaying &&
    playback.currentPath !== null &&
    visibleTracks.some((t) => t.path === playback.currentPath);

  return (
    <GlassSurfaceProvider surface="hybrid">
      <div className="relative h-screen w-screen flex flex-col text-slate-100 overflow-hidden bg-[var(--app-bg)]">
      {/* Full-Window Ambient Cover-Art Glass Wash (refracts softly behind all floating panels & dock) */}
      <div
        aria-hidden="true"
        className="pointer-events-none fixed inset-0 z-0 overflow-hidden"
      >
        {ambientCoverUrl ? (
          <>
            <img
              src={ambientCoverUrl}
              alt=""
              className="w-full h-full object-cover scale-125 opacity-[0.26] blur-3xl saturate-150 transition-opacity duration-700"
            />
            <div className="absolute inset-0 bg-gradient-to-b from-black/35 via-[var(--app-bg)]/52 to-[var(--app-bg)]/78" />
          </>
        ) : (
          <div
            className="absolute inset-0"
            style={{
              background:
                "radial-gradient(95% 75% at 18% 8%, rgba(110, 130, 225, 0.16) 0%, transparent 58%), radial-gradient(85% 70% at 85% 22%, rgba(150, 115, 210, 0.12) 0%, transparent 60%)",
            }}
          />
        )}
      </div>

      {/* Minimalist Digital Music Equalizer behind dock (60 FPS capped) */}
      <DigitalEqualizerBackdrop
        isPlaying={playback.isPlaying}
        seedKey={playback.currentPath ?? ""}
      />

      {/* Frameless Top Drag Strip (36px) with hamzahxvi Wordmark + Pinned Compact Window Controls */}
      <div
        data-tauri-drag-region
        onDoubleClick={() => getCurrentWindow().toggleMaximize().catch(() => {})}
        className="fixed top-0 left-0 right-0 h-9 z-30 flex items-center pl-4 select-none"
      >
        <span className="text-[13px] font-semibold tracking-tight text-white/90 select-none pointer-events-none">
          hamzahxvi
        </span>
      </div>
      <WindowControlsPill />

      {/* Main 3-Column Floating Islands Workspace (uniform pt-9 so all top edges align pixel-for-pixel) */}
      <div className="relative z-10 flex-1 flex pt-9 px-3 pb-3 min-h-0 overflow-hidden">
        {/* Left Detached Floating Glass Sidebar (Show covers only <-> Open library) */}
        <Sidebar
          collapsed={sidebarCollapsed}
          onToggleCollapse={() => setSidebarCollapsed((c) => !c)}
          activeView={activeView}
          onSelectView={handleSelectView}
          downloadedCount={downloadedTracksAll.length}
          activeDownloadsCount={activeDownloadsCount}
          downloadFolder={downloaderStatus?.downloadFolder ?? null}
          folderTree={folderTree}
          playlists={playlists}
          isScanning={isScanning}
          hasUpdateAvailable={availableUpdate !== null}
          onAddMusicFolder={handleAddMusicFolder}
          onRemoveMusicFolder={handleRemoveMusicFolder}
          onOpenSettings={() => setSettingsModalOpen(true)}
          onCreatePlaylist={handleCreatePlaylist}
          onReorderPlaylists={handleReorderPlaylists}
        />

        {/* Center Main Scrollable Canvas + Floating TopBar + Floating PlaybackBar */}
        <main className="relative flex-1 flex flex-col min-w-0 min-h-0 ml-3 rounded-[var(--glass-radius)] overflow-hidden">
          <TopBar
            title={viewHeader.title}
            subtitle={viewHeader.subtitle}
            canGoBack={canGoBack}
            canGoForward={canGoForward}
            onGoBack={handleGoBack}
            onGoForward={handleGoForward}
            searchQuery={searchQuery}
            onSearchChange={(q) => {
              setSearchQuery(q);
              if (q.trim().length > 0 && activeView.type === "home") {
                setActiveView({ type: "all" });
              }
            }}
            onSubmitLink={(url) => {
              setPendingDownloaderSearch(url);
              setSearchQuery("");
              setActiveView({ type: "downloads" });
            }}
            tracks={tracks}
            onPlaySearchTrack={(track) => {
              const paths = tracks.map((t) => t.path);
              lastQueueRef.current = paths;
              api
                .playTrack(track.path, paths)
                .catch((err) => setErrorBanner(`Playback error: ${String(err)}`));
            }}
            selectedCount={selectedPaths.size}
          />

          {errorBanner && (
            <div className="mt-12 mx-3 px-4 py-2 rounded-xl bg-rose-500/15 border border-rose-500/30 text-xs text-rose-200 flex items-center justify-between gap-3 shrink-0 z-20">
                <span className="truncate">{errorBanner}</span>
                <button
                  type="button"
                  onClick={() => setErrorBanner(null)}
                  className="text-rose-200 hover:text-white font-medium shrink-0 cursor-pointer"
                >
                  Dismiss
                </button>
              </div>
            )}

            <AnimatePresence mode="wait">
              <motion.div
                key={activeViewKey}
                initial={{ opacity: 0, y: 6 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -4 }}
                transition={{ duration: 0.16, ease: [0.22, 1, 0.36, 1] }}
                className="flex-1 flex flex-col min-h-0"
              >
                {activeView.type === "home" ? (
                  <HomeView
                    tracks={tracks}
                    listeningLog={listeningLog}
                    currentPlayingPath={playback.currentPath}
                    onPlayTrack={(track, queue) => {
                      const paths = queue.map((t) => t.path);
                      lastQueueRef.current = paths;
                      setActiveQueuePaths(paths);
                      setQueueSourceLabel("From Listening Recap");
                      api
                        .playTrack(track.path, paths)
                        .catch((err) => setErrorBanner(`Playback error: ${String(err)}`));
                    }}
                  />
                ) : activeView.type === "downloads" ? (
                  <div className="flex-1 flex flex-col min-h-0 pt-14 pb-36">
                    <DownloaderView
                      status={downloaderStatus}
                      jobs={downloadJobs}
                      setupProgress={setupProgress}
                      libraryFolders={folders}
                      downloadedTracks={visibleTracks}
                      currentPlayingPath={playback.currentPath}
                      isPlaying={playback.isPlaying}
                      selectedPaths={selectedPaths}
                      playlists={playlists}
                      onRefreshStatus={handleRefreshDownloaderStatus}
                      onChangeDownloadFolder={handleChangeDownloadFolder}
                      onInstallTools={handleInstallTools}
                      onUpdateYtDlp={handleUpdateYtDlp}
                      onEnqueueDownloads={handleEnqueueDownloads}
                      onClearFinishedJobs={handleClearFinishedJobs}
                      onSelectTrack={handleSelectTrack}
                      onPlayTrack={handlePlayTrack}
                      onEditTrackDetails={handleEditTrackDetails}
                      onOpenTrackLyrics={handleOpenTrackLyrics}
                      onToggleFavourite={handleToggleFavourite}
                      onAddToPlaylist={handleAddToPlaylist}
                      onCreatePlaylistAndAdd={handleCreatePlaylistAndAdd}
                      onMoveTrack={handleMoveTrack}
                      onDeleteTrack={handleDeleteTrack}
                      initialSearchQuery={pendingDownloaderSearch}
                      onInitialSearchConsumed={() => setPendingDownloaderSearch(null)}
                    />
                  </div>
                ) : (
                  <>
                    {activePlaylist && (
                      <PlaylistHeader
                        playlist={activePlaylist}
                        allTracks={tracks}
                        trackCount={visibleTracks.length}
                        totalDurationMs={visibleTracks.reduce(
                          (acc, t) => acc + t.durationMs,
                          0
                        )}
                        isPlayingPlaylist={isPlayingActivePlaylist}
                        shuffleEnabled={playback.shuffle}
                        onPlayAll={() => {
                          if (isPlayingActivePlaylist) {
                            api.togglePlayPause().catch(console.error);
                          } else if (visibleTracks[0]) {
                            handlePlayTrack(visibleTracks[0]);
                          }
                        }}
                        onToggleShuffle={() =>
                          api.setShuffle(!playback.shuffle).catch(console.error)
                        }
                        onAddTracks={handleAddToPlaylist}
                        onUpdatePlaylist={handleUpdatePlaylistDetails}
                        onDeletePlaylist={handleDeletePlaylist}
                      />
                    )}
                    <TrackList
                      tracks={visibleTracks}
                      viewKind={
                        activeView.type === "favourites"
                          ? "favourites"
                          : activeView.type === "playlist"
                          ? "playlist"
                          : activeView.type === "folder"
                          ? "folder"
                          : "all"
                      }
                      hasFolders={folders.length > 0}
                      currentPlayingPath={playback.currentPath}
                      isPlaying={playback.isPlaying}
                      shuffleEnabled={playback.shuffle}
                      onTogglePlayPause={() =>
                        api.togglePlayPause().catch(console.error)
                      }
                      onToggleShuffle={() =>
                        api.setShuffle(!playback.shuffle).catch(console.error)
                      }
                      selectedPaths={selectedPaths}
                      onSelectTrack={handleSelectTrack}
                      onPlayTrack={handlePlayTrack}
                      onPlayNext={(path) => {
                        api.playNext(path).catch(console.error);
                        setActiveQueuePaths((prev) => {
                          const curIdx = playback.currentPath
                            ? prev.indexOf(playback.currentPath)
                            : -1;
                          if (curIdx >= 0) {
                            const next = [...prev];
                            next.splice(curIdx + 1, 0, path);
                            return next;
                          }
                          return [...prev, path];
                        });
                      }}
                      onAddToQueue={(path) => {
                        api.addToQueue(path).catch(console.error);
                        setActiveQueuePaths((prev) => [...prev, path]);
                      }}
                      onDeleteTrack={handleDeleteTrack}
                      onEditTrackDetails={handleEditTrackDetails}
                      onOpenTrackLyrics={handleOpenTrackLyrics}
                      onToggleFavourite={handleToggleFavourite}
                      playlists={playlists}
                      activePlaylistId={
                        activeView.type === "playlist" ? activeView.id : null
                      }
                      onAddToPlaylist={handleAddToPlaylist}
                      onRemoveFromPlaylist={handleRemoveFromPlaylist}
                      onCreatePlaylistAndAdd={handleCreatePlaylistAndAdd}
                      onAddMusicFolder={handleAddMusicFolder}
                      sortField={sortField}
                      sortDirection={sortDirection}
                      onToggleSort={handleToggleSort}
                      onToggleSortDirection={() =>
                        setSortDirection((d) => (d === "asc" ? "desc" : "asc"))
                      }
                      onReorderTracks={handleReorderTracks}
                      searchQuery={searchQuery}
                      listenCountByPath={listenCountByPath}
                      onSearchInDownloader={(query) => {
                        setPendingDownloaderSearch(query);
                        setSearchQuery("");
                        setActiveView({ type: "downloads" });
                      }}
                    />
                  </>
                )}
              </motion.div>
            </AnimatePresence>
          </main>

          {/* Right Detached Floating Glass Panel: Queue | Lyrics | Details (animated width + slide + opacity) */}
          <div
            aria-hidden={!lyricsPanelOpen}
            className={`shrink-0 h-[calc(100%-108px)] overflow-hidden transition-[width,opacity,margin] duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${
              lyricsPanelOpen
                ? "w-[360px] opacity-100 ml-3"
                : "w-0 opacity-0 ml-0 pointer-events-none"
            }`}
          >
            <div
              className={`w-[360px] h-full transition-[transform,opacity] duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${
                lyricsPanelOpen
                  ? "translate-x-0 opacity-100"
                  : "translate-x-4 opacity-0"
              }`}
            >
              <LyricsSidebar
                activeTab={rightPanelTab}
                onSelectTab={setRightPanelTab}
                track={lyricsSidebarTrack}
                isCurrentTrack={
                  lyricsSidebarTrack !== null &&
                  lyricsSidebarTrack.path === playback.currentPath
                }
                isPlaying={playback.isPlaying}
                queueTracks={queueTracks}
                queueSourceLabel={queueSourceLabel}
                onPlayQueueTrack={(track) => {
                  const paths = queueTracks.map((t) => t.path);
                  lastQueueRef.current = paths;
                  api
                    .playTrack(track.path, paths)
                    .catch((err) => setErrorBanner(`Playback error: ${String(err)}`));
                }}
                onToggleFavourite={handleToggleFavourite}
                onEditTrackDetails={handleEditTrackDetails}
                onSeek={(ms) => api.seekTrack(ms).catch(console.error)}
                onOpenSideBySide={(track) =>
                  setLyricsStudio({
                    trackPath: track.path,
                    layout: "side-by-side",
                  })
                }
                onQuickFetchLyrics={handleQuickFetchLyrics}
                onClose={() => setLyricsPanelOpen(false)}
              />
            </div>
          </div>
      </div>

      {/* Full-Width Floating Frosted Bottom Playback Capsule (below both sidebars; center scroll glides behind it) */}
      <PlaybackBar
        currentTrack={currentPlayingTrack}
        playback={playback}
        playlists={playlists}
        rightPanelOpen={lyricsPanelOpen}
        rightPanelTab={rightPanelTab}
        onToggleRightPanelTab={handleToggleRightPanelTab}
        onTogglePlayPause={() => api.togglePlayPause().catch(console.error)}
        onNext={() => api.nextTrack().catch(console.error)}
        onPrevious={() => api.previousTrack().catch(console.error)}
        onSeek={(ms) => api.seekTrack(ms).catch(console.error)}
        onVolumeChange={(v) => api.setVolume(v).catch(console.error)}
        onToggleShuffle={() =>
          api.setShuffle(!playback.shuffle).catch(console.error)
        }
        onCycleRepeat={handleCycleRepeat}
        onToggleFavourite={handleToggleFavourite}
        onInspectCurrent={() => {
          if (currentPlayingTrack) setNowPlayingModalOpen(true);
        }}
        onEditTrackDetails={handleEditTrackDetails}
        onOpenTrackLyrics={handleOpenTrackLyrics}
        onAddToPlaylist={handleAddToPlaylist}
        onCreatePlaylistAndAdd={handleCreatePlaylistAndAdd}
      />

      {/* Centered Popup Modal for Editing Song Details & Multi-Language Lyrics */}
      {editorTracks.length > 0 && (
        <TrackEditorModal
          tracks={editorTracks}
          onSaveTrackTags={handleSaveTrackTags}
          onBatchSaveTags={handleBatchSaveTags}
          onBatchFetchLyrics={handleBatchFetchLyrics}
          onOpenLyricsStudio={(track, layout) =>
            setLyricsStudio({ trackPath: track.path, layout })
          }
          onClose={() => setEditorTrackPaths(null)}
        />
      )}

      {/* Multi-Language / Side-by-Side Lyrics Studio Modal */}
      {lyricsStudioTrack && lyricsStudio && (
        <LyricsStudio
          track={lyricsStudioTrack}
          initialLayout={lyricsStudio.layout}
          onSaveTrackTags={handleSaveTrackTags}
          onClose={() => setLyricsStudio(null)}
        />
      )}

      {/* Settings Modal (WebGL2 GlassDialog: Appearance/Liquid Glass, Sync, App Update Card) */}
      <SettingsModal
        open={settingsModalOpen}
        themeId={themeId}
        glassSettings={glassSettings}
        availableUpdate={availableUpdate}
        onSelectTheme={setThemeId}
        onUpdateGlassSettings={setGlassSettings}
        onOpenSync={() => setSyncModalOpen(true)}
        onUpdateFound={(info) => {
          setAvailableUpdate(info);
          setPendingUpdate(info);
        }}
        onInstallAvailableUpdate={(info) => {
          setSettingsModalOpen(false);
          setPendingUpdate(info);
        }}
        onDismissAvailableUpdate={() => setAvailableUpdate(null)}
        onClose={() => setSettingsModalOpen(false)}
      />

      {/* Redesigned Centered Frosted-Glass Update Available Modal */}
      <UpdateAvailableModal
        update={pendingUpdate}
        onDismiss={() => setPendingUpdate(null)}
      />

      {/* Portable Library Sync Modal */}
      {syncModalOpen && (
        <SyncModal
          onLibrarySynced={applySnapshot}
          onClose={() => setSyncModalOpen(false)}
        />
      )}

      {/* Now Playing Popup (Cover Image + Title + Lyrics Beside Image) */}
      {nowPlayingModalOpen && currentPlayingTrack && (
        <NowPlayingModal
          track={currentPlayingTrack}
          playback={playback}
          onTogglePlayPause={() => api.togglePlayPause().catch(console.error)}
          onNext={() => api.nextTrack().catch(console.error)}
          onPrevious={() => api.previousTrack().catch(console.error)}
          onSeek={(ms) => api.seekTrack(ms).catch(console.error)}
          onToggleShuffle={() => api.setShuffle(!playback.shuffle).catch(console.error)}
          onCycleRepeat={handleCycleRepeat}
          onToggleFavourite={handleToggleFavourite}
          onOpenLyricsStudio={(track) => {
            setNowPlayingModalOpen(false);
            setLyricsStudio({ trackPath: track.path, layout: "side-by-side" });
          }}
          onQuickFetchLyrics={handleQuickFetchLyrics}
          onClose={() => setNowPlayingModalOpen(false)}
        />
      )}

      {/* Global WebGL2 Liquid Glass Toaster (floats cleanly above PlaybackBar) */}
      <GlassToaster side="bottom" align="end" offset={112} gather={false} />
      </div>
    </GlassSurfaceProvider>
  );
};

export default App;
