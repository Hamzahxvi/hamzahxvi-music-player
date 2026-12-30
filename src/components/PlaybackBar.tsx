import React, { useEffect, useRef, useState } from "react";
import {
  Heart,
  Languages,
  ListMusic,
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
import { api, getCoverUrl } from "../lib/api";
import { formatDuration } from "../lib/format";

interface PlaybackBarProps {
  currentTrack: Track | null;
  playback: PlaybackState;
  playlists: Playlist[];
  onTogglePlayPause: () => void;
  onNext: () => void;
  onPrevious: () => void;
  onSeek: (positionMs: number) => void;
  onVolumeChange: (volume: number) => void;
  onToggleShuffle: () => void;
  onCycleRepeat: () => void;
  onToggleFavourite: (path: string) => void;
  onInspectCurrent: () => void;
  onOpenLyrics: () => void;
  onEditTrackDetails: (paths: string[]) => void;
  onOpenTrackLyrics: (path: string) => void;
  onAddToPlaylist: (playlistId: number, paths: string[]) => void;
  onCreatePlaylistAndAdd: (name: string, paths: string[]) => void;
}

export const PlaybackBar: React.FC<PlaybackBarProps> = ({
  currentTrack,
  playback,
  playlists,
  onTogglePlayPause,
  onNext,
  onPrevious,
  onSeek,
  onVolumeChange,
  onToggleShuffle,
  onCycleRepeat,
  onToggleFavourite,
  onInspectCurrent,
  onOpenLyrics,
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

  const dockContainerClass =
    "bg-[#121212] border border-white/10 rounded-lg text-[#FAF9FF]";

  return (
    <footer
      onContextMenu={(e) => e.preventDefault()}
      className="relative px-2 py-2 bg-black flex items-center justify-between gap-2 shrink-0 select-none z-20"
    >
      {/* Left Panel: Current Track Info (Right-click for Edit / Lyrics / Playlist) */}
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
        className={`w-[28%] min-w-[205px] h-[68px] px-3 flex items-center gap-3 min-w-0 ${dockContainerClass}`}
      >
        <button
          type="button"
          onClick={onInspectCurrent}
          disabled={!currentTrack}
          className="w-11 h-11 rounded-[6px] overflow-hidden shrink-0 flex items-center justify-center bg-[#1F1F1F] border border-white/10 hover:border-white/25 disabled:hover:border-white/10 transition-colors cursor-pointer"
          title={currentTrack ? "Open Now Playing & Lyrics" : undefined}
        >
          {coverUrl ? (
            <img src={coverUrl} alt="" className="w-full h-full object-cover" />
          ) : (
            <Music2 className="w-5 h-5 text-[#9896AF]" />
          )}
        </button>

        <div className="min-w-0 flex-1">
          {currentTrack ? (
            <>
              <button
                type="button"
                onClick={onInspectCurrent}
                className="block w-full text-left truncate text-[13px] font-semibold text-[#FAF9FF] hover:text-[#1ED760] transition-colors cursor-pointer"
                title={currentTrack.title}
              >
                {currentTrack.title}
              </button>
              <p
                className="text-[11px] truncate text-[#B9B7CB]"
                title={currentTrack.artist}
              >
                {currentTrack.artist}
              </p>
            </>
          ) : (
            <>
              <p className="text-xs font-semibold text-[#B9B7CB]">
                Not Playing
              </p>
              <p className="text-[11px] truncate text-[#9896AF]">
                Double-click a track to play
              </p>
            </>
          )}
        </div>

        {currentTrack && (
          <button
            type="button"
            onClick={() => onToggleFavourite(currentTrack.path)}
            className={`p-1.5 rounded-full transition-colors shrink-0 cursor-pointer ${
              currentTrack.isFavourite
                ? "text-[#FF83AC] bg-[#FF83AC]/15 hover:bg-[#FF83AC]/25"
                : "text-[#9896AF] hover:text-[#FAF9FF] hover:bg-white/[0.07]"
            }`}
            title={
              currentTrack.isFavourite ? "Remove from Favourites" : "Add to Favourites"
            }
          >
            <Heart
              className={`w-4 h-4 ${
                currentTrack.isFavourite ? "fill-[#FF83AC]" : ""
              }`}
            />
          </button>
        )}
      </div>

      {/* Center Panel: Transport Controls + Slim Seek Bar */}
      <div
        className={`flex-1 max-w-2xl h-[68px] px-4 py-1.5 flex items-center gap-3.5 min-w-0 ${dockContainerClass}`}
      >
        <div className="flex items-center gap-1 shrink-0">
          <button
            type="button"
            onClick={onToggleShuffle}
            className={`p-1.5 rounded-full transition-colors cursor-pointer flex items-center justify-center ${
              playback.shuffle
                ? "text-[#1ED760] bg-[#1ED760]/15"
                : "text-[#B9B7CB] hover:text-[#FAF9FF] hover:bg-white/[0.07]"
            }`}
            title={playback.shuffle ? "Shuffle: On" : "Shuffle: Off"}
          >
            <Shuffle className="w-3.5 h-3.5" />
          </button>

          <button
            type="button"
            onClick={onPrevious}
            disabled={!currentTrack}
            className="p-1.5 rounded-full text-[#FAF9FF]/85 hover:text-[#FAF9FF] hover:bg-white/[0.07] transition-colors cursor-pointer flex items-center justify-center disabled:opacity-35"
            title="Previous"
          >
            <SkipBack className="w-4 h-4 fill-current" />
          </button>

          <button
            type="button"
            onClick={onTogglePlayPause}
            disabled={!currentTrack && playback.queueLen === 0}
            className="w-9 h-9 rounded-full flex items-center justify-center bg-[#FFFFFF] hover:scale-105 text-[#000000] transition-transform cursor-pointer active:scale-95 disabled:bg-white/15 disabled:text-white/35"
            title={playback.isPlaying ? "Pause" : "Play"}
          >
            {playback.isPlaying ? (
              <Pause className="w-4 h-4 fill-current" />
            ) : (
              <Play className="w-4 h-4 fill-current ml-0.5" />
            )}
          </button>

          <button
            type="button"
            onClick={onNext}
            disabled={!currentTrack}
            className="p-1.5 rounded-full text-[#FAF9FF]/85 hover:text-[#FAF9FF] hover:bg-white/[0.07] transition-colors cursor-pointer flex items-center justify-center disabled:opacity-35"
            title="Next"
          >
            <SkipForward className="w-4 h-4 fill-current" />
          </button>

          <button
            type="button"
            onClick={onCycleRepeat}
            className={`p-1.5 rounded-full transition-colors cursor-pointer flex items-center justify-center ${
              playback.repeatMode !== "off"
                ? "text-[#1ED760] bg-[#1ED760]/15"
                : "text-[#B9B7CB] hover:text-[#FAF9FF] hover:bg-white/[0.07]"
            }`}
            title={repeatTitle[playback.repeatMode]}
          >
            {playback.repeatMode === "one" ? (
              <Repeat1 className="w-3.5 h-3.5" />
            ) : (
              <Repeat className="w-3.5 h-3.5" />
            )}
          </button>
        </div>

        {/* Clean Straight-Line Seek Bar */}
        <div className="flex-1 min-w-0 flex items-center gap-2.5">
          <span className="w-9 text-right text-[11px] tabular-nums shrink-0 font-medium text-[#B9B7CB]">
            {formatDuration(displayedPos)}
          </span>

          <div className="group relative flex-1 h-5 flex items-center">
            <div className="w-full h-1 group-hover:h-1.5 rounded-full overflow-hidden bg-white/15 transition-all duration-150">
              <div
                className="h-full rounded-full bg-[#FAF9FF] group-hover:bg-[#1ED760] transition-[width,background-color] duration-150"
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

          <span className="w-9 text-left text-[11px] tabular-nums shrink-0 font-medium text-[#9896AF]">
            {formatDuration(durationMs)}
          </span>
        </div>
      </div>

      {/* Right Panel: Lyrics + Volume */}
      <div
        className={`w-[24%] min-w-[185px] h-[68px] px-3 flex items-center justify-end gap-2 ${dockContainerClass}`}
      >
        <button
          type="button"
          onClick={onOpenLyrics}
          disabled={!currentTrack}
          className={`inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-full text-xs transition-colors disabled:opacity-35 cursor-pointer ${
            currentTrack && currentTrack.lyricEntries.length > 0
              ? "text-[#1ED760] bg-[#1ED760]/15 hover:bg-[#1ED760]/25 border border-[#1ED760]/30"
              : "text-[#B9B7CB] hover:text-[#FAF9FF] hover:bg-white/[0.07]"
          }`}
          title="Open Multi-Language / Side-by-Side Lyrics"
        >
          <Languages className="w-3.5 h-3.5" />
          <span className="hidden lg:inline text-[11px] font-semibold">Lyrics</span>
        </button>

        <button
          type="button"
          onClick={handleToggleMute}
          className="p-1.5 rounded-full text-[#B9B7CB] hover:text-[#FAF9FF] hover:bg-white/[0.07] transition-colors cursor-pointer"
          title={playback.volume === 0 ? "Unmute" : "Mute"}
        >
          {playback.volume === 0 ? (
            <VolumeX className="w-4 h-4 text-[#9896AF]" />
          ) : playback.volume < 0.5 ? (
            <Volume1 className="w-4 h-4" />
          ) : (
            <Volume2 className="w-4 h-4" />
          )}
        </button>

        <div className="group relative w-20 h-4 flex items-center">
          <div className="w-full h-1 rounded-full overflow-hidden bg-white/15">
            <div
              className="h-full rounded-full bg-[#FAF9FF] group-hover:bg-[#1ED760] transition-colors"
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

        <span className="w-8 text-right text-[11px] tabular-nums font-medium text-[#9896AF]">
          {volumePercent}%
        </span>
      </div>

      {/* Right-Click Context Menu for Currently Playing Song */}
      {contextMenu && currentTrack && (
        <div
          style={{
            left: contextMenu.x,
            bottom: Math.max(12, window.innerHeight - contextMenu.y + 6),
          }}
          onClick={(e) => e.stopPropagation()}
          className="fixed z-50 w-56 py-1.5 rounded-xl bg-[#1F1F1F] border border-white/10 shadow-2xl shadow-black/70 text-xs text-[#FAF9FF]"
        >
          <button
            type="button"
            onClick={() => {
              onEditTrackDetails([currentTrack.path]);
              setContextMenu(null);
            }}
            className="w-full px-3 py-2 flex items-center gap-2.5 text-left hover:bg-white/[0.07] transition-colors cursor-pointer"
          >
            <Pencil className="w-3.5 h-3.5 text-[#B9B7CB]" />
            <span>Edit Music Details</span>
          </button>

          <button
            type="button"
            onClick={() => {
              onOpenTrackLyrics(currentTrack.path);
              setContextMenu(null);
            }}
            className="w-full px-3 py-2 flex items-center gap-2.5 text-left hover:bg-white/[0.07] transition-colors cursor-pointer"
          >
            <Languages className="w-3.5 h-3.5 text-[#B9B7CB]" />
            <span>Multi-Language Lyrics</span>
          </button>

          <div className="my-1 border-t border-white/10" />
          <div className="px-3 py-1 text-[10px] font-semibold uppercase tracking-wider text-[#9896AF]">
            Add to Playlist
          </div>

          {playlists.length === 0 ? (
            <div className="px-3 py-1.5 text-[11px] text-[#9896AF]">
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
                  className="w-full px-3 py-1.5 flex items-center gap-2 text-left text-[#FAF9FF] hover:bg-white/[0.07] truncate transition-colors cursor-pointer"
                >
                  <ListMusic className="w-3.5 h-3.5 text-[#1ED760] shrink-0" />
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
                className="flex-1 min-w-0 px-2 py-1 rounded bg-[#121212] border border-white/15 text-xs text-[#FAF9FF] focus:outline-none focus:border-[#1ED760]"
              />
              <button
                type="submit"
                className="px-2.5 py-1 rounded-full bg-[#1ED760] text-black font-semibold hover:bg-[#3be477] cursor-pointer"
              >
                Add
              </button>
            </form>
          ) : (
            <button
              type="button"
              onClick={() => setNewPlaylistOpen(true)}
              className="w-full px-3 py-2 flex items-center gap-2.5 text-left text-[#FAF9FF] hover:bg-white/[0.07] transition-colors cursor-pointer"
            >
              <Plus className="w-3.5 h-3.5 text-[#B9B7CB]" />
              <span>New Playlist...</span>
            </button>
          )}
        </div>
      )}
    </footer>
  );
};
