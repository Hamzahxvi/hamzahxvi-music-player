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
  Music2,
  Pause,
  Pencil,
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
import { useOutsideClick } from "../hooks/use-outside-click";
import { CloseIcon } from "./expandable-card-demo-standard";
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
  const sortMenuRef = useRef<HTMLDivElement>(null);
  const [sortMenuOpen, setSortMenuOpen] = useState(false);
  const [selectedGenre, setSelectedGenre] = useState<string>("All");
  const [dragState, setDragState] = useState<DragIndicatorState | null>(null);
  const [menuState, setMenuState] = useState<{
    x: number;
    y: number;
    paths: string[];
    showTrackActions: boolean;
  } | null>(null);
  const [expandedTrack, setExpandedTrack] = useState<Track | null>(null);
  const expandedCardRef = useRef<HTMLDivElement>(null);

  // Reset genre filter when switching views
  useEffect(() => {
    setSelectedGenre("All");
  }, [viewKind, activePlaylistId]);

  useEffect(() => {
    if (!sortMenuOpen) return;
    const onMouseDown = (e: MouseEvent) => {
      if (sortMenuRef.current && !sortMenuRef.current.contains(e.target as Node)) {
        setSortMenuOpen(false);
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setSortMenuOpen(false);
    };
    window.addEventListener("mousedown", onMouseDown);
    window.addEventListener("keydown", onKeyDown);
    return () => {
      window.removeEventListener("mousedown", onMouseDown);
      window.removeEventListener("keydown", onKeyDown);
    };
  }, [sortMenuOpen]);

  useEffect(() => {
    if (!expandedTrack) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") setExpandedTrack(null);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [expandedTrack]);

  useOutsideClick(expandedCardRef, () => setExpandedTrack(null));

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

  const openMenuForTrack = (
    e: React.MouseEvent,
    trackPath: string,
    showTrackActions: boolean
  ) => {
    e.preventDefault();
    e.stopPropagation();
    const targetPaths =
      selectedPaths.has(trackPath) && selectedPaths.size > 1
        ? Array.from(selectedPaths)
        : [trackPath];
    setMenuState({
      x: e.clientX,
      y: e.clientY,
      paths: targetPaths,
      showTrackActions,
    });
  };

  const renderSortIcon = (field: SortField) => {
    if (sortField !== field) return null;
    return sortDirection === "asc" ? (
      <ArrowUp className="w-3 h-3 text-[var(--app-accent)] inline ml-1" />
    ) : (
      <ArrowDown className="w-3 h-3 text-[var(--app-accent)] inline ml-1" />
    );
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
    <div ref={sortMenuRef} className="relative inline-flex items-center gap-1.5">
      <motion.button
        whileTap={{ scale: 0.97 }}
        type="button"
        onClick={() => setSortMenuOpen((o) => !o)}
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

      <AnimatePresence>
        {sortMenuOpen && (
          <motion.div
            initial={{ opacity: 0, y: 6, scale: 0.96 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 4, scale: 0.96 }}
            transition={{ type: "spring", stiffness: 440, damping: 32 }}
            className="liquid-glass-popover absolute right-0 top-full mt-2 w-48 p-1.5 z-50 text-xs text-slate-200"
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
                  className={`w-full flex items-center justify-between gap-2 px-2.5 py-2 rounded-lg text-left transition-colors cursor-pointer ${
                    active
                      ? "bg-white/[0.1] text-[var(--app-accent)] font-semibold"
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
      </AnimatePresence>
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
    ? "grid-cols-[36px_minmax(0,2.2fr)_minmax(0,1.2fr)_110px_40px_60px]"
    : "grid-cols-[minmax(0,2.4fr)_minmax(0,1.4fr)_64px_72px]";

  return (
    <div className="flex-1 flex flex-col min-h-0 bg-transparent">
      {/* Favourite Hero Header + Genre Pill Bar */}
      {isFavouritesView ? (
        <div className="relative px-6 pt-6 pb-4 border-b border-white/10 overflow-hidden shrink-0">
          {/* Subtle Ambient Gradient */}
          <div
            className="pointer-events-none absolute inset-0"
            style={{
              background:
                "radial-gradient(90% 130% at 12% 0%, rgba(236, 72, 153, 0.20) 0%, rgba(99, 102, 241, 0.14) 38%, transparent 78%)",
            }}
          />

          <div className="relative z-10 space-y-4">
            <div className="flex flex-col sm:flex-row sm:items-end gap-5">
              {/* Vibrant Rounded-Square Gradient Heart Artwork */}
              <div className="w-32 h-32 sm:w-36 sm:h-36 rounded-2xl bg-gradient-to-br from-indigo-500 via-fuchsia-500 to-rose-400 flex items-center justify-center shrink-0 shadow-2xl shadow-black/50 border border-white/20">
                <Heart className="w-14 h-14 text-white fill-white drop-shadow" />
              </div>

              <div className="min-w-0 flex-1 space-y-2">
                <span className="text-[11px] font-semibold uppercase tracking-[0.16em] text-slate-300/80">
                  Collection
                </span>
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
                        whileHover={{ scale: 1.05 }}
                        whileTap={{ scale: 0.95 }}
                        type="button"
                        onClick={onToggleShuffle}
                        className={`w-10 h-10 rounded-full flex items-center justify-center liquid-glass-pill transition-colors cursor-pointer ${
                          shuffleEnabled
                            ? "text-[var(--app-accent)] border-[var(--app-accent)]/50"
                            : "text-slate-300 hover:text-white"
                        }`}
                        title={shuffleEnabled ? "Shuffle: On" : "Shuffle: Off"}
                      >
                        <Shuffle className="w-4 h-4" />
                      </motion.button>
                    )}
                  </div>

                  {renderSortDropdown()}
                </div>
              </div>
            </div>

            {/* Horizontal Genre Pill Filter Bar (derived from actual favourited tracks) */}
            {favouriteGenres.length > 0 && (
              <div className="flex items-center gap-2 overflow-x-auto pb-0.5">
                {favouriteGenres.map((genre) => {
                  const active = selectedGenre === genre;
                  return (
                    <motion.button
                      key={genre}
                      whileTap={{ scale: 0.96 }}
                      type="button"
                      onClick={() => setSelectedGenre(genre)}
                      className={`px-3.5 py-1.5 rounded-full text-xs font-medium whitespace-nowrap transition-colors cursor-pointer ${
                        active
                          ? "bg-white text-black font-semibold shadow-sm"
                          : "liquid-glass-pill text-slate-200 hover:text-white hover:bg-white/[0.12]"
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
        /* Standard Compact Sort Toolbar (All Songs / Playlist / Folder) */
        <div className="px-5 py-2.5 border-b border-white/10 flex flex-wrap items-center justify-between gap-2 shrink-0 select-none">
          <div className="text-[11px] text-slate-500">
            {canDragReorder ? "Drag any song to reorder" : `${displayedTracks.length} songs`}
          </div>
          {renderSortDropdown()}
        </div>
      )}

      {/* Column Header */}
      <div
        className={`grid ${gridColsClass} items-center gap-3 px-5 h-9 border-b border-white/10 text-[11px] font-semibold uppercase tracking-wider text-slate-500 shrink-0 select-none`}
      >
        {isFavouritesView && <div className="text-center">#</div>}
        <button
          type="button"
          onClick={() => onToggleSort("title")}
          className={`text-left hover:text-slate-200 transition-colors truncate cursor-pointer ${
            isFavouritesView ? "" : "pl-14"
          }`}
        >
          Title{renderSortIcon("title")}
        </button>
        <button
          type="button"
          onClick={() => onToggleSort("album")}
          className="text-left hover:text-slate-200 transition-colors truncate cursor-pointer"
        >
          Album{renderSortIcon("album")}
        </button>
        {isFavouritesView && (
          <button
            type="button"
            onClick={() => onToggleSort("recent")}
            className="text-left hover:text-slate-200 transition-colors truncate cursor-pointer"
          >
            Date added{renderSortIcon("recent")}
          </button>
        )}
        {isFavouritesView && <div />}
        <button
          type="button"
          onClick={() => onToggleSort("duration")}
          className="text-right hover:text-slate-200 transition-colors cursor-pointer"
        >
          Time{renderSortIcon("duration")}
        </button>
        {!isFavouritesView && <div className="text-right pr-1">Actions</div>}
      </div>

      {/* Virtualized Track Rows */}
      <div ref={scrollRef} className="flex-1 overflow-y-auto px-2.5 py-1.5">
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
                onPointerDown={
                  canDragReorder
                    ? (e) =>
                        startPointerReorder({
                          event: e,
                          group: "track-list",
                          fromIndex: virtualRow.index,
                          itemCount: displayedTracks.length,
                          label: track.title,
                          scrollContainer: scrollRef.current,
                          onUpdate: setDragState,
                          onCommit: onReorderTracks,
                        })
                    : undefined
                }
                onClick={(e) => {
                  const multi = e.ctrlKey || e.metaKey || e.shiftKey;
                  onSelectTrack(track.path, virtualRow.index, {
                    ctrl: e.ctrlKey || e.metaKey,
                    shift: e.shiftKey,
                  });
                  if (!multi) {
                    setExpandedTrack(track);
                  }
                }}
                onDoubleClick={() => {
                  setExpandedTrack(null);
                  onPlayTrack(track);
                }}
                onContextMenu={(e) => openMenuForTrack(e, track.path, true)}
                className={`group grid ${gridColsClass} items-center gap-3 px-3 rounded-xl transition-colors cursor-default ${
                  isDraggingThis
                    ? "opacity-40 bg-white/[0.08]"
                    : isCurrent
                    ? "bg-white/[0.09] shadow-[inset_0_1px_0_rgba(255,255,255,0.12)]"
                    : isSelected
                    ? "bg-[var(--app-accent-soft)] ring-1 ring-inset ring-[var(--app-accent)]/35"
                    : "hover:bg-white/[0.055]"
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

                {/* Pink Heart (Favourite view) */}
                {isFavouritesView && (
                  <div className="flex items-center justify-center">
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
                  </div>
                )}

                {/* Duration */}
                <div className="text-xs text-slate-500 text-right tabular-nums">
                  {formatDuration(track.durationMs)}
                </div>

                {/* Favourite & Add to Playlist (Standard views) */}
                {!isFavouritesView && (
                  <div className="flex items-center justify-end gap-1">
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
                      onClick={(e) => openMenuForTrack(e, track.path, false)}
                      className="p-1.5 rounded-full text-slate-500 opacity-60 group-hover:opacity-100 hover:text-slate-100 hover:bg-white/[0.08] transition-colors cursor-pointer"
                      title="Add to Playlist"
                    >
                      <ListPlus className="w-3.5 h-3.5" />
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

      {menuState && (
        <PlaylistMenu
          x={menuState.x}
          y={menuState.y}
          trackPaths={menuState.paths}
          playlists={playlists}
          activePlaylistId={activePlaylistId}
          showTrackActions={menuState.showTrackActions}
          onClose={() => setMenuState(null)}
          onPlayTrackPath={(path) => {
            const target = displayedTracks.find((t) => t.path === path);
            if (target) onPlayTrack(target);
          }}
          onEditTrackDetails={onEditTrackDetails}
          onOpenTrackLyrics={onOpenTrackLyrics}
          onAddToPlaylist={onAddToPlaylist}
          onRemoveFromPlaylist={onRemoveFromPlaylist}
          onCreateAndAdd={onCreatePlaylistAndAdd}
        />
      )}

      {/* Expandable Track Card Overlay */}
      {createPortal(
        <>
          <AnimatePresence>
            {expandedTrack && (
              <motion.div
                initial={{ opacity: 0 }}
                animate={{ opacity: 1 }}
                exit={{ opacity: 0 }}
                className="fixed inset-0 bg-black/55 h-full w-full z-[90]"
              />
            )}
          </AnimatePresence>
          <AnimatePresence>
            {expandedTrack ? (
              <div className="fixed inset-0 grid place-items-center z-[100] p-4 pointer-events-none">
                <motion.div
                  ref={expandedCardRef}
                  initial={{ opacity: 0, scale: 0.92, y: 16 }}
                  animate={{ opacity: 1, scale: 1, y: 0 }}
                  exit={{ opacity: 0, scale: 0.94, y: 10 }}
                  transition={{ type: "spring", stiffness: 380, damping: 30 }}
                  className="pointer-events-auto relative w-full max-w-[480px] max-h-[86vh] flex flex-col liquid-glass-popover overflow-hidden"
                >
                  <button
                    type="button"
                    onClick={() => setExpandedTrack(null)}
                    className="flex absolute top-3 right-3 z-10 items-center justify-center bg-white/90 hover:bg-white rounded-full h-7 w-7 shadow cursor-pointer"
                    title="Close"
                  >
                    <CloseIcon />
                  </button>

                  <div className="w-full h-72 bg-black/40 overflow-hidden shrink-0 flex items-center justify-center">
                    {getCoverUrl(expandedTrack.coverHash) ? (
                      <img
                        src={getCoverUrl(expandedTrack.coverHash)!}
                        alt={expandedTrack.title}
                        className="w-full h-full object-cover object-center"
                      />
                    ) : (
                      <Music2 className="w-16 h-16 text-slate-600" />
                    )}
                  </div>

                  <div className="flex flex-col min-h-0 flex-1">
                    <div className="flex justify-between items-start gap-3 p-4 pb-2">
                      <div className="min-w-0 flex-1">
                        <h3 className="font-bold text-base text-slate-100 truncate">
                          {expandedTrack.title}
                        </h3>
                        <p className="text-sm text-slate-400 truncate">
                          {expandedTrack.artist}
                        </p>
                        <p className="text-[11px] text-slate-500 mt-0.5 truncate tabular-nums">
                          {[
                            expandedTrack.album &&
                            expandedTrack.album !== "Unknown Album"
                              ? expandedTrack.album
                              : null,
                            expandedTrack.genre?.trim() || null,
                            formatDuration(expandedTrack.durationMs),
                          ]
                            .filter(Boolean)
                            .join(" · ")}
                        </p>
                      </div>

                      <div className="flex items-center gap-2 shrink-0">
                        <motion.button
                          whileTap={{ scale: 0.92 }}
                          type="button"
                          onClick={() => {
                            const target = expandedTrack;
                            setExpandedTrack(null);
                            onEditTrackDetails([target.path]);
                          }}
                          className="p-2.5 rounded-full liquid-glass-pill text-slate-200 hover:text-white transition-colors cursor-pointer"
                          title="Edit Music Details"
                        >
                          <Pencil className="w-4 h-4" />
                        </motion.button>
                        <motion.button
                          whileHover={{ scale: 1.04 }}
                          whileTap={{ scale: 0.96 }}
                          type="button"
                          onClick={() => {
                            const target = expandedTrack;
                            setExpandedTrack(null);
                            onPlayTrack(target);
                          }}
                          className="inline-flex items-center gap-1.5 px-5 py-2.5 text-sm rounded-full font-bold bg-[var(--app-accent)] text-[var(--app-accent-fg)] cursor-pointer"
                        >
                          <Play className="w-4 h-4 fill-current" />
                          <span>Play</span>
                        </motion.button>
                      </div>
                    </div>

                    <div className="pt-2 relative px-4 flex-1 min-h-0 overflow-hidden">
                      <div className="text-slate-300 text-xs md:text-sm max-h-44 pb-10 flex flex-col items-start gap-2 overflow-auto [mask:linear-gradient(to_bottom,white,white,transparent)] [scrollbar-width:none] [-ms-overflow-style:none]">
                        {expandedTrack.lyricEntries.length > 0 &&
                        expandedTrack.lyricEntries[0].content.trim().length > 0 ? (
                          <p className="whitespace-pre-wrap leading-relaxed">
                            {expandedTrack.lyricEntries[0].content
                              .replace(/\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?\]\s*/g, "")
                              .trim()}
                          </p>
                        ) : (
                          <p className="text-slate-400">
                            No lyrics saved for this track yet. Click Edit to add or
                            search lyrics online.
                          </p>
                        )}
                      </div>
                    </div>
                  </div>
                </motion.div>
              </div>
            ) : null}
          </AnimatePresence>
        </>,
        document.body
      )}
    </div>
  );
};
