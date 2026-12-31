import React, { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { AnimatePresence, motion } from "motion/react";
import {
  Heart,
  Languages,
  ListMusic,
  Mic2,
  Music2,
  Pause,
  Pencil,
  Play,
  Plus,
  Repeat,
  Repeat1,
  Shuffle,
  SkipBack,
  SkipForward,
  Volume1,
  Volume2,
  VolumeX,
} from "lucide-react";

import type { PlaybackState, Playlist, RepeatMode, Track } from "../types/music";
import type { RightPanelTab } from "./LyricsSidebar";
import { api, getCoverUrl } from "../lib/api";
import { formatDuration } from "../lib/format";
import { MOTION_BOUNCY, MOTION_LEAVE, MOTION_PRESS } from "../lib/motion";

interface PlaybackBarProps {
  currentTrack: Track | null;
  playback: PlaybackState;
  playlists: Playlist[];
  rightPanelOpen: boolean;
  rightPanelTab: RightPanelTab;
  onToggleRightPanelTab: (tab: RightPanelTab) => void;
  onTogglePlayPause: () => void;
  onNext: () => void;
  onPrevious: () => void;
  onSeek: (positionMs: number) => void;
  onVolumeChange: (volume: number) => void;
  onToggleShuffle: () => void;
  onCycleRepeat: () => void;
  onToggleFavourite: (path: string) => void;
  onInspectCurrent: () => void;
  onEditTrackDetails: (paths: string[]) => void;
  onOpenTrackLyrics: (path: string) => void;
  onAddToPlaylist: (playlistId: number, paths: string[]) => void;
  onCreatePlaylistAndAdd: (name: string, paths: string[]) => void;
}

export const PlaybackBar: React.FC<PlaybackBarProps> = ({
  currentTrack,
  playback,
  playlists,
  rightPanelOpen,
  rightPanelTab,
  onToggleRightPanelTab,
  onTogglePlayPause,
  onNext,
  onPrevious,
  onSeek,
  onVolumeChange,
  onToggleShuffle,
  onCycleRepeat,
  onToggleFavourite,
  onInspectCurrent,
  onEditTrackDetails,
  onOpenTrackLyrics,
  onAddToPlaylist,
  onCreatePlaylistAndAdd,
}) => {
  const [scrubPosMs, setScrubPosMs] = useState<number | null>(null);
  const [livePosMs, setLivePosMs] = useState<number>(playback.positionMs);
  const [liveDurationMs, setLiveDurationMs] = useState<number>(playback.durationMs);
  const [contextMenu, setContextMenu] = useState<{ x: number; y: number } | null>(null);
  const [newPlaylistOpen, setNewPlaylistOpen] = useState(false);
  const [newPlaylistName, setNewPlaylistName] = useState("");
  const lastNonZeroVolume = useRef<number>(0.85);

  const [hoveredTip, setHoveredTip] = useState<{
    label: string;
    top: number;
    left: number;
  } | null>(null);

  const showPortaledTooltip = (
    el: HTMLButtonElement | null,
    label: string
  ) => {
    if (!el) return;
    const rect = el.getBoundingClientRect();
    setHoveredTip({
      label,
      top: Math.max(10, rect.top - 10),
      left: rect.left + rect.width / 2,
    });
  };

  useEffect(() => {
    if (!contextMenu) return;
    const close = () => {
      setContextMenu(null);
      setNewPlaylistOpen(false);
      setNewPlaylistName("");
    };
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") close();
    };
    window.addEventListener("click", close);
    window.addEventListener("keydown", onKey);
    return () => {
      window.removeEventListener("click", close);
      window.removeEventListener("keydown", onKey);
    };
  }, [contextMenu]);

  useEffect(() => {
    setLivePosMs(playback.positionMs);
    setLiveDurationMs(playback.durationMs);
  }, [playback.currentPath, playback.positionMs, playback.durationMs]);

  useEffect(() => {
    let mounted = true;
    let unlisten: (() => void) | null = null;
    api
      .onPlaybackPosition((pos) => {
        if (!mounted) return;
        setLivePosMs(pos.positionMs);
        if (pos.durationMs > 0) setLiveDurationMs(pos.durationMs);
      })
      .then((fn) => {
        if (mounted) unlisten = fn;
        else fn();
      })
      .catch(() => {});
    return () => {
      mounted = false;
      unlisten?.();
    };
  }, []);

  const durationMs =
    liveDurationMs > 0 ? liveDurationMs : currentTrack?.durationMs ?? 0;
  const displayedPos = scrubPosMs !== null ? scrubPosMs : livePosMs;
  const volumePercent = Math.round(playback.volume * 100);
  const coverUrl = getCoverUrl(currentTrack?.coverHash);

  const handleToggleMute = () => {
    if (playback.volume > 0.001) {
      lastNonZeroVolume.current = playback.volume;
      onVolumeChange(0);
    } else {
      onVolumeChange(lastNonZeroVolume.current || 0.85);
    }
  };

  const repeatTitle: Record<RepeatMode, string> = {
    off: "Repeat: Off",
    all: "Repeat: All",
    one: "Repeat: One",
  };

  const isLyricsActive = rightPanelOpen && rightPanelTab === "lyrics";
  const isQueueActive = rightPanelOpen && rightPanelTab === "queue";

  return (
    <footer
      onContextMenu={(e) => e.preventDefault()}
      style={{
        backdropFilter: "blur(36px) saturate(190%)",
        WebkitBackdropFilter: "blur(36px) saturate(190%)",
      }}
      className="fixed bottom-3 left-3 right-3 z-30 select-none glass-dock h-[96px] px-5 rounded-[28px] grid grid-cols-[minmax(240px,1fr)_minmax(360px,1.65fr)_minmax(220px,1fr)] items-center gap-5 text-slate-100"
    >
        {/* Left: Artwork, Title, Artist, Pink Heart */}
        <div
          onContextMenu={(e) => {
            if (!currentTrack) return;
            e.preventDefault();
            e.stopPropagation();
            setNewPlaylistOpen(false);
            setNewPlaylistName("");
            setContextMenu({
              x: Math.min(e.clientX, window.innerWidth - 245),
              y: Math.max(16, e.clientY),
            });
          }}
          className="flex items-center gap-3.5 min-w-0"
        >
          <motion.button
            whileHover={{ scale: 1.04 }}
            whileTap={{ scale: 0.95 }}
            transition={MOTION_PRESS}
            type="button"
            onClick={onInspectCurrent}
            disabled={!currentTrack}
            className="w-16 h-16 rounded-2xl overflow-hidden shrink-0 flex items-center justify-center bg-white/[0.06] border border-white/15 hover:border-white/30 disabled:hover:border-white/15 transition-colors cursor-pointer shadow-lg shadow-black/35"
            title={currentTrack ? "Open Now Playing & Lyrics" : undefined}
          >
            {coverUrl ? (
              <img src={coverUrl} alt="" className="w-full h-full object-cover" />
            ) : (
              <Music2 className="w-7 h-7 text-slate-400" />
            )}
          </motion.button>

          <div className="min-w-0 flex-1">
            {currentTrack ? (
              <>
                <button
                  type="button"
                  onClick={onInspectCurrent}
                  className="block w-full text-left truncate text-[15px] font-semibold text-white hover:opacity-85 transition-opacity cursor-pointer leading-snug"
                  title={currentTrack.title}
                >
                  {currentTrack.title}
                </button>
                <p
                  className="text-[13px] truncate text-slate-400 leading-snug mt-0.5"
                  title={currentTrack.artist}
                >
                  {currentTrack.artist}
                </p>
              </>
            ) : (
              <>
                <p className="text-[14px] font-semibold text-slate-300">Not Playing</p>
                <p className="text-[12px] truncate text-slate-500 mt-0.5">
                  Click a song to play
                </p>
              </>
            )}
          </div>

          {currentTrack && (
            <motion.button
              whileTap={{ scale: 0.85 }}
              transition={MOTION_PRESS}
              type="button"
              onClick={() => onToggleFavourite(currentTrack.path)}
              className={`w-9 h-9 rounded-full flex items-center justify-center transition-colors shrink-0 cursor-pointer ${
                currentTrack.isFavourite
                  ? "text-[#FF83AC] bg-[#FF83AC]/15 hover:bg-[#FF83AC]/25"
                  : "text-slate-400 hover:text-white hover:bg-white/[0.08]"
              }`}
              title={
                currentTrack.isFavourite
                  ? "Remove from Favourite"
                  : "Add to Favourite"
              }
            >
              <Heart
                className={`w-5 h-5 ${
                  currentTrack.isFavourite ? "fill-[#FF83AC]" : ""
                }`}
              />
            </motion.button>
          )}
        </div>

        {/* Center: Clean Monochrome Transport Controls + Scrubber */}
        <div className="flex flex-col items-center justify-center gap-2 min-w-0 w-full max-w-2xl mx-auto">
          <div className="flex items-center gap-3">
            <motion.button
              whileTap={{ scale: 0.9 }}
              transition={MOTION_PRESS}
              type="button"
              onClick={onToggleShuffle}
              className={`w-9 h-9 rounded-full transition-colors cursor-pointer flex items-center justify-center ${
                playback.shuffle
                  ? "text-white bg-white/[0.15]"
                  : "text-slate-400 hover:text-white hover:bg-white/[0.08]"
              }`}
              title={playback.shuffle ? "Shuffle: On" : "Shuffle: Off"}
            >
              <Shuffle className="w-[18px] h-[18px]" />
            </motion.button>

            <motion.button
              whileTap={{ scale: 0.9 }}
              transition={MOTION_PRESS}
              type="button"
              onClick={onPrevious}
              disabled={!currentTrack}
              className="w-9 h-9 rounded-full text-slate-200 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer flex items-center justify-center disabled:opacity-35"
              title="Previous"
            >
              <SkipBack className="w-5 h-5 fill-current" />
            </motion.button>

            <motion.button
              whileHover={{ scale: 1.06 }}
              whileTap={{ scale: 0.93 }}
              transition={MOTION_PRESS}
              type="button"
              onClick={onTogglePlayPause}
              disabled={!currentTrack && playback.queueLen === 0}
              className="w-11 h-11 rounded-full flex items-center justify-center bg-white text-black shadow-lg shadow-black/40 cursor-pointer disabled:bg-white/15 disabled:text-white/35"
              title={playback.isPlaying ? "Pause" : "Play"}
            >
              {playback.isPlaying ? (
                <Pause className="w-5 h-5 fill-current" />
              ) : (
                <Play className="w-5 h-5 fill-current ml-0.5" />
              )}
            </motion.button>

            <motion.button
              whileTap={{ scale: 0.9 }}
              transition={MOTION_PRESS}
              type="button"
              onClick={onNext}
              disabled={!currentTrack}
              className="w-9 h-9 rounded-full text-slate-200 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer flex items-center justify-center disabled:opacity-35"
              title="Next"
            >
              <SkipForward className="w-5 h-5 fill-current" />
            </motion.button>

            <motion.button
              whileTap={{ scale: 0.9 }}
              transition={MOTION_PRESS}
              type="button"
              onClick={onCycleRepeat}
              className={`w-9 h-9 rounded-full transition-colors cursor-pointer flex items-center justify-center ${
                playback.repeatMode !== "off"
                  ? "text-white bg-white/[0.15]"
                  : "text-slate-400 hover:text-white hover:bg-white/[0.08]"
              }`}
              title={repeatTitle[playback.repeatMode]}
            >
              {playback.repeatMode === "one" ? (
                <Repeat1 className="w-[18px] h-[18px]" />
              ) : (
                <Repeat className="w-[18px] h-[18px]" />
              )}
            </motion.button>
          </div>

          <div className="w-full flex items-center gap-3">
            <span className="w-10 text-right text-xs tabular-nums shrink-0 font-medium text-slate-400">
              {formatDuration(displayedPos)}
            </span>

            <div className="group relative flex-1 h-5 flex items-center">
              <div className="w-full h-1.5 rounded-full overflow-hidden bg-white/15 transition-all duration-150">
                <div
                  className="h-full rounded-full bg-white/90 group-hover:bg-white transition-[width] duration-150"
                  style={{
                    width: `${
                      durationMs > 0
                        ? Math.min(100, Math.max(0, (displayedPos / durationMs) * 100))
                        : 0
                    }%`,
                  }}
                />
              </div>
              <input
                type="range"
                min={0}
                max={durationMs || 1}
                value={Math.min(displayedPos, durationMs || 1)}
                disabled={!currentTrack || durationMs <= 0}
                onChange={(e) => setScrubPosMs(Number(e.target.value))}
                onMouseUp={(e) => {
                  const val = Number((e.target as HTMLInputElement).value);
                  setScrubPosMs(null);
                  onSeek(val);
                }}
                onTouchEnd={(e) => {
                  const val = Number((e.target as HTMLInputElement).value);
                  setScrubPosMs(null);
                  onSeek(val);
                }}
                onKeyUp={(e) => {
                  const val = Number((e.target as HTMLInputElement).value);
                  setScrubPosMs(null);
                  onSeek(val);
                }}
                className="player-slider absolute inset-0 w-full h-full m-0"
                aria-label="Seek track position"
              />
            </div>

            <span className="w-10 text-left text-xs tabular-nums shrink-0 font-medium text-slate-500">
              {formatDuration(durationMs)}
            </span>
          </div>
        </div>

        {/* Right: Lyrics (Mic) + Queue + Volume */}
        <div className="flex items-center justify-end gap-2 min-w-0">
          <motion.button
            whileHover={{ scale: 1.05 }}
            whileTap={{ scale: 0.92 }}
            transition={MOTION_PRESS}
            type="button"
            onMouseEnter={(e) => showPortaledTooltip(e.currentTarget, "Lyrics")}
            onMouseLeave={() => setHoveredTip(null)}
            onClick={() => {
              setHoveredTip(null);
              onToggleRightPanelTab("lyrics");
            }}
            className={`w-10 h-10 rounded-full flex items-center justify-center border transition-colors cursor-pointer shrink-0 ${
              isLyricsActive
                ? "bg-white/[0.18] text-white border-white/25 shadow-[inset_0_1px_0_rgba(255,255,255,0.22)]"
                : "bg-transparent border-transparent text-slate-400 hover:text-white hover:bg-white/[0.08]"
            }`}
            aria-label="Lyrics"
          >
            <Mic2 className="w-5 h-5" />
          </motion.button>

          <motion.button
            whileHover={{ scale: 1.05 }}
            whileTap={{ scale: 0.92 }}
            transition={MOTION_PRESS}
            type="button"
            onMouseEnter={(e) => showPortaledTooltip(e.currentTarget, "Queue")}
            onMouseLeave={() => setHoveredTip(null)}
            onClick={() => {
              setHoveredTip(null);
              onToggleRightPanelTab("queue");
            }}
            className={`w-10 h-10 rounded-full flex items-center justify-center border transition-colors cursor-pointer shrink-0 ${
              isQueueActive
                ? "bg-white/[0.18] text-white border-white/25 shadow-[inset_0_1px_0_rgba(255,255,255,0.22)]"
                : "bg-transparent border-transparent text-slate-400 hover:text-white hover:bg-white/[0.08]"
            }`}
            aria-label="Queue"
          >
            <ListMusic className="w-5 h-5" />
          </motion.button>

          <button
            type="button"
            onClick={handleToggleMute}
            className="w-10 h-10 rounded-full flex items-center justify-center text-slate-400 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer shrink-0"
            title={playback.volume === 0 ? "Unmute" : "Mute"}
          >
            {playback.volume === 0 ? (
              <VolumeX className="w-5 h-5 text-slate-500" />
            ) : playback.volume < 0.5 ? (
              <Volume1 className="w-5 h-5" />
            ) : (
              <Volume2 className="w-5 h-5" />
            )}
          </button>

          <div className="group relative w-28 h-5 flex items-center">
            <div className="w-full h-1.5 rounded-full overflow-hidden bg-white/15">
              <div
                className="h-full rounded-full bg-white/90 group-hover:bg-white transition-colors"
                style={{ width: `${volumePercent}%` }}
              />
            </div>
            <input
              type="range"
              min={0}
              max={1}
              step={0.01}
              value={playback.volume}
              onChange={(e) => onVolumeChange(Number(e.target.value))}
              className="player-slider absolute inset-0 w-full h-full m-0"
              aria-label="Volume"
            />
          </div>
        </div>

      {/* Portaled Frosted Glass Hover Tooltip (Lyrics / Queue) */}
      {createPortal(
        <AnimatePresence>
          {hoveredTip && (
            <motion.div
              key={hoveredTip.label}
              initial={{ opacity: 0, y: 4, scale: 0.95 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, y: 2, scale: 0.96, transition: MOTION_LEAVE }}
              transition={MOTION_BOUNCY}
              style={{
                top: hoveredTip.top,
                left: hoveredTip.left,
                transform: "translate(-50%, -100%)",
              }}
              className="pointer-events-none fixed z-[9999] px-2.5 py-1 rounded-full glass-popover text-[11px] font-medium text-white whitespace-nowrap select-none"
            >
              {hoveredTip.label}
            </motion.div>
          )}
        </AnimatePresence>,
        document.body
      )}

      {/* Right-Click Context Menu for Currently Playing Song */}
      {contextMenu && currentTrack && (
        <div
          style={{
            left: contextMenu.x,
            bottom: Math.max(12, window.innerHeight - contextMenu.y + 6),
          }}
          onClick={(e) => e.stopPropagation()}
          className="pointer-events-auto fixed z-[110] w-56 py-1.5 glass-popover text-xs text-slate-100"
        >
          <button
            type="button"
            onClick={() => {
              onEditTrackDetails([currentTrack.path]);
              setContextMenu(null);
            }}
            className="w-full px-3 py-2 flex items-center gap-2.5 text-left hover:bg-white/[0.08] transition-colors cursor-pointer"
          >
            <Pencil className="w-3.5 h-3.5 text-slate-400" />
            <span>Edit metadata</span>
          </button>

          <button
            type="button"
            onClick={() => {
              onOpenTrackLyrics(currentTrack.path);
              setContextMenu(null);
            }}
            className="w-full px-3 py-2 flex items-center gap-2.5 text-left hover:bg-white/[0.08] transition-colors cursor-pointer"
          >
            <Languages className="w-3.5 h-3.5 text-slate-400" />
            <span>View lyrics studio</span>
          </button>

          <div className="my-1 border-t border-white/10" />
          <div className="px-3 py-1 text-[10px] font-semibold uppercase tracking-wider text-slate-400">
            Add to playlist
          </div>

          {playlists.length === 0 ? (
            <div className="px-3 py-1.5 text-[11px] text-slate-500">
              No playlists yet
            </div>
          ) : (
            <div className="max-h-40 overflow-y-auto">
              {playlists.map((pl) => (
                <button
                  key={pl.id}
                  type="button"
                  onClick={() => {
                    onAddToPlaylist(pl.id, [currentTrack.path]);
                    setContextMenu(null);
                  }}
                  className="w-full px-3 py-1.5 flex items-center gap-2 text-left text-slate-100 hover:bg-white/[0.08] truncate transition-colors cursor-pointer"
                >
                  <ListMusic className="w-3.5 h-3.5 text-slate-300 shrink-0" />
                  <span className="truncate">{pl.name}</span>
                </button>
              ))}
            </div>
          )}

          <div className="my-1 border-t border-white/10" />
          {newPlaylistOpen ? (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                const trimmed = newPlaylistName.trim();
                if (!trimmed) return;
                onCreatePlaylistAndAdd(trimmed, [currentTrack.path]);
                setContextMenu(null);
                setNewPlaylistOpen(false);
                setNewPlaylistName("");
              }}
              className="px-2.5 py-1.5 flex items-center gap-1.5"
            >
              <input
                type="text"
                autoFocus
                value={newPlaylistName}
                onChange={(e) => setNewPlaylistName(e.target.value)}
                placeholder="Playlist name..."
                className="flex-1 min-w-0 px-2 py-1 rounded-lg bg-white/[0.06] border border-white/20 text-xs text-white focus:outline-none focus:border-white/40"
              />
              <button
                type="submit"
                className="px-2.5 py-1 rounded-full bg-white text-black font-semibold hover:bg-white/90 cursor-pointer"
              >
                Add
              </button>
            </form>
          ) : (
            <button
              type="button"
              onClick={() => setNewPlaylistOpen(true)}
              className="w-full px-3 py-2 flex items-center gap-2.5 text-left text-slate-100 hover:bg-white/[0.08] transition-colors cursor-pointer"
            >
              <Plus className="w-3.5 h-3.5 text-slate-400" />
              <span>Create playlist...</span>
            </button>
          )}
        </div>
      )}
    </footer>
  );
};
