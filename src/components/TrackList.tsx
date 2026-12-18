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

const ROW_HEIGHT = 52;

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
      <ArrowUp className="w-3 h-3 text-teal-400 inline ml-1" />
    ) : (
      <ArrowDown className="w-3 h-3 text-teal-400 inline ml-1" />
    );
  };

  if (!hasFolders) {
    return (
      <div className="flex-1 flex flex-col items-center justify-center p-8 text-center">
        <div className="w-14 h-14 rounded-xl bg-slate-900 border border-slate-800 flex items-center justify-center mb-4">
          <Music2 className="w-7 h-7 text-teal-400" />
        </div>
        <h3 className="text-base font-semibold text-slate-100 mb-1.5">
          Your music library is empty
        </h3>
        <p className="text-xs text-slate-400 max-w-sm mb-5 leading-relaxed">
          Add a Windows folder containing MP3, FLAC, WAV, OGG, or M4A audio files to start
          listening and managing embedded tags & lyrics.
        </p>
        <button
          type="button"
          onClick={onAddMusicFolder}
          className="inline-flex items-center gap-2 px-4 py-2 rounded-md text-xs font-medium bg-teal-500 hover:bg-teal-400 text-slate-950 transition-colors cursor-pointer"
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
          {trimmedQuery ? "No tracks match your filter" : "No tracks in this view"}
        </p>
        <p className="text-xs text-slate-400 mt-1 max-w-sm">
          {trimmedQuery
            ? `"${trimmedQuery}" wasn't found in your library. Want to download it with Song Downloader?`
            : "Add tracks to this view or select another folder from the sidebar."}
        </p>
        {trimmedQuery && onSearchInDownloader && (
          <button
            type="button"
            onClick={() => onSearchInDownloader(trimmedQuery)}
            className="mt-4 inline-flex items-center gap-2 px-4 py-2 rounded-lg text-xs font-semibold bg-teal-500 hover:bg-teal-400 text-slate-950 no-text-shadow transition-colors cursor-pointer shadow-md shadow-black/40"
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
    <div className="flex-1 flex flex-col min-h-0 bg-slate-950">
      {/* Sort Controls Bar (Name, Recently Added, Custom Order) */}
      <div className="px-5 py-2 border-b border-slate-800/70 bg-slate-950/80 flex flex-wrap items-center justify-between gap-2 shrink-0 select-none">
        <div className="flex items-center gap-1.5 text-[11px]">
          <span className="text-slate-500 font-medium mr-1">Sort by:</span>

          <button
            type="button"
            onClick={() => onToggleSort("title")}
            className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-md border transition-colors cursor-pointer ${
              sortField === "title"
                ? "bg-teal-500/15 border-teal-500/40 text-teal-300 font-medium"
                : "bg-slate-900 border-slate-800 text-slate-400 hover:text-slate-200 hover:border-slate-700"
            }`}
          >
            <ArrowUpDown className="w-3 h-3" />
            <span>Name</span>
            {sortField === "title" &&
              (sortDirection === "asc" ? (
                <ArrowUp className="w-3 h-3 text-teal-400" />
              ) : (
                <ArrowDown className="w-3 h-3 text-teal-400" />
              ))}
          </button>

          <button
            type="button"
            onClick={() => onToggleSort("recent")}
            className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-md border transition-colors cursor-pointer ${
              sortField === "recent"
                ? "bg-teal-500/15 border-teal-500/40 text-teal-300 font-medium"
                : "bg-slate-900 border-slate-800 text-slate-400 hover:text-slate-200 hover:border-slate-700"
            }`}
          >
            <Clock className="w-3 h-3" />
            <span>Recently Added</span>
            {sortField === "recent" &&
              (sortDirection === "desc" ? (
                <ArrowDown className="w-3 h-3 text-teal-400" />
              ) : (
                <ArrowUp className="w-3 h-3 text-teal-400" />
              ))}
          </button>

          <button
            type="button"
            onClick={() => onToggleSort("listens")}
            className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-md border transition-colors cursor-pointer ${
              sortField === "listens"
                ? "bg-teal-500/15 border-teal-500/40 text-teal-300 font-semibold"
                : "bg-slate-900 border-slate-800 text-slate-400 hover:text-slate-200 hover:border-slate-700"
            }`}
          >
            <Flame className="w-3 h-3" />
            <span>Listen Count</span>
            {sortField === "listens" &&
              (sortDirection === "desc" ? (
                <ArrowDown className="w-3 h-3 text-teal-400" />
              ) : (
                <ArrowUp className="w-3 h-3 text-teal-400" />
              ))}
          </button>

          <button
            type="button"
            onClick={() => onToggleSort("custom")}
            className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-md border transition-colors cursor-pointer ${
              sortField === "custom"
                ? "bg-teal-500/15 border-teal-500/40 text-teal-300 font-medium"
                : "bg-slate-900 border-slate-800 text-slate-400 hover:text-slate-200 hover:border-slate-700"
            }`}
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
      <div className="grid grid-cols-[minmax(0,2.2fr)_minmax(0,1.3fr)_minmax(0,1.3fr)_64px_72px] items-center gap-3 px-5 h-9 border-b border-slate-800/80 text-[11px] font-semibold uppercase tracking-wider text-slate-500 shrink-0 select-none">
        <button
          type="button"
          onClick={() => onToggleSort("title")}
          className="text-left hover:text-slate-200 transition-colors truncate pl-14 cursor-pointer"
        >
          Title{renderSortIcon("title")}
        </button>
        <button
          type="button"
          onClick={() => onToggleSort("artist")}
          className="text-left hover:text-slate-200 transition-colors truncate cursor-pointer"
        >
          Artist{renderSortIcon("artist")}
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
      <div ref={scrollRef} className="flex-1 overflow-y-auto px-2 py-1">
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
                className={`group grid grid-cols-[minmax(0,2.2fr)_minmax(0,1.3fr)_minmax(0,1.3fr)_64px_72px] items-center gap-3 px-3 rounded-md transition-colors cursor-default ${
                  isDraggingThis
                    ? "opacity-40 bg-slate-800/70"
                    : isCurrent
                    ? "bg-slate-900/90 comic-track-current"
                    : isSelected
                    ? "bg-teal-500/15 ring-1 ring-inset ring-teal-500/30"
                    : "hover:bg-slate-900/60"
                }`}
              >
                {showLineBefore && (
                  <div className="absolute top-0 left-3 right-3 h-0.5 rounded-full bg-teal-400 pointer-events-none z-10" />
                )}
                {showLineAfter && (
                  <div className="absolute bottom-0 left-3 right-3 h-0.5 rounded-full bg-teal-400 pointer-events-none z-10" />
                )}

                {/* Grip + Thumbnail + Title */}
                <div className="flex items-center gap-2.5 min-w-0">
                  <GripVertical
                    className={`w-3.5 h-3.5 shrink-0 transition-opacity ${
                      canDragReorder
                        ? "text-slate-600 opacity-0 group-hover:opacity-100 cursor-grab"
                        : "opacity-0 pointer-events-none"
                    }`}
                  />
                  <div className="relative w-9 h-9 rounded bg-slate-800/90 border border-slate-700/50 overflow-hidden shrink-0 flex items-center justify-center">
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
                        title="Play track"
                      >
                        <Play className="w-3.5 h-3.5 text-teal-400 fill-teal-400 ml-0.5" />
                      </button>
                    )}
                  </div>

                  <div className="min-w-0">
                    <div
                      className={`text-[13px] truncate ${
                        isCurrent
                          ? "text-teal-400 font-medium"
                          : "text-slate-100 font-normal"
                      }`}
                      title={track.title}
                    >
                      {track.title}
                    </div>
                    {sortField === "listens" && (() => {
                      const listens = listenCountByPath.get(track.path) ?? 0;
                      return (
                        <div className="text-[11px] font-bold text-teal-300 tabular-nums leading-tight">
                          {listens === 1 ? "1 listen" : `${listens} listens`}
                        </div>
                      );
                    })()}
                  </div>
                </div>

                {/* Artist */}
                <div
                  className="text-xs text-slate-400 truncate"
                  title={track.artist}
                >
                  {track.artist}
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
                    className={`p-1.5 rounded-md transition-colors cursor-pointer ${
                      track.isFavourite
                        ? "text-teal-400 hover:bg-teal-500/15"
                        : "text-slate-500 opacity-50 group-hover:opacity-100 hover:text-slate-200 hover:bg-slate-800"
                    }`}
                    title={track.isFavourite ? "Remove from Favourites" : "Add to Favourites"}
                  >
                    <Heart
                      className={`w-3.5 h-3.5 ${
                        track.isFavourite ? "fill-teal-400" : ""
                      }`}
                    />
                  </button>

                  <button
                    type="button"
                    onClick={(e) => openMenuForTrack(e, track.path, false)}
                    className="p-1.5 rounded-md text-slate-500 opacity-60 group-hover:opacity-100 hover:text-slate-100 hover:bg-slate-800 transition-colors cursor-pointer"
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
          className="fixed z-50 pointer-events-none px-2.5 py-1 rounded-md bg-slate-900/95 border border-teal-500/50 text-xs font-medium text-teal-300 shadow-xl shadow-black/60 max-w-[240px] truncate"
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

      {/* Expandable Track Card Overlay (Aceternity-style Motion Card for All Tracks) */}
      {createPortal(
        <>
          <AnimatePresence>
            {expandedTrack && (
              <motion.div
                initial={{ opacity: 0 }}
                animate={{ opacity: 1 }}
                exit={{ opacity: 0 }}
                className="fixed inset-0 bg-black/45 h-full w-full z-[90]"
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
                  exit={{ opacity: 0, scale: 0.94, y: 12 }}
                  transition={{ type: "spring", stiffness: 360, damping: 30 }}
                  className="pointer-events-auto relative w-full max-w-[480px] max-h-[86vh] flex flex-col bg-slate-900 border border-slate-700/80 rounded-3xl overflow-hidden shadow-2xl shadow-black/70 comic-card glacial-card"
                >
                  <button
                    type="button"
                    onClick={() => setExpandedTrack(null)}
                    className="flex absolute top-3 right-3 z-10 items-center justify-center bg-white/90 hover:bg-white rounded-full h-7 w-7 shadow cursor-pointer"
                    title="Close"
                  >
                    <CloseIcon />
                  </button>

                  <div className="w-full h-72 bg-slate-950 overflow-hidden shrink-0 flex items-center justify-center">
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
                            expandedTrack.album && expandedTrack.album !== "Unknown Album"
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
                          className="p-2.5 rounded-full bg-slate-800 hover:bg-slate-700 text-slate-200 transition-colors cursor-pointer"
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
                          className="inline-flex items-center gap-1.5 px-5 py-2.5 text-sm rounded-full font-bold bg-teal-500 hover:bg-teal-400 text-slate-950 transition-colors cursor-pointer"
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
                            No lyrics saved for this track yet. Click Edit to add or search lyrics online.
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
