import React, { useEffect, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { AnimatePresence, motion } from "motion/react";
import { useVirtualizer } from "@tanstack/react-virtual";
import {
  ArrowDown,
  ArrowUp,
  Check,
  ChevronDown,
  Download,
  FolderPlus,
  GripVertical,
  Heart,
  ListPlus,
  MoreHorizontal,
  Music2,
  Pause,
  Play,
  Shuffle,
} from "lucide-react";

import type {
  Playlist,
  SortDirection,
  SortField,
  Track,
} from "../types/music";
import { getCoverUrl } from "../lib/api";
import { formatDuration, formatTotalDuration } from "../lib/format";
import { startPointerReorder, type DragIndicatorState } from "../lib/reorder";
import { PlaylistMenu } from "./PlaylistMenu";

interface TrackListProps {
  tracks: Track[];
  viewKind?: "all" | "favourites" | "folder" | "playlist";
  hasFolders: boolean;
  currentPlayingPath: string | null;
  isPlaying: boolean;
  shuffleEnabled?: boolean;
  onTogglePlayPause?: () => void;
  onToggleShuffle?: () => void;
  selectedPaths: Set<string>;
  onSelectTrack: (
    path: string,
    index: number,
    modifiers: { ctrl: boolean; shift: boolean }
  ) => void;
  onPlayTrack: (track: Track) => void;
  onPlayNext?: (path: string) => void;
  onAddToQueue?: (path: string) => void;
  onDeleteTrack?: (path: string) => Promise<void>;
  onEditTrackDetails: (paths: string[]) => void;
  onOpenTrackLyrics: (path: string) => void;
  onToggleFavourite: (path: string) => void;
  playlists: Playlist[];
  activePlaylistId: number | null;
  onAddToPlaylist: (playlistId: number, paths: string[]) => Promise<void>;
  onRemoveFromPlaylist: (playlistId: number, path: string) => Promise<void>;
  onCreatePlaylistAndAdd: (name: string, paths: string[]) => Promise<void>;
  onAddMusicFolder: () => void;
  sortField: SortField;
  sortDirection: SortDirection;
  onToggleSort: (field: SortField) => void;
  onToggleSortDirection?: () => void;
  onReorderTracks: (fromIndex: number, insertIndex: number) => void;
  searchQuery: string;
  listenCountByPath: Map<string, number>;
  onSearchInDownloader?: (query: string) => void;
}

const ROW_HEIGHT = 56;

function formatDateAdded(ms: number): string {
  if (!ms || ms <= 0) return "—";
  try {
    return new Date(ms).toLocaleDateString(undefined, {
      month: "short",
      day: "numeric",
      year: "numeric",
    });
  } catch {
    return "—";
  }
}

export const TrackList: React.FC<TrackListProps> = ({
  tracks,
  viewKind = "all",
  hasFolders,
  currentPlayingPath,
  isPlaying,
  shuffleEnabled = false,
  onTogglePlayPause,
  onToggleShuffle,
  selectedPaths,
  onSelectTrack,
  onPlayTrack,
  onPlayNext,
  onAddToQueue,
  onDeleteTrack,
  onEditTrackDetails,
  onOpenTrackLyrics,
  onToggleFavourite,
  playlists,
  activePlaylistId,
  onAddToPlaylist,
  onRemoveFromPlaylist,
  onCreatePlaylistAndAdd,
  onAddMusicFolder,
  sortField,
  sortDirection,
  onToggleSort,
  onToggleSortDirection,
  onReorderTracks,
  searchQuery,
  listenCountByPath,
  onSearchInDownloader,
}) => {
  const scrollRef = useRef<HTMLDivElement>(null);
  const sortBtnRef = useRef<HTMLButtonElement>(null);
  const sortPopoverRef = useRef<HTMLDivElement>(null);
  const [sortMenuOpen, setSortMenuOpen] = useState(false);
  const [sortMenuPos, setSortMenuPos] = useState<{ top: number; left: number }>({
    top: 0,
    left: 0,
  });
  const [selectedGenre, setSelectedGenre] = useState<string>("All");
  const [dragState, setDragState] = useState<DragIndicatorState | null>(null);
  const [menuState, setMenuState] = useState<{
    x: number;
    y: number;
    paths: string[];
    rowIndex: number;
    showTrackActions: boolean;
  } | null>(null);
  const [confirmDeletePath, setConfirmDeletePath] = useState<string | null>(null);
  const [deletingTrack, setDeletingTrack] = useState(false);

  // 400ms left-click & hold gesture support (cancels on pointerup or drag > 6px)
  const holdTimerRef = useRef<number | null>(null);
  const holdOriginRef = useRef<{ x: number; y: number } | null>(null);
  const suppressNextClickRef = useRef(false);

  const cancelHoldTimer = () => {
    if (holdTimerRef.current !== null) {
      window.clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
    holdOriginRef.current = null;
  };

  useEffect(() => {
    return () => cancelHoldTimer();
  }, []);

  // Reset genre filter when switching views
  useEffect(() => {
    setSelectedGenre("All");
  }, [viewKind, activePlaylistId]);

  const computeSortMenuPos = () => {
    const rect = sortBtnRef.current?.getBoundingClientRect();
    if (!rect) return;
    const menuWidth = 196;
    const approxHeight = 286;
    const left = Math.max(
      10,
      Math.min(rect.right - menuWidth, window.innerWidth - menuWidth - 12)
    );
    const spaceBelow = window.innerHeight - rect.bottom;
    const top =
      spaceBelow >= approxHeight + 16
        ? rect.bottom + 8
        : Math.max(10, rect.top - approxHeight - 8);
    setSortMenuPos({ top, left });
  };

  useEffect(() => {
    if (!sortMenuOpen) return;
    const onMouseDown = (e: MouseEvent) => {
      const target = e.target as Node;
      if (
        sortPopoverRef.current?.contains(target) ||
        sortBtnRef.current?.contains(target)
      ) {
        return;
      }
      setSortMenuOpen(false);
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setSortMenuOpen(false);
    };
    const onViewportChange = () => setSortMenuOpen(false);

    window.addEventListener("mousedown", onMouseDown);
    window.addEventListener("keydown", onKeyDown);
    window.addEventListener("scroll", onViewportChange, true);
    window.addEventListener("resize", onViewportChange);
    return () => {
      window.removeEventListener("mousedown", onMouseDown);
      window.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("scroll", onViewportChange, true);
      window.removeEventListener("resize", onViewportChange);
    };
  }, [sortMenuOpen]);

  const isFavouritesView = viewKind === "favourites";

  // Extract unique genres present in the user's favourited tracks
  const favouriteGenres = useMemo(() => {
    if (!isFavouritesView) return [];
    const counts = new Map<string, number>();
    for (const t of tracks) {
      const g = t.genre?.trim();
      if (g && g.toLowerCase() !== "unknown" && g.toLowerCase() !== "unknown genre") {
        counts.set(g, (counts.get(g) ?? 0) + 1);
      }
    }
    const sorted = Array.from(counts.entries())
      .sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]))
      .map(([g]) => g);
    return sorted.length > 0 ? ["All", ...sorted] : [];
  }, [isFavouritesView, tracks]);

  const displayedTracks = useMemo(() => {
    if (!isFavouritesView || selectedGenre === "All") return tracks;
    return tracks.filter(
      (t) => t.genre?.trim().toLowerCase() === selectedGenre.toLowerCase()
    );
  }, [isFavouritesView, selectedGenre, tracks]);

  const totalDurationMs = useMemo(
    () => displayedTracks.reduce((acc, t) => acc + t.durationMs, 0),
    [displayedTracks]
  );

  const isPlayingInList = useMemo(
    () =>
      isPlaying &&
      currentPlayingPath !== null &&
      displayedTracks.some((t) => t.path === currentPlayingPath),
    [isPlaying, currentPlayingPath, displayedTracks]
  );

  const canDragReorder =
    searchQuery.trim().length === 0 &&
    selectedGenre === "All" &&
    displayedTracks.length > 1;

  const virtualizer = useVirtualizer({
    count: displayedTracks.length,
    getScrollElement: () => scrollRef.current,
    estimateSize: () => ROW_HEIGHT,
    overscan: 12,
  });

  const sortOptions: Array<{ field: SortField; label: string }> = useMemo(
    () => [
      { field: "custom", label: "Custom order" },
      { field: "title", label: "Title" },
      { field: "artist", label: "Artist" },
      { field: "album", label: "Album" },
      {
        field: "recent",
        label: activePlaylistId !== null ? "Added to playlist" : "Recently added",
      },
      { field: "duration", label: "Duration" },
      { field: "listens", label: "Listen Count" },
    ],
    [activePlaylistId]
  );

  const activeSortLabel =
    sortOptions.find((o) => o.field === sortField)?.label ?? "Custom order";

  const openMenuAt = (
    clientX: number,
    clientY: number,
    trackPath: string,
    rowIndex: number,
    showTrackActions: boolean
  ) => {
    const targetPaths =
      selectedPaths.has(trackPath) && selectedPaths.size > 1
        ? Array.from(selectedPaths)
        : [trackPath];
    setMenuState({
      x: clientX,
      y: clientY,
      paths: targetPaths,
      rowIndex,
      showTrackActions,
    });
  };

  const openMenuForTrack = (
    e: React.MouseEvent,
    trackPath: string,
    rowIndex: number,
    showTrackActions: boolean
  ) => {
    e.preventDefault();
    e.stopPropagation();
    openMenuAt(e.clientX, e.clientY, trackPath, rowIndex, showTrackActions);
  };

  const handleHeroPlayClick = () => {
    if (displayedTracks.length === 0) return;
    if (isPlayingInList && onTogglePlayPause) {
      onTogglePlayPause();
    } else {
      onPlayTrack(displayedTracks[0]);
    }
  };

  const renderSortDropdown = () => (
    <div className="relative inline-flex items-center gap-1.5">
      <motion.button
        ref={sortBtnRef}
        whileTap={{ scale: 0.97 }}
        type="button"
        onClick={() => {
          if (!sortMenuOpen) {
            computeSortMenuPos();
            setSortMenuOpen(true);
          } else {
            setSortMenuOpen(false);
          }
        }}
        className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full liquid-glass-pill text-xs font-medium text-slate-200 hover:text-white transition-colors cursor-pointer"
      >
        <span>{activeSortLabel}</span>
        <ChevronDown
          className={`w-3.5 h-3.5 text-slate-400 transition-transform duration-150 ${
            sortMenuOpen ? "rotate-180" : ""
          }`}
        />
      </motion.button>

      {sortField !== "custom" && (
        <motion.button
          whileTap={{ scale: 0.92 }}
          type="button"
          onClick={() =>
            onToggleSortDirection
              ? onToggleSortDirection()
              : onToggleSort(sortField)
          }
          className="p-1.5 rounded-full liquid-glass-pill text-slate-300 hover:text-white transition-colors cursor-pointer"
          title={
            sortDirection === "asc"
              ? "Ascending (click to reverse)"
              : "Descending (click to reverse)"
          }
        >
          {sortDirection === "asc" ? (
            <ArrowUp className="w-3.5 h-3.5" />
          ) : (
            <ArrowDown className="w-3.5 h-3.5" />
          )}
        </motion.button>
      )}

      {createPortal(
        <AnimatePresence>
          {sortMenuOpen && (
            <motion.div
              ref={sortPopoverRef}
              initial={{ opacity: 0, y: -4, scale: 0.96 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, y: -4, scale: 0.96 }}
              transition={{ type: "spring", stiffness: 440, damping: 32 }}
              style={{ top: sortMenuPos.top, left: sortMenuPos.left }}
              onClick={(e) => e.stopPropagation()}
              className="fixed z-[9999] liquid-glass-popover rounded-2xl w-[196px] p-1.5 text-xs text-slate-200 select-none"
            >
              <div className="px-2.5 py-1 text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                Sort by
              </div>
              {sortOptions.map((opt) => {
                const active = sortField === opt.field;
                return (
                  <button
                    key={opt.field}
                    type="button"
                    onClick={() => {
                      onToggleSort(opt.field);
                      setSortMenuOpen(false);
                    }}
                    className={`w-full flex items-center justify-between gap-2 px-2.5 py-2 rounded-xl text-left transition-colors cursor-pointer ${
                      active
                        ? "bg-white/[0.14] text-white font-semibold"
                        : "text-slate-200 hover:bg-white/[0.08] hover:text-white"
                    }`}
                  >
                    <span>{opt.label}</span>
                    {active && <Check className="w-3.5 h-3.5 shrink-0" />}
                  </button>
                );
              })}
            </motion.div>
          )}
        </AnimatePresence>,
        document.body
      )}
    </div>
  );

  if (!hasFolders) {
    return (
      <div className="flex-1 flex flex-col items-center justify-center p-8 text-center">
        <div className="w-14 h-14 rounded-2xl liquid-glass-card flex items-center justify-center mb-4">
          <Music2 className="w-7 h-7 text-[var(--app-accent)]" />
        </div>
        <h3 className="text-base font-semibold text-slate-100 mb-1.5">
          Your music library is empty
        </h3>
        <p className="text-xs text-slate-400 max-w-sm mb-5 leading-relaxed">
          Add a Windows folder containing MP3, FLAC, WAV, OGG, or M4A audio files to
          start listening and managing embedded tags &amp; lyrics.
        </p>
        <motion.button
          whileHover={{ scale: 1.03 }}
          whileTap={{ scale: 0.97 }}
          type="button"
          onClick={onAddMusicFolder}
          className="inline-flex items-center gap-2 px-4 py-2 rounded-full text-xs font-semibold bg-[var(--app-accent)] text-[var(--app-accent-fg)] cursor-pointer"
        >
          <FolderPlus className="w-4 h-4" />
          <span>Add Music Folder</span>
        </motion.button>
      </div>
    );
  }

  if (tracks.length === 0) {
    const trimmedQuery = searchQuery.trim();
    return (
      <div className="flex-1 flex flex-col items-center justify-center p-8 text-center">
        <Music2 className="w-9 h-9 text-slate-700 mb-3" />
        <p className="text-sm font-medium text-slate-200">
          {trimmedQuery ? "No songs match your filter" : "No songs in this view"}
        </p>
        <p className="text-xs text-slate-400 mt-1 max-w-sm">
          {trimmedQuery
            ? `"${trimmedQuery}" wasn't found in your library. Want to download it with Song Downloader?`
            : isFavouritesView
            ? "Tap the heart icon on any song to add it to Favourite."
            : "Add songs to this view or select another folder."}
        </p>
        {trimmedQuery && onSearchInDownloader && (
          <motion.button
            whileHover={{ scale: 1.03 }}
            whileTap={{ scale: 0.97 }}
            type="button"
            onClick={() => onSearchInDownloader(trimmedQuery)}
            className="mt-4 inline-flex items-center gap-2 px-4 py-2 rounded-full text-xs font-semibold bg-[var(--app-accent)] text-[var(--app-accent-fg)] cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" />
            <span>Search &ldquo;{trimmedQuery}&rdquo; in Song Downloader</span>
          </motion.button>
        )}
      </div>
    );
  }

  const virtualItems = virtualizer.getVirtualItems();
  const gridColsClass = isFavouritesView
    ? "grid-cols-[36px_minmax(0,2.2fr)_minmax(0,1.2fr)_110px_68px_56px]"
    : "grid-cols-[minmax(0,2.4fr)_minmax(0,1.4fr)_64px_96px]";

  return (
    <div className="flex-1 flex flex-col min-h-0 bg-transparent">
      {/* Favourite Hero Header + Genre Pill Bar */}
      {isFavouritesView ? (
        <div className="relative px-6 pt-16 pb-4 overflow-hidden shrink-0">
          {/* Subtle Ambient Gradient */}
          <div
            className="pointer-events-none absolute inset-0"
            style={{
              background:
                "radial-gradient(90% 130% at 14% 0%, rgba(124, 114, 246, 0.24) 0%, rgba(196, 165, 248, 0.12) 42%, transparent 78%)",
            }}
          />

          <div className="relative z-10 space-y-4">
            <div className="flex flex-col sm:flex-row sm:items-end gap-5">
              {/* Smooth Indigo-Lavender Gradient Heart Artwork */}
              <div className="w-32 h-32 sm:w-36 sm:h-36 rounded-2xl bg-gradient-to-br from-[#5B6CF9] via-[#8B7CF6] to-[#C8A7F8] flex items-center justify-center shrink-0 shadow-2xl shadow-black/45 border border-white/20">
                <Heart className="w-14 h-14 text-white fill-white drop-shadow" />
              </div>

              <div className="min-w-0 flex-1 space-y-2">
                <h1 className="font-editorial text-3xl sm:text-4xl font-extrabold text-white tracking-tight">
                  Favourite
                </h1>
                <p className="text-xs text-slate-300/85 tabular-nums">
                  {displayedTracks.length}{" "}
                  {displayedTracks.length === 1 ? "song" : "songs"}
                  {displayedTracks.length > 0
                    ? `, ${formatTotalDuration(totalDurationMs)}`
                    : ""}
                </p>

                {/* Hero Controls + Frosted Sort Dropdown */}
                <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
                  <div className="flex items-center gap-2.5">
                    <motion.button
                      whileHover={{ scale: 1.05 }}
                      whileTap={{ scale: 0.95 }}
                      type="button"
                      onClick={handleHeroPlayClick}
                      disabled={displayedTracks.length === 0}
                      className="w-12 h-12 rounded-full flex items-center justify-center bg-white text-black shadow-lg shadow-black/40 disabled:bg-white/15 disabled:text-white/35 transition-colors cursor-pointer"
                      title={isPlayingInList ? "Pause" : "Play Favourite"}
                    >
                      {isPlayingInList ? (
                        <Pause className="w-5 h-5 fill-current" />
                      ) : (
                        <Play className="w-5 h-5 fill-current ml-0.5" />
                      )}
                    </motion.button>

                    {onToggleShuffle && (
                      <motion.button
                        whileHover={{ scale: 1.06 }}
                        whileTap={{ scale: 0.92 }}
                        type="button"
                        onClick={onToggleShuffle}
                        className={`w-10 h-10 rounded-full flex items-center justify-center transition-colors cursor-pointer ${
                          shuffleEnabled
                            ? "text-white bg-white/[0.14]"
                            : "text-slate-300 hover:text-white hover:bg-white/[0.08]"
                        }`}
                        title={shuffleEnabled ? "Shuffle: On" : "Shuffle: Off"}
                      >
                        <Shuffle className="w-[18px] h-[18px]" />
                      </motion.button>
                    )}
                  </div>

                  {renderSortDropdown()}
                </div>
              </div>
            </div>

            {/* Horizontal Genre Pill Filter Bar (frosted grey active pills) */}
            {favouriteGenres.length > 0 && (
              <div className="flex items-center gap-2 overflow-x-auto scrollbar-none pb-0.5">
                {favouriteGenres.map((genre) => {
                  const active = selectedGenre === genre;
                  return (
                    <motion.button
                      key={genre}
                      whileTap={{ scale: 0.96 }}
                      type="button"
                      onClick={() => setSelectedGenre(genre)}
                      className={`px-3.5 py-1.5 rounded-full text-xs font-medium whitespace-nowrap border transition-colors cursor-pointer ${
                        active
                          ? "bg-white/[0.18] text-white border-white/20 font-semibold shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
                          : "bg-white/[0.05] border-white/10 text-slate-300 hover:text-white hover:bg-white/[0.1]"
                      }`}
                    >
                      {genre}
                    </motion.button>
                  );
                })}
              </div>
            )}
          </div>
        </div>
      ) : (
        /* Clean Right-Aligned Sort Toolbar (All Songs / Playlist / Folder) */
        <div
          className={`px-5 pb-2.5 flex items-center justify-end gap-2 shrink-0 select-none ${
            viewKind === "playlist" ? "pt-3" : "pt-16"
          }`}
        >
          {renderSortDropdown()}
        </div>
      )}

      {/* Static Non-Clickable Column Headers (sorting is exclusively via the Sort pill) */}
      <div
        className={`grid ${gridColsClass} items-center gap-3 px-5 h-9 border-b border-white/[0.08] text-[11px] font-semibold uppercase tracking-wider text-slate-500 shrink-0 select-none`}
      >
        {isFavouritesView && <div />}
        <div className={`truncate ${isFavouritesView ? "" : "pl-14"}`}>Title</div>
        <div className="truncate">Album</div>
        {isFavouritesView && <div className="truncate">Date added</div>}
        {isFavouritesView && <div />}
        <div className="text-right">Time</div>
        {!isFavouritesView && <div />}
      </div>

      {/* Virtualized Track Rows (pb-36 so final rows scroll completely clear above the 96px dock) */}
      <div ref={scrollRef} className="flex-1 overflow-y-auto px-2.5 pt-1.5 pb-36">
        <div
          style={{
            height: `${virtualizer.getTotalSize()}px`,
            width: "100%",
            position: "relative",
          }}
        >
          {virtualItems.map((virtualRow) => {
            const track = displayedTracks[virtualRow.index];
            const isCurrent = currentPlayingPath === track.path;
            const isSelected = selectedPaths.has(track.path);
            const coverUrl = getCoverUrl(track.coverHash);
            const isDraggingThis =
              dragState?.group === "track-list" &&
              dragState.fromIndex === virtualRow.index;
            const showLineBefore =
              dragState?.group === "track-list" &&
              dragState.insertIndex === virtualRow.index &&
              dragState.fromIndex !== virtualRow.index &&
              dragState.fromIndex + 1 !== virtualRow.index;
            const showLineAfter =
              virtualRow.index === displayedTracks.length - 1 &&
              dragState?.group === "track-list" &&
              dragState.insertIndex === displayedTracks.length &&
              dragState.fromIndex !== displayedTracks.length - 1;

            return (
              <div
                key={track.path}
                data-drag-group="track-list"
                data-drag-index={virtualRow.index}
                style={{
                  position: "absolute",
                  top: 0,
                  left: 0,
                  width: "100%",
                  height: `${virtualRow.size}px`,
                  transform: `translateY(${virtualRow.start}px)`,
                }}
                onPointerDown={(e) => {
                  // Left-click hold (~400ms without dragging) opens the frosted context menu
                  if (
                    e.button === 0 &&
                    !(e.target as HTMLElement | null)?.closest("button")
                  ) {
                    const startX = e.clientX;
                    const startY = e.clientY;
                    holdOriginRef.current = { x: startX, y: startY };
                    if (holdTimerRef.current !== null) {
                      window.clearTimeout(holdTimerRef.current);
                    }
                    holdTimerRef.current = window.setTimeout(() => {
                      holdTimerRef.current = null;
                      suppressNextClickRef.current = true;
                      openMenuAt(startX, startY, track.path, virtualRow.index, true);
                    }, 400);
                  }

                  if (canDragReorder) {
                    startPointerReorder({
                      event: e,
                      group: "track-list",
                      fromIndex: virtualRow.index,
                      itemCount: displayedTracks.length,
                      label: track.title,
                      scrollContainer: scrollRef.current,
                      onUpdate: (state) => {
                        if (state) cancelHoldTimer();
                        setDragState(state);
                      },
                      onCommit: onReorderTracks,
                    });
                  }
                }}
                onPointerMove={(e) => {
                  const origin = holdOriginRef.current;
                  if (
                    origin &&
                    Math.hypot(e.clientX - origin.x, e.clientY - origin.y) > 6
                  ) {
                    cancelHoldTimer();
                  }
                }}
                onPointerUp={cancelHoldTimer}
                onPointerCancel={cancelHoldTimer}
                onPointerLeave={cancelHoldTimer}
                onClick={(e) => {
                  if (suppressNextClickRef.current) {
                    suppressNextClickRef.current = false;
                    return;
                  }
                  const multi = e.ctrlKey || e.metaKey || e.shiftKey;
                  onSelectTrack(track.path, virtualRow.index, {
                    ctrl: e.ctrlKey || e.metaKey,
                    shift: e.shiftKey,
                  });
                  if (!multi) {
                    onPlayTrack(track);
                  }
                }}
                onContextMenu={(e) =>
                  openMenuForTrack(e, track.path, virtualRow.index, true)
                }
                className={`group grid ${gridColsClass} items-center gap-3 px-3 rounded-lg transition-colors cursor-default ${
                  isDraggingThis
                    ? "opacity-40 bg-white/[0.06]"
                    : isCurrent
                    ? "bg-white/[0.07]"
                    : isSelected
                    ? "bg-white/[0.09]"
                    : "hover:bg-white/[0.04]"
                }`}
              >
                {showLineBefore && (
                  <div className="absolute top-0 left-3 right-3 h-0.5 rounded-full bg-[var(--app-accent)] pointer-events-none z-10" />
                )}
                {showLineAfter && (
                  <div className="absolute bottom-0 left-3 right-3 h-0.5 rounded-full bg-[var(--app-accent)] pointer-events-none z-10" />
                )}

                {/* # / Playing Indicator (Favourite view) */}
                {isFavouritesView && (
                  <div className="flex items-center justify-center text-xs tabular-nums">
                    {isCurrent && isPlaying ? (
                      <div className="h-4 flex items-end justify-center gap-0.5">
                        <span className="w-0.5 bg-[var(--app-accent)] rounded-full eq-bar-1" />
                        <span className="w-0.5 bg-[var(--app-accent)] rounded-full eq-bar-2" />
                        <span className="w-0.5 bg-[var(--app-accent)] rounded-full eq-bar-3" />
                      </div>
                    ) : (
                      <>
                        <span
                          className={`group-hover:hidden ${
                            isCurrent
                              ? "text-[var(--app-accent)] font-semibold"
                              : "text-slate-500"
                          }`}
                        >
                          {virtualRow.index + 1}
                        </span>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            onPlayTrack(track);
                          }}
                          className="hidden group-hover:flex items-center justify-center text-white cursor-pointer"
                          title="Play song"
                        >
                          <Play className="w-3.5 h-3.5 fill-current" />
                        </button>
                      </>
                    )}
                  </div>
                )}

                {/* Grip + Artwork + Title & Artist (+ Bold Listen Count only when sorted by Listen Count) */}
                <div className="flex items-center gap-2.5 min-w-0">
                  {!isFavouritesView && (
                    <GripVertical
                      className={`w-3.5 h-3.5 shrink-0 transition-opacity ${
                        canDragReorder
                          ? "text-slate-600 opacity-0 group-hover:opacity-100 cursor-grab"
                          : "opacity-0 pointer-events-none"
                      }`}
                    />
                  )}
                  <div className="relative w-10 h-10 rounded-lg bg-white/[0.05] border border-white/10 overflow-hidden shrink-0 flex items-center justify-center">
                    {coverUrl ? (
                      <img
                        src={coverUrl}
                        alt=""
                        loading="lazy"
                        className="w-full h-full object-cover"
                      />
                    ) : (
                      <Music2 className="w-4 h-4 text-slate-600" />
                    )}

                    {!isFavouritesView &&
                      (isCurrent && isPlaying ? (
                        <div className="absolute inset-0 bg-black/60 flex items-end justify-center gap-0.5 pb-2">
                          <span className="w-0.5 bg-[var(--app-accent)] rounded-full eq-bar-1" />
                          <span className="w-0.5 bg-[var(--app-accent)] rounded-full eq-bar-2" />
                          <span className="w-0.5 bg-[var(--app-accent)] rounded-full eq-bar-3" />
                        </div>
                      ) : (
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            onPlayTrack(track);
                          }}
                          className="absolute inset-0 bg-black/60 opacity-0 group-hover:opacity-100 flex items-center justify-center transition-opacity cursor-pointer"
                          title="Play song"
                        >
                          <Play className="w-3.5 h-3.5 text-[var(--app-accent)] fill-current ml-0.5" />
                        </button>
                      ))}
                  </div>

                  <div className="min-w-0 flex-1">
                    <div
                      className={`text-[13px] truncate leading-tight ${
                        isCurrent
                          ? "text-[var(--app-accent)] font-semibold"
                          : "text-slate-100 font-medium"
                      }`}
                      title={track.title}
                    >
                      {track.title}
                    </div>
                    <div className="flex items-center gap-1.5 min-w-0 mt-0.5">
                      <span
                        className="text-[11px] text-slate-400 truncate"
                        title={track.artist}
                      >
                        {track.artist}
                      </span>
                      {sortField === "listens" &&
                        (() => {
                          const listens = listenCountByPath.get(track.path) ?? 0;
                          return (
                            <span className="text-[11px] font-bold text-[var(--app-accent)] tabular-nums shrink-0">
                              · {listens === 1 ? "1 listen" : `${listens} listens`}
                            </span>
                          );
                        })()}
                    </div>
                  </div>
                </div>

                {/* Album */}
                <div
                  className="text-xs text-slate-400 truncate"
                  title={track.album}
                >
                  {track.album}
                </div>

                {/* Date Added (Favourite view) */}
                {isFavouritesView && (
                  <div className="text-xs text-slate-400 truncate tabular-nums">
                    {formatDateAdded(track.addedAt || track.modifiedMs)}
                  </div>
                )}

                {/* Pink Heart & More Menu (Favourite view) */}
                {isFavouritesView && (
                  <div className="flex items-center justify-center gap-0.5">
                    <motion.button
                      whileTap={{ scale: 0.85 }}
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        onToggleFavourite(track.path);
                      }}
                      className="p-1.5 rounded-full text-[#FF83AC] hover:bg-[#FF83AC]/15 transition-colors cursor-pointer"
                      title="Remove from Favourite"
                    >
                      <Heart className="w-4 h-4 fill-[#FF83AC]" />
                    </motion.button>
                    <motion.button
                      whileTap={{ scale: 0.88 }}
                      type="button"
                      onClick={(e) =>
                        openMenuForTrack(e, track.path, virtualRow.index, true)
                      }
                      className="p-1.5 rounded-full text-slate-400 opacity-0 group-hover:opacity-100 hover:text-white hover:bg-white/[0.08] transition-all cursor-pointer"
                      title="More options (Edit, Lyrics, Playlist)"
                    >
                      <MoreHorizontal className="w-3.5 h-3.5" />
                    </motion.button>
                  </div>
                )}

                {/* Duration */}
                <div className="text-xs text-slate-500 text-right tabular-nums">
                  {formatDuration(track.durationMs)}
                </div>

                {/* Favourite, Add to Playlist & Overflow Menu (Standard views) */}
                {!isFavouritesView && (
                  <div className="flex items-center justify-end gap-0.5">
                    <motion.button
                      whileTap={{ scale: 0.85 }}
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        onToggleFavourite(track.path);
                      }}
                      className={`p-1.5 rounded-full transition-colors cursor-pointer ${
                        track.isFavourite
                          ? "text-[#FF83AC] hover:bg-[#FF83AC]/15"
                          : "text-slate-500 opacity-50 group-hover:opacity-100 hover:text-slate-200 hover:bg-white/[0.08]"
                      }`}
                      title={
                        track.isFavourite
                          ? "Remove from Favourite"
                          : "Add to Favourite"
                      }
                    >
                      <Heart
                        className={`w-3.5 h-3.5 ${
                          track.isFavourite ? "fill-[#FF83AC]" : ""
                        }`}
                      />
                    </motion.button>

                    <motion.button
                      whileTap={{ scale: 0.88 }}
                      type="button"
                      onClick={(e) =>
                        openMenuForTrack(e, track.path, virtualRow.index, false)
                      }
                      className="p-1.5 rounded-full text-slate-500 opacity-60 group-hover:opacity-100 hover:text-slate-100 hover:bg-white/[0.08] transition-colors cursor-pointer"
                      title="Add to Playlist"
                    >
                      <ListPlus className="w-3.5 h-3.5" />
                    </motion.button>

                    <motion.button
                      whileTap={{ scale: 0.88 }}
                      type="button"
                      onClick={(e) =>
                        openMenuForTrack(e, track.path, virtualRow.index, true)
                      }
                      className="p-1.5 rounded-full text-slate-500 opacity-0 group-hover:opacity-100 hover:text-white hover:bg-white/[0.08] transition-all cursor-pointer"
                      title="More options (Edit, Lyrics, Playlist)"
                    >
                      <MoreHorizontal className="w-3.5 h-3.5" />
                    </motion.button>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </div>

      {dragState && (
        <div
          style={{ left: dragState.x + 14, top: dragState.y + 10 }}
          className="fixed z-50 pointer-events-none px-2.5 py-1 rounded-lg liquid-glass-popover text-xs font-medium text-[var(--app-accent)] max-w-[240px] truncate"
        >
          {dragState.label}
        </div>
      )}

      <AnimatePresence>
        {menuState && (
          <PlaylistMenu
            x={menuState.x}
            y={menuState.y}
            trackPaths={menuState.paths}
            isFavourite={
              menuState.paths.length === 1
                ? displayedTracks.find((t) => t.path === menuState.paths[0])
                    ?.isFavourite ?? false
                : false
            }
            playlists={playlists}
            activePlaylistId={activePlaylistId}
            canMoveDownInPlaylist={
              activePlaylistId !== null &&
              menuState.rowIndex >= 0 &&
              menuState.rowIndex < displayedTracks.length - 1
            }
            showTrackActions={menuState.showTrackActions}
            onClose={() => setMenuState(null)}
            onPlayTrackPath={(path) => {
              const target = displayedTracks.find((t) => t.path === path);
              if (target) onPlayTrack(target);
            }}
            onPlayNext={onPlayNext}
            onAddToQueue={onAddToQueue}
            onToggleFavourite={onToggleFavourite}
            onEditTrackDetails={onEditTrackDetails}
            onOpenTrackLyrics={onOpenTrackLyrics}
            onMoveDownInPlaylist={() => {
              if (
                menuState.rowIndex >= 0 &&
                menuState.rowIndex < displayedTracks.length - 1
              ) {
                onReorderTracks(menuState.rowIndex, menuState.rowIndex + 2);
              }
            }}
            onMoveToBottomInPlaylist={() => {
              if (
                menuState.rowIndex >= 0 &&
                menuState.rowIndex < displayedTracks.length - 1
              ) {
                onReorderTracks(menuState.rowIndex, displayedTracks.length);
              }
            }}
            onDeleteTrack={
              onDeleteTrack ? (path) => setConfirmDeletePath(path) : undefined
            }
            onAddToPlaylist={onAddToPlaylist}
            onRemoveFromPlaylist={onRemoveFromPlaylist}
            onCreateAndAdd={onCreatePlaylistAndAdd}
          />
        )}
      </AnimatePresence>

      {/* Confirm Remove from Library Modal */}
      {confirmDeletePath && onDeleteTrack && (
        <div
          className="fixed inset-0 z-[120] bg-black/65 flex items-center justify-center p-4"
          onClick={() => !deletingTrack && setConfirmDeletePath(null)}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="glass-popover w-full max-w-sm overflow-hidden text-slate-100"
          >
            <div className="p-5 space-y-2">
              <h3 className="text-sm font-semibold text-white">
                Remove from library?
              </h3>
              <p className="text-xs text-slate-300 leading-relaxed">
                This deletes the audio file from disk and removes it from your
                library and playlists.
              </p>
            </div>
            <div className="px-5 py-3 bg-white/[0.03] border-t border-white/10 flex items-center justify-end gap-2">
              <button
                type="button"
                disabled={deletingTrack}
                onClick={() => setConfirmDeletePath(null)}
                className="px-3.5 py-1.5 rounded-full text-xs text-slate-300 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={deletingTrack}
                onClick={async () => {
                  setDeletingTrack(true);
                  try {
                    await onDeleteTrack(confirmDeletePath);
                    setConfirmDeletePath(null);
                  } finally {
                    setDeletingTrack(false);
                  }
                }}
                className="px-4 py-1.5 rounded-full text-xs font-semibold bg-[#FF3B48] hover:bg-[#ff525e] text-white disabled:opacity-50 transition-colors cursor-pointer"
              >
                {deletingTrack ? "Removing..." : "Remove"}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
