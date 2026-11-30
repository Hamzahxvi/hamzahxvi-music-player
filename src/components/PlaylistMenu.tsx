import React, { useEffect, useRef, useState } from "react";
import {
  Check,
  Languages,
  ListMusic,
  Pencil,
  Play,
  Plus,
  Trash2,
} from "lucide-react";

import type { Playlist } from "../types/music";

interface PlaylistMenuProps {
  x: number;
  y: number;
  trackPaths: string[];
  playlists: Playlist[];
  activePlaylistId: number | null;
  showTrackActions?: boolean;
  onClose: () => void;
  onPlayTrackPath?: (path: string) => void;
  onEditTrackDetails?: (paths: string[]) => void;
  onOpenTrackLyrics?: (path: string) => void;
  onAddToPlaylist: (playlistId: number, paths: string[]) => Promise<void>;
  onRemoveFromPlaylist: (playlistId: number, path: string) => Promise<void>;
  onCreateAndAdd: (name: string, paths: string[]) => Promise<void>;
}

export const PlaylistMenu: React.FC<PlaylistMenuProps> = ({
  x,
  y,
  trackPaths,
  playlists,
  activePlaylistId,
  showTrackActions = true,
  onClose,
  onPlayTrackPath,
  onEditTrackDetails,
  onOpenTrackLyrics,
  onAddToPlaylist,
  onRemoveFromPlaylist,
  onCreateAndAdd,
}) => {
  const menuRef = useRef<HTMLDivElement>(null);
  const [creating, setCreating] = useState(false);
  const [newName, setNewName] = useState("");

  useEffect(() => {
    const onPointerDown = (e: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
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
    };
  }, [onClose]);

  const singlePath = trackPaths.length === 1 ? trackPaths[0] : null;
  const menuWidth = 232;
  const approxHeight = Math.min(
    420,
    (showTrackActions ? 116 : 0) + 96 + playlists.length * 32
  );
  const left = Math.max(8, Math.min(x, window.innerWidth - menuWidth - 12));
  const top = Math.max(8, Math.min(y + 4, window.innerHeight - approxHeight - 90));

  return (
    <div
      ref={menuRef}
      style={{ left, top, width: menuWidth }}
      className="fixed z-50 rounded-lg bg-slate-900 border border-slate-700/90 shadow-2xl shadow-black/60 py-1.5 text-xs text-slate-200"
      onClick={(e) => e.stopPropagation()}
    >
      {showTrackActions && (
        <>
          {singlePath && onPlayTrackPath && (
            <button
              type="button"
              onClick={() => {
                onPlayTrackPath(singlePath);
                onClose();
              }}
              className="w-full flex items-center gap-2 px-3 py-1.5 text-left hover:bg-slate-800 transition-colors cursor-pointer"
            >
              <Play className="w-3.5 h-3.5 text-teal-400 fill-teal-400 shrink-0" />
              <span>Play Now</span>
            </button>
          )}

          {onEditTrackDetails && (
            <button
              type="button"
              onClick={() => {
                onEditTrackDetails(trackPaths);
                onClose();
              }}
              className="w-full flex items-center gap-2 px-3 py-1.5 text-left hover:bg-slate-800 transition-colors cursor-pointer"
            >
              <Pencil className="w-3.5 h-3.5 text-teal-400 shrink-0" />
              <span>
                {trackPaths.length > 1
                  ? `Edit Details (${trackPaths.length} tracks)`
                  : "Edit Music Details"}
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
              className="w-full flex items-center gap-2 px-3 py-1.5 text-left hover:bg-slate-800 transition-colors cursor-pointer"
            >
              <Languages className="w-3.5 h-3.5 text-slate-400 shrink-0" />
              <span>Multi-Language Lyrics</span>
            </button>
          )}

          <div className="border-t border-slate-800 my-1" />
        </>
      )}

      <div className="px-3 py-1 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
        {trackPaths.length > 1
          ? `Add ${trackPaths.length} tracks to playlist`
          : "Add to Playlist"}
      </div>

      <div className="max-h-48 overflow-y-auto py-0.5">
        {playlists.length === 0 ? (
          <div className="px-3 py-2 text-slate-500">No playlists yet</div>
        ) : (
          playlists.map((pl) => {
            const alreadyIn =
              singlePath !== null && pl.trackPaths.includes(singlePath);
            return (
              <button
                key={pl.id}
                type="button"
                onClick={async () => {
                  await onAddToPlaylist(pl.id, trackPaths);
                  onClose();
                }}
                className="w-full flex items-center gap-2 px-3 py-1.5 text-left hover:bg-slate-800 transition-colors cursor-pointer"
              >
                <ListMusic className="w-3.5 h-3.5 text-slate-400 shrink-0" />
                <span className="truncate flex-1">{pl.name}</span>
                {alreadyIn && <Check className="w-3.5 h-3.5 text-teal-400 shrink-0" />}
              </button>
            );
          })
        )}
      </div>

      <div className="border-t border-slate-800 my-1" />

      {creating ? (
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            const trimmed = newName.trim();
            if (!trimmed) return;
            await onCreateAndAdd(trimmed, trackPaths);
            onClose();
          }}
          className="px-2 py-1"
        >
          <input
            type="text"
            autoFocus
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
            placeholder="New playlist name..."
            className="w-full px-2 py-1 rounded bg-slate-950 border border-teal-500/50 text-xs text-slate-100 placeholder-slate-500 focus:outline-none"
          />
        </form>
      ) : (
        <button
          type="button"
          onClick={() => setCreating(true)}
          className="w-full flex items-center gap-2 px-3 py-1.5 text-left text-teal-400 hover:bg-slate-800 transition-colors cursor-pointer"
        >
          <Plus className="w-3.5 h-3.5" />
          <span>New Playlist...</span>
        </button>
      )}

      {activePlaylistId !== null && singlePath !== null && (
        <>
          <div className="border-t border-slate-800 my-1" />
          <button
            type="button"
            onClick={async () => {
              await onRemoveFromPlaylist(activePlaylistId, singlePath);
              onClose();
            }}
            className="w-full flex items-center gap-2 px-3 py-1.5 text-left text-rose-400 hover:bg-rose-500/10 transition-colors cursor-pointer"
          >
            <Trash2 className="w-3.5 h-3.5" />
            <span>Remove from Playlist</span>
          </button>
        </>
      )}
    </div>
  );
};
