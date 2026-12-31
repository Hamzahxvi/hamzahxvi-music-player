import React, { useEffect, useMemo, useRef, useState } from "react";
import { motion } from "motion/react";
import {
  Columns2,
  Heart,
  Loader2,
  Music2,
  Pause,
  Play,
  Repeat,
  Repeat1,
  Shuffle,
  SkipBack,
  SkipForward,
  Sparkles,
  X,
} from "lucide-react";

import type { PlaybackState, RepeatMode, Track } from "../types/music";
import { api, getCoverUrl } from "../lib/api";
import { formatDuration } from "../lib/format";
import { MOTION_APPEAR, MOTION_PRESS } from "../lib/motion";
import { findActiveLyricIndex, parseSyncedLyrics } from "../lib/syncedLyrics";

interface NowPlayingModalProps {
  track: Track;
  playback: PlaybackState;
  onTogglePlayPause: () => void;
  onNext: () => void;
  onPrevious: () => void;
  onSeek: (positionMs: number) => void;
  onToggleShuffle: () => void;
  onCycleRepeat: () => void;
  onToggleFavourite: (path: string) => void;
  onOpenLyricsStudio: (track: Track) => void;
  onQuickFetchLyrics: (track: Track) => Promise<boolean>;
  onClose: () => void;
}

const LYRICS_FADE_MASK: React.CSSProperties = {
  maskImage:
    "linear-gradient(to bottom, transparent 0%, black 10%, black 88%, transparent 100%)",
  WebkitMaskImage:
    "linear-gradient(to bottom, transparent 0%, black 10%, black 88%, transparent 100%)",
};

export const NowPlayingModal: React.FC<NowPlayingModalProps> = ({
  track,
  playback,
  onTogglePlayPause,
  onNext,
  onPrevious,
  onSeek,
  onToggleShuffle,
  onCycleRepeat,
  onToggleFavourite,
  onOpenLyricsStudio,
  onQuickFetchLyrics,
  onClose,
}) => {
  const [livePosMs, setLivePosMs] = useState(playback.positionMs);
  const [liveDurationMs, setLiveDurationMs] = useState(playback.durationMs);
  const [draggingSeek, setDraggingSeek] = useState<number | null>(null);
  const [selectedLang, setSelectedLang] = useState<string>(
    track.lyricEntries[0]?.language ?? ""
  );
  const [fetchingLyrics, setFetchingLyrics] = useState(false);

  useEffect(() => {
    setLivePosMs(playback.positionMs);
    setLiveDurationMs(playback.durationMs);
  }, [playback.currentPath, playback.positionMs, playback.durationMs]);

  useEffect(() => {
    setSelectedLang((prev) =>
      track.lyricEntries.some((e) => e.language === prev)
        ? prev
        : track.lyricEntries[0]?.language ?? ""
    );
  }, [track.path, track.lyricEntries]);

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

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);

  const coverUrl = getCoverUrl(track.coverHash);
  const durationMs = liveDurationMs > 0 ? liveDurationMs : track.durationMs;
  const displayedPos = draggingSeek !== null ? draggingSeek : livePosMs;

  const activeEntry =
    track.lyricEntries.find((e) => e.language === selectedLang) ??
    track.lyricEntries[0] ??
    null;

  const syncedLines = useMemo(
    () => (activeEntry ? parseSyncedLyrics(activeEntry.content) : null),
    [activeEntry]
  );

  const activeLineIdx = useMemo(
    () => (syncedLines ? findActiveLyricIndex(syncedLines, displayedPos) : -1),
    [syncedLines, displayedPos]
  );

  const activeLineRef = useRef<HTMLButtonElement | null>(null);
  useEffect(() => {
    if (activeLineIdx >= 0 && activeLineRef.current) {
      activeLineRef.current.scrollIntoView({
        behavior: "smooth",
        block: "center",
      });
    }
  }, [activeLineIdx, selectedLang, track.path]);

  const repeatTitle: Record<RepeatMode, string> = {
    off: "Repeat: Off",
    all: "Repeat: All",
    one: "Repeat: One",
  };

  const handleFindLyrics = async () => {
    if (fetchingLyrics) return;
    setFetchingLyrics(true);
    try {
      await onQuickFetchLyrics(track);
    } finally {
      setFetchingLyrics(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 bg-black/65 backdrop-blur-md flex items-center justify-center p-3 sm:p-5 md:p-6"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <motion.div
        initial={{ opacity: 0, scale: 0.96, y: 8 }}
        animate={{ opacity: 1, scale: 1, y: 0 }}
        transition={MOTION_APPEAR}
        className="relative w-full max-w-4xl h-[min(680px,92vh)] rounded-[28px] glass-popover border border-white/15 backdrop-blur-2xl flex flex-col overflow-hidden"
      >
        {/* Ambient cover-art wash */}
        {coverUrl && (
          <div className="absolute inset-0 pointer-events-none overflow-hidden">
            <img
              src={coverUrl}
              alt=""
              aria-hidden="true"
              className="w-full h-full object-cover scale-125 blur-3xl opacity-[0.22] saturate-150"
            />
            <div className="absolute inset-0 bg-gradient-to-br from-[#0c0e14]/70 via-[#0c0e14]/80 to-[#08090c]/92" />
          </div>
        )}

        {/* Header */}
        <div className="relative z-10 px-6 pt-5 pb-2 flex items-center justify-between shrink-0">
          <span className="text-[11px] font-semibold uppercase tracking-[0.22em] text-white/60 select-none">
            Now Playing
          </span>
          <button
            type="button"
            onClick={onClose}
            className="w-8 h-8 rounded-full bg-white/[0.06] hover:bg-white/[0.14] border border-white/10 text-white/70 hover:text-white flex items-center justify-center transition-colors cursor-pointer"
            title="Close (Esc)"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Body: Left Cover + Info + Controls | Right Synced Lyrics */}
        <div className="relative z-10 flex-1 min-h-0 flex flex-col md:grid md:grid-cols-[350px_1fr] gap-2 md:gap-4 px-5 pb-5 pt-2 overflow-hidden">
          {/* Left Column: Song Image, Title, Controls */}
          <div className="shrink-0 p-2 md:p-4 flex flex-col items-center justify-center gap-4 md:gap-6">
            <div className="w-full flex flex-col items-center">
              <div className="w-36 h-36 sm:w-44 sm:h-44 md:w-64 md:h-64 rounded-2xl bg-white/[0.05] border border-white/12 overflow-hidden shadow-[0_20px_48px_rgba(0,0,0,0.55)] flex items-center justify-center">
                {coverUrl ? (
                  <img
                    src={coverUrl}
                    alt={track.title}
                    className="w-full h-full object-cover"
                  />
                ) : (
                  <Music2 className="w-14 h-14 md:w-16 md:h-16 text-white/25" />
                )}
              </div>

              <div className="w-full mt-3.5 md:mt-5 text-center space-y-0.5 md:space-y-1 px-2">
                <h2
                  className="font-editorial text-lg md:text-[21px] font-bold text-white truncate"
                  title={track.title}
                >
                  {track.title}
                </h2>
                <p
                  className="text-xs md:text-sm text-white/60 truncate"
                  title={track.artist}
                >
                  {track.artist}
                </p>
                {track.album && track.album !== "Unknown Album" && (
                  <p
                    className="hidden md:block text-xs text-white/40 truncate"
                    title={track.album}
                  >
                    {track.album}
                  </p>
                )}
              </div>
            </div>

            {/* Seek bar + Controls inside Frosted Glass Capsule */}
            <div className="w-full rounded-3xl bg-white/[0.06] border border-white/12 shadow-[inset_0_1px_0_rgba(255,255,255,0.16),0_14px_34px_rgba(0,0,0,0.4)] p-3 md:p-4 space-y-2.5 md:space-y-3 text-white">
              <div className="space-y-1.5">
                <div className="group relative w-full h-5 flex items-center">
                  <div className="w-full h-1.5 rounded-full bg-white/15 overflow-hidden">
                    <div
                      className="h-full bg-white rounded-full transition-[width] duration-150"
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
                    max={Math.max(durationMs, 1)}
                    value={Math.min(displayedPos, Math.max(durationMs, 1))}
                    disabled={durationMs <= 0}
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
                    className="player-slider absolute inset-0 w-full h-full m-0"
                    aria-label="Seek track position"
                  />
                </div>
                <div className="flex items-center justify-between text-[11px] font-medium text-white/55 tabular-nums px-0.5">
                  <span>{formatDuration(displayedPos)}</span>
                  <span>{formatDuration(durationMs)}</span>
                </div>
              </div>

              <div className="flex items-center justify-center gap-2">
                <button
                  type="button"
                  onClick={onToggleShuffle}
                  className={`w-9 h-9 rounded-full flex items-center justify-center transition-colors cursor-pointer ${
                    playback.shuffle
                      ? "text-white bg-white/[0.16]"
                      : "text-white/55 hover:text-white hover:bg-white/[0.08]"
                  }`}
                  title="Shuffle"
                >
                  <Shuffle className="w-4 h-4" />
                </button>
                <button
                  type="button"
                  onClick={onPrevious}
                  className="w-9 h-9 rounded-full flex items-center justify-center text-white/80 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer"
                  title="Previous"
                >
                  <SkipBack className="w-[18px] h-[18px]" />
                </button>
                <motion.button
                  type="button"
                  whileTap={{ scale: 0.93 }}
                  transition={MOTION_PRESS}
                  onClick={onTogglePlayPause}
                  className="w-11 h-11 rounded-full bg-white hover:bg-white/92 text-[#0A0B0E] no-text-shadow flex items-center justify-center shadow-[0_6px_20px_rgba(255,255,255,0.22)] transition-colors cursor-pointer"
                  title={playback.isPlaying ? "Pause" : "Play"}
                >
                  {playback.isPlaying ? (
                    <Pause className="w-5 h-5 fill-current" />
                  ) : (
                    <Play className="w-5 h-5 fill-current ml-0.5" />
                  )}
                </motion.button>
                <button
                  type="button"
                  onClick={onNext}
                  className="w-9 h-9 rounded-full flex items-center justify-center text-white/80 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer"
                  title="Next"
                >
                  <SkipForward className="w-[18px] h-[18px]" />
                </button>
                <button
                  type="button"
                  onClick={onCycleRepeat}
                  className={`w-9 h-9 rounded-full flex items-center justify-center transition-colors cursor-pointer ${
                    playback.repeatMode !== "off"
                      ? "text-white bg-white/[0.16]"
                      : "text-white/55 hover:text-white hover:bg-white/[0.08]"
                  }`}
                  title={repeatTitle[playback.repeatMode]}
                >
                  {playback.repeatMode === "one" ? (
                    <Repeat1 className="w-4 h-4" />
                  ) : (
                    <Repeat className="w-4 h-4" />
                  )}
                </button>
                <button
                  type="button"
                  onClick={() => onToggleFavourite(track.path)}
                  className={`w-9 h-9 rounded-full flex items-center justify-center transition-colors cursor-pointer ${
                    track.isFavourite
                      ? "text-[#FF83AC] bg-[#FF83AC]/14"
                      : "text-white/55 hover:text-white hover:bg-white/[0.08]"
                  }`}
                  title={track.isFavourite ? "Remove Favourite" : "Add Favourite"}
                >
                  <Heart
                    className={`w-4 h-4 ${track.isFavourite ? "fill-[#FF83AC]" : ""}`}
                  />
                </button>
              </div>
            </div>
          </div>

          {/* Right Column: Synced Lyrics */}
          <div className="flex-1 flex flex-col min-h-[152px] overflow-hidden rounded-3xl bg-white/[0.03] border border-white/[0.07]">
            <div className="px-4 pt-3.5 pb-2 md:px-5 md:pt-4 flex items-center justify-between gap-2 shrink-0">
              <div className="flex items-center gap-1.5 overflow-x-auto scrollbar-none">
                {track.lyricEntries.length > 0 ? (
                  track.lyricEntries.map((entry) => {
                    const active = entry.language === activeEntry?.language;
                    return (
                      <button
                        key={entry.language}
                        type="button"
                        onClick={() => setSelectedLang(entry.language)}
                        className={`px-3 py-1 rounded-full text-xs transition-colors shrink-0 cursor-pointer ${
                          active
                            ? "bg-white/[0.18] text-white border border-white/20 font-semibold shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
                            : "bg-white/[0.05] border border-white/10 text-white/60 hover:text-white hover:bg-white/[0.1]"
                        }`}
                      >
                        {entry.language}
                      </button>
                    );
                  })
                ) : (
                  <span className="text-xs font-medium text-white/50">Lyrics</span>
                )}
              </div>

              <button
                type="button"
                onClick={() => onOpenLyricsStudio(track)}
                className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs bg-white/[0.07] hover:bg-white/[0.14] border border-white/12 text-white/80 hover:text-white shrink-0 transition-colors cursor-pointer"
                title="Open Side-by-Side Lyrics"
              >
                <Columns2 className="w-3.5 h-3.5" />
                <span>Side-by-Side</span>
              </button>
            </div>

            <div
              className="flex-1 min-h-0 overflow-y-auto scrollbar-none px-4 py-4 md:px-6 md:py-6"
              style={LYRICS_FADE_MASK}
            >
              {syncedLines && syncedLines.length > 0 ? (
                <div className="space-y-2 md:space-y-3.5 py-6 md:py-12">
                  {syncedLines.map((line, idx) => {
                    const isActive = idx === activeLineIdx;
                    const isPast = activeLineIdx >= 0 && idx < activeLineIdx;
                    return (
                      <button
                        key={`${line.timeMs}-${idx}`}
                        ref={isActive ? activeLineRef : undefined}
                        type="button"
                        onClick={() => onSeek(line.timeMs)}
                        className={`block w-full text-left py-0.5 transition-all duration-300 cursor-pointer origin-left ${
                          isActive
                            ? "text-[18px] leading-7 md:text-[22px] md:leading-8 font-bold text-white"
                            : isPast
                            ? "text-[14px] leading-6 md:text-[16px] md:leading-7 font-medium text-white/35 hover:text-white/70"
                            : "text-[14px] leading-6 md:text-[16px] md:leading-7 font-medium text-white/45 hover:text-white/80"
                        }`}
                      >
                        {line.text}
                      </button>
                    );
                  })}
                </div>
              ) : activeEntry && activeEntry.content.trim() ? (
                <p className="whitespace-pre-wrap text-[14px] leading-7 md:text-[15.5px] md:leading-8 text-white/80 font-editorial py-4">
                  {activeEntry.content}
                </p>
              ) : (
                <div className="h-full flex flex-col items-center justify-center text-center gap-3 py-10">
                  <Music2 className="w-9 h-9 text-white/20" />
                  <p className="text-sm text-white/50">
                    No lyrics saved for this song yet.
                  </p>
                  <button
                    type="button"
                    disabled={fetchingLyrics}
                    onClick={handleFindLyrics}
                    className="inline-flex items-center gap-2 px-4 py-2 rounded-full text-xs font-semibold bg-white/[0.16] hover:bg-white/[0.24] border border-white/20 text-white disabled:opacity-50 transition-colors cursor-pointer"
                  >
                    {fetchingLyrics ? (
                      <Loader2 className="w-3.5 h-3.5 animate-spin" />
                    ) : (
                      <Sparkles className="w-3.5 h-3.5" />
                    )}
                    <span>
                      {fetchingLyrics ? "Finding Lyrics..." : "Auto-Fetch Lyrics Online"}
                    </span>
                  </button>
                </div>
              )}
            </div>
          </div>
        </div>
      </motion.div>
    </div>
  );
};
