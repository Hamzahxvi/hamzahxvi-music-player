import React, { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { AnimatePresence, motion } from "motion/react";
import { useVirtualizer } from "@tanstack/react-virtual";
import {
  ArrowDown,
  ArrowUp,
  ArrowUpDown,
  Clock,
  Download,
  Flame,
  FolderPlus,
  GripVertical,
  Heart,
  ListOrdered,
  ListPlus,
  Music2,
  Pencil,
  Play,
} from "lucide-react";

import type {
  Playlist,
  SortDirection,
  SortField,
  Track,
} from "../types/music";
import { getCoverUrl } from "../lib/api";
import { formatDuration } from "../lib/format";
import { startPointerReorder, type DragIndicatorState } from "../lib/reorder";
import { useOutsideClick } from "../hooks/use-outside-click";
import { CloseIcon } from "./expandable-card-demo-standard";
import { PlaylistMenu } from "./PlaylistMenu";

interface TrackListProps {
  tracks: Track[];
  hasFolders: boolean;
  currentPlayingPath: string | null;
  isPlaying: boolean;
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
  onReorderTracks: (fromIndex: number, insertIndex: number) => void;
  searchQuery: string;
  listenCountByPath: Map<string, number>;
  onSearchInDownloader?: (query: string) => void;
}

const ROW_HEIGHT = 54;

export const TrackList: React.FC<TrackListProps> = ({
  tracks,
  hasFolders,
  currentPlayingPath,
  isPlaying,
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
  onReorderTracks,
  searchQuery,
  listenCountByPath,
  onSearchInDownloader,
}) => {
  const scrollRef = useRef<HTMLDivElement>(null);
  const [dragState, setDragState] = useState<DragIndicatorState | null>(null);
  const [menuState, setMenuState] = useState<{
    x: number;
    y: number;
    paths: string[];
    showTrackActions: boolean;
  } | null>(null);
  const [expandedTrack, setExpandedTrack] = useState<Track | null>(null);
  const expandedCardRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!expandedTrack) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") setExpandedTrack(null);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [expandedTrack]);

  useOutsideClick(expandedCardRef, () => setExpandedTrack(null));

  const canDragReorder = searchQuery.trim().length === 0 && tracks.length > 1;

  const virtualizer = useVirtualizer({
    count: tracks.length,
    getScrollElement: () => scrollRef.current,
    estimateSize: () => ROW_HEIGHT,
    overscan: 12,
  });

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

  const sortPillClass = (active: boolean) =>
    `inline-flex items-center gap-1 px-2.5 py-1 rounded-full border transition-colors cursor-pointer ${
      active
        ? "bg-[var(--app-accent-soft)] border-[var(--app-accent)]/40 text-[var(--app-accent)] font-semibold"
        : "bg-white/[0.03] border-white/10 text-slate-400 hover:text-slate-100 hover:bg-white/[0.07]"
    }`;

  if (!hasFolders) {
    return (
      <div className="flex-1 flex flex-col items-center justify-center p-8 text-center">
        <div className="w-14 h-14 rounded-2xl bg-white/[0.04] border border-white/10 flex items-center justify-center mb-4">
          <Music2 className="w-7 h-7 text-[var(--app-accent)]" />
        </div>
        <h3 className="text-base font-semibold text-slate-100 mb-1.5">
          Your music library is empty
        </h3>
        <p className="text-xs text-slate-400 max-w-sm mb-5 leading-relaxed">
          Add a Windows folder containing MP3, FLAC, WAV, OGG, or M4A audio files to
          start listening and managing embedded tags &amp; lyrics.
        </p>
        <button
          type="button"
          onClick={onAddMusicFolder}
          className="inline-flex items-center gap-2 px-4 py-2 rounded-full text-xs font-semibold bg-[var(--app-accent)] text-[var(--app-accent-fg)] hover:opacity-90 transition-opacity cursor-pointer"
        >
          <FolderPlus className="w-4 h-4" />
          <span>Add Music Folder</span>
        </button>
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
            : "Add songs to this view or select another folder."}
        </p>
        {trimmedQuery && onSearchInDownloader && (
          <button
            type="button"
            onClick={() => onSearchInDownloader(trimmedQuery)}
            className="mt-4 inline-flex items-center gap-2 px-4 py-2 rounded-full text-xs font-semibold bg-[var(--app-accent)] text-[var(--app-accent-fg)] hover:opacity-90 transition-opacity cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" />
            <span>Search &ldquo;{trimmedQuery}&rdquo; in Song Downloader</span>
          </button>
        )}
      </div>
    );
  }

  const virtualItems = virtualizer.getVirtualItems();

  return (
    <div className="flex-1 flex flex-col min-h-0 bg-transparent">
      {/* Sort Controls Bar */}
      <div className="px-5 py-2.5 border-b border-white/10 flex flex-wrap items-center justify-between gap-2 shrink-0 select-none">
        <div className="flex items-center gap-1.5 text-[11px]">
          <span className="text-slate-500 font-medium mr-1">Sort by:</span>

          <button
            type="button"
            onClick={() => onToggleSort("title")}
            className={sortPillClass(sortField === "title")}
          >
            <ArrowUpDown className="w-3 h-3" />
            <span>Name</span>
            {sortField === "title" &&
              (sortDirection === "asc" ? (
                <ArrowUp className="w-3 h-3" />
              ) : (
                <ArrowDown className="w-3 h-3" />
              ))}
          </button>

          <button
            type="button"
            onClick={() => onToggleSort("recent")}
            className={sortPillClass(sortField === "recent")}
          >
            <Clock className="w-3 h-3" />
            <span>Recently Added</span>
            {sortField === "recent" &&
              (sortDirection === "desc" ? (
                <ArrowDown className="w-3 h-3" />
              ) : (
                <ArrowUp className="w-3 h-3" />
              ))}
          </button>

          <button
            type="button"
            onClick={() => onToggleSort("listens")}
            className={sortPillClass(sortField === "listens")}
          >
            <Flame className="w-3 h-3" />
            <span>Listen Count</span>
            {sortField === "listens" &&
              (sortDirection === "desc" ? (
                <ArrowDown className="w-3 h-3" />
              ) : (
                <ArrowUp className="w-3 h-3" />
              ))}
          </button>

          <button
            type="button"
            onClick={() => onToggleSort("custom")}
            className={sortPillClass(sortField === "custom")}
          >
            <ListOrdered className="w-3 h-3" />
            <span>Custom Order</span>
          </button>
        </div>

        {canDragReorder && (
          <span className="text-[11px] text-slate-500 hidden sm:inline">
            Drag any song to reorder
          </span>
        )}
      </div>

      {/* Column Header */}
      <div className="grid grid-cols-[minmax(0,2.4fr)_minmax(0,1.4fr)_64px_72px] items-center gap-3 px-5 h-9 border-b border-white/10 text-[11px] font-semibold uppercase tracking-wider text-slate-500 shrink-0 select-none">
        <button
          type="button"
          onClick={() => onToggleSort("title")}
          className="text-left hover:text-slate-200 transition-colors truncate pl-14 cursor-pointer"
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
        <button
          type="button"
          onClick={() => onToggleSort("duration")}
          className="text-right hover:text-slate-200 transition-colors cursor-pointer"
        >
          Time{renderSortIcon("duration")}
        </button>
        <div className="text-right pr-1">Actions</div>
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
            const track = tracks[virtualRow.index];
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
              virtualRow.index === tracks.length - 1 &&
              dragState?.group === "track-list" &&
              dragState.insertIndex === tracks.length &&
              dragState.fromIndex !== tracks.length - 1;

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
                          itemCount: tracks.length,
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
                className={`group grid grid-cols-[minmax(0,2.4fr)_minmax(0,1.4fr)_64px_72px] items-center gap-3 px-3 rounded-lg transition-colors cursor-default ${
                  isDraggingThis
                    ? "opacity-40 bg-white/[0.08]"
                    : isCurrent
                    ? "bg-white/[0.08]"
                    : isSelected
                    ? "bg-[var(--app-accent-soft)] ring-1 ring-inset ring-[var(--app-accent)]/35"
                    : "hover:bg-white/[0.05]"
                }`}
              >
                {showLineBefore && (
                  <div className="absolute top-0 left-3 right-3 h-0.5 rounded-full bg-[var(--app-accent)] pointer-events-none z-10" />
                )}
                {showLineAfter && (
                  <div className="absolute bottom-0 left-3 right-3 h-0.5 rounded-full bg-[var(--app-accent)] pointer-events-none z-10" />
                )}

                {/* Grip + Artwork + Title & Artist (+ Bold Listen Count only when sorted by Listen Count) */}
                <div className="flex items-center gap-2.5 min-w-0">
                  <GripVertical
                    className={`w-3.5 h-3.5 shrink-0 transition-opacity ${
                      canDragReorder
                        ? "text-slate-600 opacity-0 group-hover:opacity-100 cursor-grab"
                        : "opacity-0 pointer-events-none"
                    }`}
                  />
                  <div className="relative w-10 h-10 rounded-md bg-white/[0.05] border border-white/10 overflow-hidden shrink-0 flex items-center justify-center">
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

                    {/* Playing equalizer or hover play overlay */}
                    {isCurrent && isPlaying ? (
                      <div className="absolute inset-0 bg-black/65 flex items-end justify-center gap-0.5 pb-2">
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
                        title="Play track"
                      >
                        <Play className="w-3.5 h-3.5 text-[var(--app-accent)] fill-current ml-0.5" />
                      </button>
                    )}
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
                      {sortField === "listens" && (() => {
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

                {/* Duration */}
                <div className="text-xs text-slate-500 text-right tabular-nums">
                  {formatDuration(track.durationMs)}
                </div>

                {/* Favourite & Add to Playlist */}
                <div className="flex items-center justify-end gap-1">
                  <button
                    type="button"
                    onClick={(e) => {
                      e.stopPropagation();
                      onToggleFavourite(track.path);
                    }}
                    className={`p-1.5 rounded-full transition-colors cursor-pointer ${
                      track.isFavourite
                        ? "text-[var(--app-accent)] hover:bg-[var(--app-accent-soft)]"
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
                        track.isFavourite ? "fill-current" : ""
                      }`}
                    />
                  </button>

                  <button
                    type="button"
                    onClick={(e) => openMenuForTrack(e, track.path, false)}
                    className="p-1.5 rounded-full text-slate-500 opacity-60 group-hover:opacity-100 hover:text-slate-100 hover:bg-white/[0.08] transition-colors cursor-pointer"
                    title="Add to Playlist"
                  >
                    <ListPlus className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      </div>

      {dragState && (
        <div
          style={{ left: dragState.x + 14, top: dragState.y + 10 }}
          className="fixed z-50 pointer-events-none px-2.5 py-1 rounded-lg bg-[var(--app-card-solid)] border border-[var(--app-accent)]/50 text-xs font-medium text-[var(--app-accent)] shadow-xl shadow-black/60 max-w-[240px] truncate"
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
            const target = tracks.find((t) => t.path === path);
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
                  initial={{ opacity: 0, scale: 0.94, y: 14 }}
                  animate={{ opacity: 1, scale: 1, y: 0 }}
                  exit={{ opacity: 0, scale: 0.95, y: 10 }}
                  transition={{ type: "spring", stiffness: 360, damping: 30 }}
                  className="pointer-events-auto relative w-full max-w-[480px] max-h-[86vh] flex flex-col bg-[var(--app-panel)] border border-white/10 rounded-2xl overflow-hidden shadow-2xl shadow-black/80"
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
                        <button
                          type="button"
                          onClick={() => {
                            const target = expandedTrack;
                            setExpandedTrack(null);
                            onEditTrackDetails([target.path]);
                          }}
                          className="p-2.5 rounded-full bg-white/[0.07] hover:bg-white/[0.12] border border-white/10 text-slate-200 transition-colors cursor-pointer"
                          title="Edit Music Details"
                        >
                          <Pencil className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            const target = expandedTrack;
                            setExpandedTrack(null);
                            onPlayTrack(target);
                          }}
                          className="inline-flex items-center gap-1.5 px-5 py-2.5 text-sm rounded-full font-bold bg-[var(--app-accent)] text-[var(--app-accent-fg)] hover:opacity-90 transition-opacity cursor-pointer"
                        >
                          <Play className="w-4 h-4 fill-current" />
                          <span>Play</span>
                        </button>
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
