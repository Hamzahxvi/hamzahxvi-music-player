import React, { useEffect, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { AnimatePresence, motion } from "motion/react";
import {
  ArrowDown,
  ArrowDownToLine,
  Check,
  ChevronRight,
  Heart,
  Languages,
  ListEnd,
  ListMusic,
  ListPlus,
  ListStart,
  Pencil,
  Play,
  Plus,
  Search,
  Trash2,
} from "lucide-react";

import type { Playlist } from "../types/music";
import { MOTION_BOUNCY, MOTION_LEAVE } from "../lib/motion";

export interface PlaylistMenuProps {
  x: number;
  y: number;
  trackPaths: string[];
  isFavourite?: boolean;
  playlists: Playlist[];
  activePlaylistId: number | null;
  canMoveDownInPlaylist?: boolean;
  showTrackActions?: boolean;
  initialSubmenuOpen?: boolean;
  onClose: () => void;
  onPlayTrackPath?: (path: string) => void;
  onPlayNext?: (path: string) => void;
  onAddToQueue?: (path: string) => void;
  onToggleFavourite?: (path: string) => void;
  onEditTrackDetails?: (paths: string[]) => void;
  onOpenTrackLyrics?: (path: string) => void;
  onMoveDownInPlaylist?: (path: string) => void;
  onMoveToBottomInPlaylist?: (path: string) => void;
  onDeleteTrack?: (path: string) => void;
  onAddToPlaylist: (playlistId: number, paths: string[]) => Promise<void>;
  onRemoveFromPlaylist: (playlistId: number, path: string) => Promise<void>;
  onCreateAndAdd: (name: string, paths: string[]) => Promise<void>;
}

const MENU_WIDTH = 236;
const SUBMENU_WIDTH = 236;

export const PlaylistMenu: React.FC<PlaylistMenuProps> = ({
  x,
  y,
  trackPaths,
  isFavourite = false,
  playlists,
  activePlaylistId,
  canMoveDownInPlaylist = false,
  showTrackActions = true,
  initialSubmenuOpen = false,
  onClose,
  onPlayTrackPath,
  onPlayNext,
  onAddToQueue,
  onToggleFavourite,
  onEditTrackDetails,
  onOpenTrackLyrics,
  onMoveDownInPlaylist,
  onMoveToBottomInPlaylist,
  onDeleteTrack,
  onAddToPlaylist,
  onRemoveFromPlaylist,
  onCreateAndAdd,
}) => {
  const containerRef = useRef<HTMLDivElement>(null);
  const closeSubTimerRef = useRef<number | null>(null);
  const [submenuOpen, setSubmenuOpen] = useState(initialSubmenuOpen);
  const [playlistQuery, setPlaylistQuery] = useState("");
  const [creating, setCreating] = useState(false);
  const [newName, setNewName] = useState("");

  useEffect(() => {
    const onPointerDown = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        onClose();
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("mousedown", onPointerDown);
    window.addEventListener("keydown", onKeyDown);
    return () => {
      window.removeEventListener("mousedown", onPointerDown);
      window.removeEventListener("keydown", onKeyDown);
      if (closeSubTimerRef.current !== null) {
        window.clearTimeout(closeSubTimerRef.current);
      }
    };
  }, [onClose]);

  const singlePath = trackPaths.length === 1 ? trackPaths[0] : null;

  const filteredPlaylists = useMemo(() => {
    const q = playlistQuery.trim().toLowerCase();
    if (!q) return playlists;
    return playlists.filter((pl) => pl.name.toLowerCase().includes(q));
  }, [playlists, playlistQuery]);

  // Estimate height for viewport-aware clamping
  const approxHeight = showTrackActions
    ? activePlaylistId !== null
      ? 392
      : 332
    : 260;

  const left = Math.max(10, Math.min(x, window.innerWidth - MENU_WIDTH - 12));
  const top = Math.max(10, Math.min(y + 4, window.innerHeight - approxHeight - 16));

  // Auto-flip cascading submenu to the left when near the right viewport edge
  const flipSubmenuLeft = left + MENU_WIDTH + SUBMENU_WIDTH + 18 > window.innerWidth;

  const openSubmenuNow = () => {
    if (closeSubTimerRef.current !== null) {
      window.clearTimeout(closeSubTimerRef.current);
      closeSubTimerRef.current = null;
    }
    setSubmenuOpen(true);
  };

  const scheduleCloseSubmenu = () => {
    if (creating) return;
    if (closeSubTimerRef.current !== null) {
      window.clearTimeout(closeSubTimerRef.current);
    }
    closeSubTimerRef.current = window.setTimeout(() => {
      setSubmenuOpen(false);
    }, 140);
  };

  const rowBtnClass =
    "w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-left text-[12.5px] font-medium text-slate-200 hover:bg-white/[0.1] hover:text-white transition-colors cursor-pointer";

  const renderPlaylistSubmenuContent = () => (
    <div className="p-2 space-y-1.5">
      {/* 1. Frosted pill search input */}
      <div className="relative">
        <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
        <input
          type="text"
          value={playlistQuery}
          onChange={(e) => setPlaylistQuery(e.target.value)}
          placeholder="Search playlists"
          className="w-full pl-8 pr-3 py-1.5 text-xs rounded-full bg-white/[0.07] border border-white/15 text-white placeholder-slate-400 focus:outline-none focus:border-white/30 transition-colors"
        />
      </div>

      {/* 2. + Create playlist */}
      {creating ? (
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            const trimmed = newName.trim();
            if (!trimmed) return;
            await onCreateAndAdd(trimmed, trackPaths);
            onClose();
          }}
          className="flex items-center gap-1.5 px-1 py-0.5"
        >
          <input
            type="text"
            autoFocus
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Escape") {
                e.stopPropagation();
                setCreating(false);
                setNewName("");
              }
            }}
            placeholder="Playlist name..."
            className="flex-1 min-w-0 px-2.5 py-1.5 rounded-full bg-white/[0.08] border border-white/25 text-xs text-white placeholder-slate-400 focus:outline-none"
          />
          <button
            type="submit"
            className="px-2.5 py-1.5 rounded-full bg-white text-black text-[11px] font-semibold hover:bg-white/90 transition-colors cursor-pointer shrink-0"
          >
            Add
          </button>
        </form>
      ) : (
        <button
          type="button"
          onClick={() => setCreating(true)}
          className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-left text-[12.5px] font-semibold text-white hover:bg-white/[0.1] transition-colors cursor-pointer"
        >
          <Plus className="w-3.5 h-3.5 text-white shrink-0" />
          <span>Create playlist</span>
        </button>
      )}

      {/* 3. Subtle hairline divider */}
      <div className="border-t border-white/[0.08]" />

      {/* 4. Scrollable list of existing playlists */}
      <div className="max-h-48 overflow-y-auto space-y-0.5 pr-0.5">
        {filteredPlaylists.length === 0 ? (
          <div className="px-2.5 py-2 text-[11px] text-slate-400">
            {playlists.length === 0 ? "No playlists yet" : "No matching playlists"}
          </div>
        ) : (
          filteredPlaylists.map((pl) => {
            const alreadyIn =
              singlePath !== null && pl.trackPaths.includes(singlePath);
            return (
              <button
                key={pl.id}
                type="button"
                onClick={async () => {
                  if (alreadyIn && singlePath) {
                    await onRemoveFromPlaylist(pl.id, singlePath);
                  } else {
                    await onAddToPlaylist(pl.id, trackPaths);
                  }
                  onClose();
                }}
                className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-left text-[12.5px] text-slate-200 hover:bg-white/[0.1] hover:text-white transition-colors cursor-pointer"
              >
                <ListMusic className="w-3.5 h-3.5 text-slate-400 shrink-0" />
                <span className="truncate flex-1">{pl.name}</span>
                {alreadyIn && (
                  <Check className="w-3.5 h-3.5 text-white shrink-0" />
                )}
              </button>
            );
          })
        )}
      </div>
    </div>
  );

  return createPortal(
    <div
      ref={containerRef}
      style={{ left, top }}
      className="fixed z-[110] select-none"
      onClick={(e) => e.stopPropagation()}
      onContextMenu={(e) => e.preventDefault()}
    >
      <motion.div
        initial={{ opacity: 0, scale: 0.96, y: -4 }}
        animate={{ opacity: 1, scale: 1, y: 0 }}
        exit={{ opacity: 0, scale: 0.96, y: -4 }}
        transition={MOTION_BOUNCY}
        style={{ width: MENU_WIDTH }}
        className="relative liquid-glass-popover rounded-2xl p-1.5 text-slate-100"
      >
        {showTrackActions ? (
          <>
            {/* Group 1: Play, Play next */}
            <div className="space-y-0.5" onMouseEnter={scheduleCloseSubmenu}>
              {singlePath && onPlayTrackPath && (
                <button
                  type="button"
                  onClick={() => {
                    onPlayTrackPath(singlePath);
                    onClose();
                  }}
                  className={rowBtnClass}
                >
                  <Play className="w-3.5 h-3.5 text-white fill-white shrink-0" />
                  <span>Play</span>
                </button>
              )}

              {singlePath && onPlayNext && (
                <button
                  type="button"
                  onClick={() => {
                    onPlayNext(singlePath);
                    onClose();
                  }}
                  className={rowBtnClass}
                >
                  <ListStart className="w-3.5 h-3.5 text-slate-300 shrink-0" />
                  <span>Play next</span>
                </button>
              )}
            </div>

            <div className="my-1.5 border-t border-white/[0.08]" />

            {/* Group 2: Add to playlist >, Favourite, Add to queue */}
            <div className="space-y-0.5">
              <div
                className="relative"
                onMouseEnter={openSubmenuNow}
                onMouseLeave={scheduleCloseSubmenu}
              >
                <button
                  type="button"
                  onClick={() => setSubmenuOpen((v) => !v)}
                  className={`w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-left text-[12.5px] font-medium transition-colors cursor-pointer ${
                    submenuOpen
                      ? "bg-white/[0.12] text-white"
                      : "text-slate-200 hover:bg-white/[0.1] hover:text-white"
                  }`}
                >
                  <ListPlus className="w-3.5 h-3.5 text-slate-300 shrink-0" />
                  <span className="flex-1 truncate">Add to playlist</span>
                  <ChevronRight className="w-3.5 h-3.5 text-slate-400 shrink-0" />
                </button>

                {/* Cascading Add to playlist Submenu */}
                <AnimatePresence>
                  {submenuOpen && (
                    <motion.div
                      initial={{
                        opacity: 0,
                        scale: 0.96,
                        x: flipSubmenuLeft ? 6 : -6,
                      }}
                      animate={{ opacity: 1, scale: 1, x: 0 }}
                      exit={{
                        opacity: 0,
                        scale: 0.96,
                        transition: MOTION_LEAVE,
                      }}
                      transition={MOTION_BOUNCY}
                      onMouseEnter={openSubmenuNow}
                      onMouseLeave={scheduleCloseSubmenu}
                      style={{
                        width: SUBMENU_WIDTH,
                        top: -8,
                        ...(flipSubmenuLeft
                          ? { right: MENU_WIDTH + 4 }
                          : { left: MENU_WIDTH + 4 }),
                      }}
                      className="absolute z-[120] liquid-glass-popover rounded-2xl text-slate-100"
                    >
                      {renderPlaylistSubmenuContent()}
                    </motion.div>
                  )}
                </AnimatePresence>
              </div>

              {singlePath && onToggleFavourite && (
                <button
                  type="button"
                  onMouseEnter={scheduleCloseSubmenu}
                  onClick={() => {
                    onToggleFavourite(singlePath);
                    onClose();
                  }}
                  className={rowBtnClass}
                >
                  <Heart
                    className={`w-3.5 h-3.5 shrink-0 ${
                      isFavourite
                        ? "text-[#FF83AC] fill-[#FF83AC]"
                        : "text-slate-300"
                    }`}
                  />
                  <span>
                    {isFavourite ? "Remove from Favourite" : "Add to Favourite"}
                  </span>
                </button>
              )}

              {singlePath && onAddToQueue && (
                <button
                  type="button"
                  onMouseEnter={scheduleCloseSubmenu}
                  onClick={() => {
                    onAddToQueue(singlePath);
                    onClose();
                  }}
                  className={rowBtnClass}
                >
                  <ListEnd className="w-3.5 h-3.5 text-slate-300 shrink-0" />
                  <span>Add to queue</span>
                </button>
              )}
            </div>

            <div className="my-1.5 border-t border-white/[0.08]" />

            {/* Group 3: Edit metadata, View lyrics */}
            <div className="space-y-0.5" onMouseEnter={scheduleCloseSubmenu}>
              {onEditTrackDetails && (
                <button
                  type="button"
                  onClick={() => {
                    onEditTrackDetails(trackPaths);
                    onClose();
                  }}
                  className={rowBtnClass}
                >
                  <Pencil className="w-3.5 h-3.5 text-slate-300 shrink-0" />
                  <span>
                    {trackPaths.length > 1
                      ? `Edit metadata (${trackPaths.length})`
                      : "Edit metadata"}
                  </span>
                </button>
              )}

              {singlePath && onOpenTrackLyrics && (
                <button
                  type="button"
                  onClick={() => {
                    onOpenTrackLyrics(singlePath);
                    onClose();
                  }}
                  className={rowBtnClass}
                >
                  <Languages className="w-3.5 h-3.5 text-slate-300 shrink-0" />
                  <span>View lyrics</span>
                </button>
              )}
            </div>

            {/* Group 4: Playlist ordering / Remove from playlist OR Remove from library */}
            {activePlaylistId !== null && singlePath !== null ? (
              <>
                <div className="my-1.5 border-t border-white/[0.08]" />
                <div className="space-y-0.5" onMouseEnter={scheduleCloseSubmenu}>
                  {canMoveDownInPlaylist && onMoveDownInPlaylist && (
                    <button
                      type="button"
                      onClick={() => {
                        onMoveDownInPlaylist(singlePath);
                        onClose();
                      }}
                      className={rowBtnClass}
                    >
                      <ArrowDown className="w-3.5 h-3.5 text-slate-300 shrink-0" />
                      <span>Move down</span>
                    </button>
                  )}

                  {canMoveDownInPlaylist && onMoveToBottomInPlaylist && (
                    <button
                      type="button"
                      onClick={() => {
                        onMoveToBottomInPlaylist(singlePath);
                        onClose();
                      }}
                      className={rowBtnClass}
                    >
                      <ArrowDownToLine className="w-3.5 h-3.5 text-slate-300 shrink-0" />
                      <span>Move to bottom</span>
                    </button>
                  )}

                  <button
                    type="button"
                    onClick={async () => {
                      await onRemoveFromPlaylist(activePlaylistId, singlePath);
                      onClose();
                    }}
                    className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-left text-[12.5px] font-medium text-[#FF6B8A] hover:bg-[#FF3B48]/15 hover:text-[#FF83AC] transition-colors cursor-pointer"
                  >
                    <Trash2 className="w-3.5 h-3.5 shrink-0" />
                    <span>Remove from playlist</span>
                  </button>
                </div>
              </>
            ) : (
              singlePath !== null &&
              onDeleteTrack && (
                <>
                  <div className="my-1.5 border-t border-white/[0.08]" />
                  <div onMouseEnter={scheduleCloseSubmenu}>
                    <button
                      type="button"
                      onClick={() => {
                        onDeleteTrack(singlePath);
                        onClose();
                      }}
                      className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-left text-[12.5px] font-medium text-[#FF6B8A] hover:bg-[#FF3B48]/15 hover:text-[#FF83AC] transition-colors cursor-pointer"
                    >
                      <Trash2 className="w-3.5 h-3.5 shrink-0" />
                      <span>Remove from library</span>
                    </button>
                  </div>
                </>
              )
            )}
          </>
        ) : (
          /* Direct Playlist Picker mode (when clicking the row's quick Add-to-Playlist icon) */
          renderPlaylistSubmenuContent()
        )}
      </motion.div>
    </div>,
    document.body
  );
};
