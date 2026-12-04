import React, { useEffect, useMemo, useRef, useState } from "react";
import { Columns2, Globe, Languages, Loader2, Music2, X } from "lucide-react";

import type { Track } from "../types/music";
import { api, getCoverUrl } from "../lib/api";
import { findActiveLyricIndex, parseSyncedLyrics } from "../lib/syncedLyrics";

interface LyricsSidebarProps {
  track: Track | null;
  isCurrentTrack?: boolean;
  onSeek?: (positionMs: number) => void;
  onOpenSideBySide: (track: Track) => void;
  onQuickFetchLyrics: (track: Track) => Promise<boolean>;
  onClose: () => void;
}

export const LyricsSidebar: React.FC<LyricsSidebarProps> = ({
  track,
  isCurrentTrack = false,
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
          <Languages className="w-4 h-4 text-teal-400 shrink-0" />
          <span className="text-xs font-semibold text-slate-100 truncate">
            Lyrics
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
            <div className="w-[212px] aspect-square mx-auto rounded-xl bg-slate-950 border border-slate-800/90 overflow-hidden flex items-center justify-center shadow-lg shadow-black/30">
              {coverUrl ? (
                <img
                  src={coverUrl}
                  alt={track.title}
                  className="w-full h-full object-cover"
                />
              ) : (
                <Music2 className="w-12 h-12 text-slate-700" />
              )}
            </div>

            <div className="text-center space-y-0.5 min-w-0">
              <h3
                className="text-sm font-semibold text-slate-100 truncate"
                title={track.title}
              >
                {track.title}
              </h3>
              <p className="text-xs text-slate-400 truncate" title={track.artist}>
                {track.artist}
              </p>
            </div>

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
          <div className="flex-1 overflow-y-auto px-4 py-4">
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
                            ? "text-[15px] font-bold text-white leading-6 bg-white/[0.06] scale-[1.01] origin-left"
                            : isPast
                              ? "text-[13px] font-medium text-slate-400/55 leading-6"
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
