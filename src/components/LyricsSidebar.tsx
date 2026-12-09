import React, { useEffect, useMemo, useRef, useState } from "react";
import { Columns2, Globe, Languages, Loader2, Music2, X } from "lucide-react";

import type { Track } from "../types/music";
import { api, getCoverUrl } from "../lib/api";
import { formatDuration } from "../lib/format";
import { findActiveLyricIndex, parseSyncedLyrics } from "../lib/syncedLyrics";

interface LyricsSidebarProps {
  track: Track | null;
  isCurrentTrack?: boolean;
  isPlaying?: boolean;
  isComicInk?: boolean;
  isGlacial?: boolean;
  trackNumber?: number;
  upNextTracks?: Track[];
  onPlayTrack?: (track: Track) => void;
  onSeek?: (positionMs: number) => void;
  onOpenSideBySide: (track: Track) => void;
  onQuickFetchLyrics: (track: Track) => Promise<boolean>;
  onClose: () => void;
}

export const LyricsSidebar: React.FC<LyricsSidebarProps> = ({
  track,
  isCurrentTrack = false,
  isPlaying = false,
  isComicInk = false,
  isGlacial = false,
  trackNumber,
  upNextTracks = [],
  onPlayTrack,
  onSeek,
  onOpenSideBySide,
  onQuickFetchLyrics,
  onClose,
}) => {
  const [selectedLang, setSelectedLang] = useState<string>("");
  const [fetching, setFetching] = useState(false);
  const [fetchMsg, setFetchMsg] = useState<string | null>(null);
  const [livePosMs, setLivePosMs] = useState<number>(0);

  useEffect(() => {
    let mounted = true;
    let unlisten: (() => void) | null = null;
    api
      .onPlaybackPosition((pos) => {
        if (mounted) setLivePosMs(pos.positionMs);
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
    setFetchMsg(null);
    if (!track || track.lyricEntries.length === 0) {
      setSelectedLang("");
      return;
    }
    setSelectedLang((prev) =>
      track.lyricEntries.some((e) => e.language === prev)
        ? prev
        : track.lyricEntries[0].language
    );
  }, [track?.path, track?.lyrics]);

  const coverUrl = getCoverUrl(track?.coverHash);
  const entries = track?.lyricEntries ?? [];
  const activeEntry =
    entries.find((e) => e.language === selectedLang) ?? entries[0] ?? null;

  const syncedLines = useMemo(
    () => (activeEntry ? parseSyncedLyrics(activeEntry.content) : null),
    [activeEntry]
  );

  const activeLineIdx = useMemo(() => {
    if (!syncedLines || !isCurrentTrack) return -1;
    return findActiveLyricIndex(syncedLines, livePosMs);
  }, [syncedLines, isCurrentTrack, livePosMs]);

  const activeLineRef = useRef<HTMLButtonElement | null>(null);
  useEffect(() => {
    if (activeLineIdx >= 0 && activeLineRef.current) {
      activeLineRef.current.scrollIntoView({
        behavior: "smooth",
        block: "center",
      });
    }
  }, [activeLineIdx]);

  return (
    <aside className="w-80 shrink-0 h-full bg-slate-900/75 border-l border-slate-800/80 flex flex-col">
      {/* Header */}
      <div className="h-14 px-4 border-b border-slate-800/70 flex items-center justify-between gap-2 shrink-0">
        <div className="flex items-center gap-2 min-w-0">
          {isGlacial ? (
            <span className="inline-block w-2 h-2 rotate-45 bg-[#88CCF1] shadow-[0_0_8px_rgba(136,204,241,0.7)] shrink-0" />
          ) : (
            <Languages className="w-4 h-4 text-teal-400 shrink-0" />
          )}
          <span
            className={`truncate ${
              isComicInk
                ? "comic-display text-sm text-[var(--comic-ink)]"
                : isGlacial
                ? "glacial-serif text-xs uppercase text-[#F0F4F8]"
                : "text-xs font-semibold text-slate-100"
            }`}
          >
            {isComicInk ? "NOW PLAYING" : isGlacial ? "TACTICAL QUEUE & LYRICS" : "Lyrics"}
          </span>
        </div>

        <div className="flex items-center gap-1 shrink-0">
          {track && entries.length >= 2 && (
            <button
              type="button"
              onClick={() => onOpenSideBySide(track)}
              className="inline-flex items-center gap-1 px-2 py-1 rounded text-[11px] font-medium text-teal-400 hover:bg-teal-500/15 transition-colors cursor-pointer"
              title="Open side-by-side multi-language view"
            >
              <Columns2 className="w-3.5 h-3.5" />
              <span>Side by Side</span>
            </button>
          )}
          <button
            type="button"
            onClick={onClose}
            className="p-1 rounded text-slate-500 hover:text-slate-200 hover:bg-slate-800 transition-colors cursor-pointer"
            title="Hide lyrics panel"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Body: Song Image -> Song Title -> Read-only Lyrics */}
      {track ? (
        <div className="flex-1 min-h-0 flex flex-col overflow-hidden">
          {/* Top Song Image + Title */}
          <div className="p-4 pb-3 border-b border-slate-800/60 shrink-0 space-y-3">
            {isGlacial ? (
              <div className="glacial-album-frame w-[188px] aspect-square mx-auto">
                <div className="glacial-album-inner flex items-center justify-center bg-[#0E1726]">
                  {coverUrl ? (
                    <img
                      src={coverUrl}
                      alt={track.title}
                      className="w-full h-full object-cover"
                    />
                  ) : (
                    <Music2 className="w-12 h-12 text-[#8FA3BF]/60" />
                  )}
                </div>
              </div>
            ) : (
              <div
                className={`relative w-[212px] aspect-square mx-auto overflow-hidden flex items-center justify-center ${
                  isComicInk
                    ? "rounded-[18px] comic-art-frame"
                    : "rounded-xl bg-slate-950 border border-slate-800/90 shadow-lg shadow-black/30"
                }`}
              >
                {coverUrl ? (
                  <img
                    src={coverUrl}
                    alt={track.title}
                    className="w-full h-full object-cover"
                  />
                ) : (
                  <Music2 className="w-12 h-12 text-slate-700" />
                )}
                {isComicInk && (
                  <span className="absolute bottom-2 right-2 px-2.5 py-0.5 text-[10px] font-extrabold tracking-wider uppercase comic-pill">
                    TRACK #{String(trackNumber ?? 1).padStart(2, "0")}
                  </span>
                )}
              </div>
            )}

            <div className="text-center space-y-0.5 min-w-0">
              <h3
                className={`truncate ${
                  isComicInk
                    ? "comic-display text-lg text-[var(--comic-ink)] leading-tight"
                    : isGlacial
                    ? "glacial-serif text-[15px] text-[#F0F4F8]"
                    : "text-sm font-semibold text-slate-100"
                }`}
                title={track.title}
              >
                {track.title}
              </h3>
              <p
                className={`truncate ${
                  isComicInk
                    ? "text-[11px] font-semibold uppercase tracking-wide text-[var(--comic-ink-muted)]"
                    : isGlacial
                    ? "text-[11.5px] text-[#8FA3BF]"
                    : "text-xs text-slate-400"
                }`}
                title={track.artist}
              >
                {track.artist}
              </p>
            </div>

            {/* Glacial Cadence Numbered UP NEXT Queue */}
            {isGlacial && upNextTracks.length > 0 && (
              <div className="pt-1.5 border-t border-[#A5D8FF]/20 space-y-1.5">
                <div className="glacial-label flex items-center gap-1.5">
                  <span className="inline-block w-1.5 h-1.5 rotate-45 bg-[#88CCF1]" />
                  <span>UP NEXT</span>
                </div>
                <div className="space-y-1">
                  {upNextTracks.slice(0, 3).map((t, i) => (
                    <button
                      key={t.path}
                      type="button"
                      onClick={() => onPlayTrack?.(t)}
                      className="w-full flex items-center justify-between gap-2 text-left text-[11.5px] px-1.5 py-1 rounded hover:bg-[#88CCF1]/10 transition-colors cursor-pointer"
                    >
                      <span className="truncate text-[#E2ECF5]">
                        <span className="text-[#88CCF1] font-semibold mr-1.5">{i + 1}.</span>
                        {t.title}
                      </span>
                      <span className="text-[11px] text-[#8FA3BF] tabular-nums shrink-0">
                        ({formatDuration(t.durationMs)})
                      </span>
                    </button>
                  ))}
                </div>
              </div>
            )}

            {/* Comic Ink 5-Bar Vertical Pill Equalizer Card */}
            {isComicInk && (
              <div className="comic-card rounded-2xl px-3 py-2 flex items-center justify-between gap-2">
                <div className="min-w-0">
                  <div className="comic-display text-[11px] leading-none text-[var(--comic-ink)]">
                    EQ: COMIC PUNCH
                  </div>
                  <div className="text-[10px] font-semibold text-[var(--comic-ink-muted)] truncate mt-0.5">
                    {track.genre?.trim() || "AUDIO"}
                  </div>
                </div>
                <div className="flex items-end gap-1.5 h-8 shrink-0">
                  {[
                    { cls: "comic-eq-1", h: "42%" },
                    { cls: "comic-eq-2", h: "76%" },
                    { cls: "comic-eq-3", h: "56%" },
                    { cls: "comic-eq-4", h: "82%" },
                    { cls: "comic-eq-5", h: "48%" },
                  ].map((bar, i) => (
                    <div
                      key={i}
                      className="w-2.5 h-full rounded-full border-[2px] border-[var(--comic-ink)] bg-[var(--comic-track-bg)] flex items-end overflow-hidden p-[1px]"
                    >
                      <div
                        className={`w-full rounded-full bg-[var(--comic-ink)] ${
                          isCurrentTrack && isPlaying ? bar.cls : ""
                        }`}
                        style={{ height: isCurrentTrack && isPlaying ? undefined : bar.h }}
                      />
                    </div>
                  ))}
                </div>
              </div>
            )}

            {/* Language Selector Pills (Read-Only Switcher) */}
            {entries.length > 1 && (
              <div className="flex flex-wrap items-center justify-center gap-1 pt-0.5">
                {entries.map((entry) => {
                  const isActive = activeEntry?.language === entry.language;
                  return (
                    <button
                      key={entry.language}
                      type="button"
                      onClick={() => setSelectedLang(entry.language)}
                      className={`px-2.5 py-0.5 rounded-full text-[11px] border transition-colors cursor-pointer ${
                        isActive
                          ? "bg-teal-500/15 border-teal-500/40 text-teal-300 font-medium"
                          : "bg-slate-950 border-slate-800 text-slate-400 hover:text-slate-200"
                      }`}
                    >
                      {entry.language}
                    </button>
                  );
                })}
              </div>
            )}
          </div>

          {/* Read-Only Lyrics Scroll Area */}
          <div
            className={`flex-1 overflow-y-auto ${
              isGlacial ? "m-3 p-3.5 rounded-lg glacial-card" : "px-4 py-4"
            }`}
          >
            {isGlacial && (
              <div className="glacial-label mb-2 flex items-center gap-1.5">
                <span className="inline-block w-1.5 h-1.5 rotate-45 bg-[#C8B282]" />
                <span>LYRICS</span>
              </div>
            )}
            {activeEntry && activeEntry.content.trim().length > 0 ? (
              syncedLines ? (
                <div className="space-y-2 py-2">
                  {syncedLines.map((line, idx) => {
                    const isActive = idx === activeLineIdx;
                    const isPast = activeLineIdx >= 0 && idx < activeLineIdx;
                    return (
                      <button
                        key={`${line.timeMs}-${idx}`}
                        ref={isActive ? activeLineRef : undefined}
                        type="button"
                        onClick={() => isCurrentTrack && onSeek?.(line.timeMs)}
                        className={`block w-full text-left rounded-lg px-2 py-1 transition-all duration-300 ${
                          isCurrentTrack ? "cursor-pointer hover:bg-white/[0.05]" : "cursor-default"
                        } ${
                          isActive
                            ? isComicInk
                              ? "text-[14px] font-extrabold leading-6 bg-[var(--comic-inv-bg)] text-[var(--comic-inv-fg)] border-2 border-[var(--comic-ink)]"
                              : "text-[15px] font-bold text-white leading-6 bg-white/[0.06] scale-[1.01] origin-left"
                            : isPast
                              ? isComicInk
                                ? "text-[12.5px] font-medium text-[var(--comic-ink-muted)] opacity-60 leading-6"
                                : "text-[13px] font-medium text-slate-400/55 leading-6"
                              : isComicInk
                                ? "text-[12.5px] font-semibold text-[var(--comic-ink)] leading-6"
                                : "text-[13px] font-medium text-slate-300/80 leading-6"
                        }`}
                      >
                        {line.text || "♪"}
                      </button>
                    );
                  })}
                </div>
              ) : (
                <pre className="whitespace-pre-wrap font-sans text-[13px] leading-7 text-slate-200 select-text">
                  {activeEntry.content}
                </pre>
              )
            ) : (
              <div className="h-full flex flex-col items-center justify-center text-center py-8 px-3 gap-2.5">
                <p className="text-xs font-medium text-slate-400">
                  No lyrics available
                </p>
                <button
                  type="button"
                  disabled={fetching}
                  onClick={async () => {
                    setFetching(true);
                    setFetchMsg(null);
                    try {
                      const found = await onQuickFetchLyrics(track);
                      if (!found) {
                        setFetchMsg("No match found online. Right-click → Edit Music Details to search manually.");
                      }
                    } catch (err) {
                      setFetchMsg(err instanceof Error ? err.message : String(err));
                    } finally {
                      setFetching(false);
                    }
                  }}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-xs font-medium bg-teal-500/15 hover:bg-teal-500/25 text-teal-300 border border-teal-500/40 disabled:opacity-50 transition-colors cursor-pointer"
                >
                  {fetching ? (
                    <Loader2 className="w-3.5 h-3.5 animate-spin" />
                  ) : (
                    <Globe className="w-3.5 h-3.5" />
                  )}
                  <span>{fetching ? "Finding Lyrics..." : "Find Lyrics Online"}</span>
                </button>
                {fetchMsg && (
                  <p className="text-[11px] text-amber-300/90 leading-relaxed">
                    {fetchMsg}
                  </p>
                )}
              </div>
            )}
          </div>
        </div>
      ) : (
        <div className="flex-1 flex flex-col items-center justify-center p-6 text-center text-slate-500">
          <Music2 className="w-10 h-10 text-slate-700 mb-3" />
          <p className="text-xs font-medium text-slate-400">No track selected</p>
          <p className="text-[11px] text-slate-500 mt-1">
            Play or select a song to view its cover art and lyrics here.
          </p>
        </div>
      )}
    </aside>
  );
};
