import React, { useEffect, useRef, useState } from "react";
import {
  Heart,
  Languages,
  Music2,
  Pause,
  Play,
  Repeat,
  Repeat1,
  Shuffle,
  SkipBack,
  SkipForward,
  Volume1,
  Volume2,
  VolumeX,
} from "lucide-react";

import type { PlaybackState, RepeatMode, Track } from "../types/music";
import { api, getCoverUrl } from "../lib/api";
import { formatDuration } from "../lib/format";

interface PlaybackBarProps {
  currentTrack: Track | null;
  playback: PlaybackState;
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
}

export const PlaybackBar: React.FC<PlaybackBarProps> = ({
  currentTrack,
  playback,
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
}) => {
  const [draggingSeek, setDraggingSeek] = useState<number | null>(null);
  const [livePosMs, setLivePosMs] = useState<number>(playback.positionMs);
  const [liveDurationMs, setLiveDurationMs] = useState<number>(playback.durationMs);
  const lastNonZeroVolume = useRef<number>(0.85);

  // Sync local seek bar when playback state changes (track switch, seek, pause/play)
  useEffect(() => {
    setLivePosMs(playback.positionMs);
    setLiveDurationMs(playback.durationMs);
  }, [playback.currentPath, playback.positionMs, playback.durationMs]);

  // Listen to 250ms position ticks locally so App/Sidebar/TrackList don't re-render while playing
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
  const displayedPos = draggingSeek !== null ? draggingSeek : livePosMs;
  const seekPercent =
    durationMs > 0 ? Math.min(100, Math.max(0, (displayedPos / durationMs) * 100)) : 0;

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

  return (
    <footer className="h-20 px-5 bg-slate-900/95 border-t border-slate-800 flex items-center justify-between gap-4 shrink-0 select-none">
      {/* Left: Current Track Info */}
      <div className="w-[30%] min-w-[200px] flex items-center gap-3 min-w-0">
        <button
          type="button"
          onClick={onInspectCurrent}
          disabled={!currentTrack}
          className="w-12 h-12 rounded-md bg-slate-800 border border-slate-700/60 overflow-hidden shrink-0 flex items-center justify-center hover:border-teal-500/50 transition-colors disabled:hover:border-slate-700/60 cursor-pointer"
          title={currentTrack ? "Inspect track tags & lyrics" : undefined}
        >
          {coverUrl ? (
            <img src={coverUrl} alt="" className="w-full h-full object-cover" />
          ) : (
            <Music2 className="w-5 h-5 text-slate-600" />
          )}
        </button>

        <div className="min-w-0 flex-1">
          {currentTrack ? (
            <>
              <button
                type="button"
                onClick={onInspectCurrent}
                className="block w-full text-left text-[13px] font-medium text-slate-100 hover:text-teal-300 truncate transition-colors cursor-pointer"
                title={currentTrack.title}
              >
                {currentTrack.title}
              </button>
              <p className="text-xs text-slate-400 truncate" title={currentTrack.artist}>
                {currentTrack.artist}
              </p>
            </>
          ) : (
            <>
              <p className="text-xs font-medium text-slate-500">Not Playing</p>
              <p className="text-[11px] text-slate-600">Double-click a track to play</p>
            </>
          )}
        </div>

        {currentTrack && (
          <button
            type="button"
            onClick={() => onToggleFavourite(currentTrack.path)}
            className={`p-1.5 rounded-md transition-colors shrink-0 cursor-pointer ${
              currentTrack.isFavourite
                ? "text-teal-400 hover:bg-teal-500/15"
                : "text-slate-500 hover:text-slate-200 hover:bg-slate-800"
            }`}
            title={
              currentTrack.isFavourite ? "Remove from Favourites" : "Add to Favourites"
            }
          >
            <Heart
              className={`w-4 h-4 ${currentTrack.isFavourite ? "fill-teal-400" : ""}`}
            />
          </button>
        )}
      </div>

      {/* Center: Transport Controls + Seek Bar */}
      <div className="flex-1 max-w-xl flex flex-col items-center gap-1.5">
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={onToggleShuffle}
            className={`p-1.5 rounded-md transition-colors cursor-pointer relative ${
              playback.shuffle
                ? "text-teal-400 bg-teal-500/10"
                : "text-slate-400 hover:text-slate-100 hover:bg-slate-800/70"
            }`}
            title={playback.shuffle ? "Shuffle: On" : "Shuffle: Off"}
          >
            <Shuffle className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={onPrevious}
            disabled={!currentTrack}
            className="p-1.5 rounded-md text-slate-300 hover:text-slate-100 hover:bg-slate-800/70 disabled:opacity-40 transition-colors cursor-pointer"
            title="Previous"
          >
            <SkipBack className="w-4 h-4 fill-current" />
          </button>

          <button
            type="button"
            onClick={onTogglePlayPause}
            disabled={!currentTrack && playback.queueLen === 0}
            className="w-9 h-9 rounded-full bg-teal-500 hover:bg-teal-400 text-slate-950 flex items-center justify-center transition-colors disabled:bg-slate-800 disabled:text-slate-600 cursor-pointer"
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
            className="p-1.5 rounded-md text-slate-300 hover:text-slate-100 hover:bg-slate-800/70 disabled:opacity-40 transition-colors cursor-pointer"
            title="Next"
          >
            <SkipForward className="w-4 h-4 fill-current" />
          </button>

          <button
            type="button"
            onClick={onCycleRepeat}
            className={`p-1.5 rounded-md transition-colors cursor-pointer ${
              playback.repeatMode !== "off"
                ? "text-teal-400 bg-teal-500/10"
                : "text-slate-400 hover:text-slate-100 hover:bg-slate-800/70"
            }`}
            title={repeatTitle[playback.repeatMode]}
          >
            {playback.repeatMode === "one" ? (
              <Repeat1 className="w-4 h-4" />
            ) : (
              <Repeat className="w-4 h-4" />
            )}
          </button>
        </div>

        {/* Interactive Seek Bar */}
        <div className="w-full flex items-center gap-2.5">
          <span className="w-10 text-right text-[11px] text-slate-400 tabular-nums">
            {formatDuration(displayedPos)}
          </span>

          <div className="relative flex-1 h-4 flex items-center">
            <div className="w-full h-1 rounded-full bg-slate-800 overflow-hidden">
              <div
                className="h-full bg-teal-400 rounded-full"
                style={{ width: `${seekPercent}%` }}
              />
            </div>
            <input
              type="range"
              min={0}
              max={durationMs || 1}
              value={Math.min(displayedPos, durationMs || 1)}
              disabled={!currentTrack || durationMs <= 0}
              onChange={(e) => setDraggingSeek(Number(e.target.value))}
              onMouseUp={(e) => {
                const val = Number((e.target as HTMLInputElement).value);
                setDraggingSeek(null);
                onSeek(val);
              }}
              onTouchEnd={(e) => {
                const val = Number((e.target as HTMLInputElement).value);
                setDraggingSeek(null);
                onSeek(val);
              }}
              onKeyUp={(e) => {
                const val = Number((e.target as HTMLInputElement).value);
                setDraggingSeek(null);
                onSeek(val);
              }}
              className="player-slider absolute inset-0 w-full h-full m-0"
              aria-label="Seek track position"
            />
          </div>

          <span className="w-10 text-left text-[11px] text-slate-400 tabular-nums">
            {formatDuration(durationMs)}
          </span>
        </div>
      </div>

      {/* Right: Lyrics Button + Volume Slider */}
      <div className="w-[26%] min-w-[180px] flex items-center justify-end gap-2">
        <button
          type="button"
          onClick={onOpenLyrics}
          disabled={!currentTrack}
          className={`inline-flex items-center gap-1 px-2 py-1 rounded-md text-xs transition-colors disabled:opacity-35 cursor-pointer ${
            currentTrack && currentTrack.lyricEntries.length > 0
              ? "text-teal-400 bg-teal-500/10 hover:bg-teal-500/20 border border-teal-500/30"
              : "text-slate-400 hover:text-slate-100 hover:bg-slate-800/70"
          }`}
          title="Open Multi-Language / Side-by-Side Lyrics"
        >
          <Languages className="w-3.5 h-3.5" />
          <span className="hidden md:inline text-[11px] font-medium">Lyrics</span>
        </button>

        <button
          type="button"
          onClick={handleToggleMute}
          className="p-1.5 rounded-md text-slate-400 hover:text-slate-100 hover:bg-slate-800/70 transition-colors cursor-pointer"
          title={playback.volume === 0 ? "Unmute" : "Mute"}
        >
          {playback.volume === 0 ? (
            <VolumeX className="w-4 h-4 text-slate-500" />
          ) : playback.volume < 0.5 ? (
            <Volume1 className="w-4 h-4" />
          ) : (
            <Volume2 className="w-4 h-4" />
          )}
        </button>

        <div className="relative w-24 h-4 flex items-center">
          <div className="w-full h-1 rounded-full bg-slate-800 overflow-hidden">
            <div
              className="h-full bg-teal-400 rounded-full"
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

        <span className="w-8 text-right text-[11px] text-slate-500 tabular-nums">
          {volumePercent}%
        </span>
      </div>
    </footer>
  );
};
