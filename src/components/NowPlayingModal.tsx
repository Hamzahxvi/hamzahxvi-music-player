import React, { useEffect, useMemo, useRef, useState } from "react";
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
      className="fixed inset-0 z-50 bg-black/80 backdrop-blur-md flex items-center justify-center p-3 sm:p-5 md:p-6"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="animate-pop-in w-full max-w-4xl h-[min(680px,92vh)] rounded-2xl bg-[#101218] border border-slate-800 shadow-2xl shadow-black/80 flex flex-col overflow-hidden">
        {/* Header */}
        <div className="px-5 py-3 md:px-6 md:py-4 border-b border-slate-800 flex items-center justify-between shrink-0">
          <div className="flex items-center gap-2.5">
            <span className="text-[10px] font-semibold uppercase tracking-[0.2em] text-teal-400">
              Now Playing
            </span>
            {track.genre && (
              <span className="px-2 py-0.5 rounded-full text-[10px] bg-slate-950 border border-slate-800 text-slate-300">
                {track.genre}
              </span>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors cursor-pointer"
            title="Close (Esc)"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Body: Left Cover + Info + Controls | Right Lyrics Beside Image (or 3-line visible pane on narrow/side-by-side screens) */}
        <div className="flex-1 min-h-0 flex flex-col md:grid md:grid-cols-[340px_1fr] divide-y md:divide-y-0 md:divide-x divide-slate-800 overflow-hidden">
          {/* Left / Top Column: Song Image, Title, Controls (cleanly centered) */}
          <div className="shrink-0 p-4 md:p-6 flex flex-col items-center justify-center gap-4 md:gap-6 bg-slate-950/40">
            <div className="w-full flex flex-col items-center">
              <div className="w-36 h-36 sm:w-44 sm:h-44 md:w-64 md:h-64 rounded-2xl bg-slate-950 border border-slate-800 overflow-hidden shadow-2xl shadow-black/60 flex items-center justify-center">
                {coverUrl ? (
                  <img
                    src={coverUrl}
                    alt={track.title}
                    className="w-full h-full object-cover"
                  />
                ) : (
                  <Music2 className="w-14 h-14 md:w-16 md:h-16 text-slate-600" />
                )}
              </div>

              <div className="w-full mt-3 md:mt-5 text-center space-y-0.5 md:space-y-1">
                <h2
                  className="font-editorial text-lg md:text-xl font-semibold text-slate-100 truncate"
                  title={track.title}
                >
                  {track.title}
                </h2>
                <p className="text-xs md:text-sm text-slate-300 truncate" title={track.artist}>
                  {track.artist}
                </p>
                {track.album && track.album !== "Unknown Album" && (
                  <p className="hidden md:block text-xs text-slate-500 truncate" title={track.album}>
                    {track.album}
                  </p>
                )}
              </div>
            </div>

            {/* Seek bar + Controls inside Dark Rounded Container */}
            <div className="w-full rounded-2xl bg-[#0A0C10]/88 backdrop-blur-xl border border-white/12 p-2.5 md:p-3.5 shadow-xl shadow-black/50 space-y-2 md:space-y-3 text-white">
              <div className="space-y-1.5">
                <div className="group relative w-full h-5 flex items-center">
                  <div className="w-full h-1.5 group-hover:h-2 transition-all duration-150 rounded-full bg-white/18 overflow-hidden">
                    <div
                      className="h-full bg-[#EDE2CF] rounded-full transition-[width] duration-150"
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
                <div className="flex items-center justify-between text-[11px] font-medium text-white/75 tabular-nums px-1">
                  <span>{formatDuration(displayedPos)}</span>
                  <span>{formatDuration(durationMs)}</span>
                </div>
              </div>

              <div className="flex items-center justify-center gap-2.5">
                <button
                  type="button"
                  onClick={onToggleShuffle}
                  className={`p-2 rounded-xl transition-colors cursor-pointer ${
                    playback.shuffle
                      ? "text-[#EDE2CF] bg-white/14"
                      : "text-white/60 hover:text-white hover:bg-white/10"
                  }`}
                  title="Shuffle"
                >
                  <Shuffle className="w-4 h-4" />
                </button>
                <button
                  type="button"
                  onClick={onPrevious}
                  className="p-2 rounded-xl text-white/85 hover:text-white hover:bg-white/10 transition-colors cursor-pointer"
                  title="Previous"
                >
                  <SkipBack className="w-5 h-5" />
                </button>
                <button
                  type="button"
                  onClick={onTogglePlayPause}
                  className="w-11 h-11 rounded-full bg-[#EDE2CF] hover:bg-white text-[#0A0C10] no-text-shadow flex items-center justify-center shadow-lg transition-all active:scale-95 cursor-pointer"
                  title={playback.isPlaying ? "Pause" : "Play"}
                >
                  {playback.isPlaying ? (
                    <Pause className="w-5 h-5 fill-current" />
                  ) : (
                    <Play className="w-5 h-5 fill-current ml-0.5" />
                  )}
                </button>
                <button
                  type="button"
                  onClick={onNext}
                  className="p-2 rounded-xl text-white/85 hover:text-white hover:bg-white/10 transition-colors cursor-pointer"
                  title="Next"
                >
                  <SkipForward className="w-5 h-5" />
                </button>
                <button
                  type="button"
                  onClick={onCycleRepeat}
                  className={`p-2 rounded-xl transition-colors cursor-pointer ${
                    playback.repeatMode !== "off"
                      ? "text-[#EDE2CF] bg-white/14"
                      : "text-white/60 hover:text-white hover:bg-white/10"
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
                  className={`p-2 rounded-xl transition-colors cursor-pointer ${
                    track.isFavourite
                      ? "text-[#EDE2CF] bg-white/14"
                      : "text-white/60 hover:text-white hover:bg-white/10"
                  }`}
                  title={track.isFavourite ? "Remove Favourite" : "Add Favourite"}
                >
                  <Heart
                    className={`w-4 h-4 ${track.isFavourite ? "fill-[#EDE2CF]" : ""}`}
                  />
                </button>
              </div>
            </div>
          </div>

          {/* Right / Bottom Column: Lyrics (guaranteed 3+ lines visible even on narrow side-by-side screens) */}
          <div className="flex-1 flex flex-col min-h-[152px] overflow-hidden">
            <div className="px-4 py-2 md:px-5 md:py-3 border-b border-slate-800 flex items-center justify-between gap-2 shrink-0">
              <div className="flex items-center gap-1.5 overflow-x-auto">
                {track.lyricEntries.length > 0 ? (
                  track.lyricEntries.map((entry) => {
                    const active = entry.language === activeEntry?.language;
                    return (
                      <button
                        key={entry.language}
                        type="button"
                        onClick={() => setSelectedLang(entry.language)}
                        className={`px-2.5 py-1 rounded-full text-xs transition-colors shrink-0 cursor-pointer ${
                          active
                            ? "bg-teal-500 text-slate-950 font-semibold"
                            : "bg-slate-950 border border-slate-800 text-slate-300 hover:border-slate-700"
                        }`}
                      >
                        {entry.language}
                      </button>
                    );
                  })
                ) : (
                  <span className="text-xs font-medium text-slate-400">Lyrics</span>
                )}
              </div>

              <button
                type="button"
                onClick={() => onOpenLyricsStudio(track)}
                className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-md text-xs bg-slate-950 hover:bg-slate-800 border border-slate-800 text-slate-300 hover:text-teal-300 shrink-0 transition-colors cursor-pointer"
                title="Open Side-by-Side Lyrics Studio"
              >
                <Columns2 className="w-3.5 h-3.5" />
                <span>Side-by-Side</span>
              </button>
            </div>

            <div className="flex-1 min-h-0 overflow-y-auto px-4 py-2.5 md:px-6 md:py-5">
              {syncedLines && syncedLines.length > 0 ? (
                <div className="space-y-1.5 md:space-y-3 py-1 md:py-8">
                  <div className="hidden md:inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[10px] font-bold uppercase tracking-wider bg-teal-500/15 text-teal-300 border border-teal-500/30 mb-2">
                    Time-Synced Lyrics · Click any line to jump
                  </div>
                  {syncedLines.map((line, idx) => {
                    const isActive = idx === activeLineIdx;
                    const isPast = activeLineIdx >= 0 && idx < activeLineIdx;
                    return (
                      <button
                        key={`${line.timeMs}-${idx}`}
                        ref={isActive ? activeLineRef : undefined}
                        type="button"
                        onClick={() => onSeek(line.timeMs)}
                        className={`block w-full text-left rounded-xl px-3 py-1 md:py-1.5 transition-all duration-300 cursor-pointer ${
                          isActive
                            ? "text-[16px] leading-6 md:text-[20px] md:leading-8 font-bold text-white bg-white/[0.08] scale-[1.01] origin-left"
                            : isPast
                            ? "text-[13.5px] leading-5 md:text-[15px] md:leading-7 font-medium text-white/45 hover:text-white/75"
                            : "text-[13.5px] leading-5 md:text-[15px] md:leading-7 font-medium text-white/65 hover:text-white/90"
                        }`}
                      >
                        {line.text}
                      </button>
                    );
                  })}
                </div>
              ) : activeEntry && activeEntry.content.trim() ? (
                <p className="whitespace-pre-wrap text-[14px] leading-7 md:text-[15px] md:leading-8 text-slate-200 font-editorial">
                  {activeEntry.content}
                </p>
              ) : (
                <div className="h-full flex flex-col items-center justify-center text-center gap-3 py-10">
                  <Music2 className="w-9 h-9 text-slate-700" />
                  <p className="text-sm text-slate-400">
                    No lyrics saved for this song yet.
                  </p>
                  <button
                    type="button"
                    disabled={fetchingLyrics}
                    onClick={handleFindLyrics}
                    className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-xs font-semibold bg-teal-500 hover:bg-teal-400 text-slate-950 disabled:opacity-60 transition-colors cursor-pointer"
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
      </div>
    </div>
  );
};
