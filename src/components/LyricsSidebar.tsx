import React, { useEffect, useMemo, useRef, useState } from "react";
import { AnimatePresence, motion } from "motion/react";
import {
  Columns2,
  Globe,
  Heart,
  Loader2,
  Music2,
  Pencil,
  Play,
  X,
} from "lucide-react";

import type { Track } from "../types/music";
import { api, getCoverUrl } from "../lib/api";
import { formatDuration } from "../lib/format";
import { MOTION_PRESS, MOTION_SMOOTH } from "../lib/motion";
import { findActiveLyricIndex, parseSyncedLyrics } from "../lib/syncedLyrics";

export type RightPanelTab = "queue" | "lyrics" | "details";

interface LyricsSidebarProps {
  activeTab: RightPanelTab;
  onSelectTab: (tab: RightPanelTab) => void;
  track: Track | null;
  isCurrentTrack?: boolean;
  isPlaying?: boolean;
  queueTracks: Track[];
  queueSourceLabel: string;
  onPlayQueueTrack: (track: Track) => void;
  onToggleFavourite: (path: string) => void;
  onEditTrackDetails: (paths: string[]) => void;
  onSeek?: (positionMs: number) => void;
  onOpenSideBySide: (track: Track) => void;
  onQuickFetchLyrics: (track: Track) => Promise<boolean>;
  onClose: () => void;
}

const TABS: Array<{ id: RightPanelTab; label: string }> = [
  { id: "queue", label: "Queue" },
  { id: "lyrics", label: "Lyrics" },
  { id: "details", label: "Details" },
];

export const LyricsSidebar: React.FC<LyricsSidebarProps> = ({
  activeTab,
  onSelectTab,
  track,
  isCurrentTrack = false,
  isPlaying = false,
  queueTracks,
  queueSourceLabel,
  onPlayQueueTrack,
  onToggleFavourite,
  onEditTrackDetails,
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
    if (activeTab === "lyrics" && activeLineIdx >= 0 && activeLineRef.current) {
      activeLineRef.current.scrollIntoView({
        behavior: "smooth",
        block: "center",
      });
    }
  }, [activeTab, activeLineIdx]);

  // Compute upcoming tracks in active queue (starting right after current track, or full queue)
  const upcomingQueue = useMemo(() => {
    if (queueTracks.length === 0) return [];
    if (!track) return queueTracks;
    const curIdx = queueTracks.findIndex((t) => t.path === track.path);
    if (curIdx >= 0 && curIdx + 1 < queueTracks.length) {
      return queueTracks.slice(curIdx + 1);
    }
    return queueTracks;
  }, [queueTracks, track]);

  return (
    <aside className="relative w-[320px] shrink-0 mt-0 h-[calc(100%-108px)] glass-island rounded-[20px] flex flex-col overflow-hidden select-none">
      {/* Subtle Ambient Cover-Art Tint */}
      {coverUrl && (
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 z-0 overflow-hidden"
        >
          <img
            src={coverUrl}
            alt=""
            className="w-full h-full object-cover scale-125 opacity-[0.12] blur-3xl"
          />
          <div className="absolute inset-0 bg-gradient-to-b from-black/20 via-black/45 to-black/65" />
        </div>
      )}

      {/* Top Header: Segmented Pill (Queue | Lyrics | Details) + Close Button */}
      <div className="relative z-10 h-14 px-3.5 border-b border-white/[0.08] flex items-center justify-between gap-2 shrink-0">
        <div className="inline-flex items-center p-1 rounded-full bg-white/[0.06] border border-white/10">
          {TABS.map((tab) => {
            const active = activeTab === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => onSelectTab(tab.id)}
                className={`relative px-3 py-1 rounded-full text-xs font-semibold transition-colors cursor-pointer ${
                  active ? "text-white" : "text-slate-400 hover:text-white"
                }`}
              >
                {active && (
                  <motion.span
                    layoutId="rightPanelTabPill"
                    transition={MOTION_SMOOTH}
                    className="absolute inset-0 rounded-full bg-white/[0.18] border border-white/15 shadow-[inset_0_1px_0_rgba(255,255,255,0.22)]"
                  />
                )}
                <span className="relative z-10">{tab.label}</span>
              </button>
            );
          })}
        </div>

        <motion.button
          whileTap={{ scale: 0.9 }}
          transition={MOTION_PRESS}
          type="button"
          onClick={onClose}
          className="p-1.5 rounded-full text-slate-400 hover:text-white hover:bg-white/[0.1] transition-colors cursor-pointer shrink-0"
          title="Close panel"
          aria-label="Close panel"
        >
          <X className="w-4 h-4" />
        </motion.button>
      </div>

      {/* Tab Content */}
      <div className="relative z-10 flex-1 min-h-0 flex flex-col overflow-hidden">
        <AnimatePresence mode="wait">
          {activeTab === "queue" && (
            <motion.div
              key="tab-queue"
              initial={{ opacity: 0, y: 4 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -4 }}
              transition={{ duration: 0.14 }}
              className="flex-1 flex flex-col min-h-0 overflow-hidden"
            >
              <div className="px-4 pt-3 pb-2 shrink-0 flex items-center justify-between">
                <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400 truncate">
                  {queueSourceLabel}
                </span>
                <span className="text-[11px] text-slate-500 tabular-nums shrink-0">
                  {upcomingQueue.length}
                </span>
              </div>

              <div className="flex-1 overflow-y-auto px-2 pb-4 space-y-0.5">
                {upcomingQueue.length === 0 ? (
                  <div className="h-full flex flex-col items-center justify-center p-6 text-center text-slate-400">
                    <Music2 className="w-9 h-9 text-slate-600 mb-2.5" />
                    <p className="text-xs font-medium text-slate-300">
                      Queue is empty
                    </p>
                    <p className="text-[11px] text-slate-500 mt-1">
                      Play a song or use &ldquo;Play next&rdquo; to build your queue.
                    </p>
                  </div>
                ) : (
                  upcomingQueue.map((item, idx) => {
                    const itemCover = getCoverUrl(item.coverHash);
                    const isItemPlaying = track?.path === item.path;
                    return (
                      <button
                        key={`${item.path}-${idx}`}
                        type="button"
                        onClick={() => onPlayQueueTrack(item)}
                        className={`group w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-left transition-colors cursor-pointer ${
                          isItemPlaying
                            ? "bg-white/[0.12]"
                            : "hover:bg-white/[0.07]"
                        }`}
                      >
                        <div className="relative w-10 h-10 rounded-lg bg-white/[0.06] border border-white/10 overflow-hidden shrink-0 flex items-center justify-center">
                          {itemCover ? (
                            <img
                              src={itemCover}
                              alt=""
                              loading="lazy"
                              className="w-full h-full object-cover"
                            />
                          ) : (
                            <Music2 className="w-4 h-4 text-slate-500" />
                          )}
                          <div className="absolute inset-0 bg-black/55 opacity-0 group-hover:opacity-100 flex items-center justify-center transition-opacity">
                            <Play className="w-3.5 h-3.5 text-white fill-white ml-0.5" />
                          </div>
                        </div>

                        <div className="min-w-0 flex-1">
                          <div className="text-[13px] font-semibold text-white truncate leading-tight">
                            {item.title}
                          </div>
                          <div className="text-[11px] text-slate-400 truncate leading-tight mt-0.5">
                            {item.artist}
                          </div>
                        </div>

                        <span className="text-[11px] text-slate-400 tabular-nums shrink-0">
                          {formatDuration(item.durationMs)}
                        </span>
                      </button>
                    );
                  })
                )}
              </div>
            </motion.div>
          )}

          {activeTab === "lyrics" && (
            <motion.div
              key="tab-lyrics"
              initial={{ opacity: 0, y: 4 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -4 }}
              transition={{ duration: 0.14 }}
              className="flex-1 flex flex-col min-h-0 overflow-hidden"
            >
              {track ? (
                <>
                  <div
                    className="flex-1 overflow-y-auto scrollbar-none px-4 py-6"
                    style={{
                      maskImage:
                        "linear-gradient(to bottom, transparent 0%, black 10%, black 88%, transparent 100%)",
                      WebkitMaskImage:
                        "linear-gradient(to bottom, transparent 0%, black 10%, black 88%, transparent 100%)",
                    }}
                  >
                    {activeEntry && activeEntry.content.trim().length > 0 ? (
                      syncedLines ? (
                        <div className="space-y-2.5 py-2">
                          {syncedLines.map((line, idx) => {
                            const isActive = idx === activeLineIdx;
                            const isPast = activeLineIdx >= 0 && idx < activeLineIdx;
                            return (
                              <button
                                key={`${line.timeMs}-${idx}`}
                                ref={isActive ? activeLineRef : undefined}
                                type="button"
                                onClick={() => isCurrentTrack && onSeek?.(line.timeMs)}
                                className={`block w-full text-left rounded-xl px-2.5 py-1.5 transition-all duration-200 ${
                                  isCurrentTrack
                                    ? "cursor-pointer hover:bg-white/[0.06]"
                                    : "cursor-default"
                                } ${
                                  isActive
                                    ? "text-[18px] font-bold text-white leading-7"
                                    : isPast
                                      ? "text-[15px] font-semibold text-white/35 leading-6"
                                      : "text-[15px] font-semibold text-white/55 leading-6"
                                }`}
                              >
                                {line.text || "♪"}
                              </button>
                            );
                          })}
                        </div>
                      ) : (
                        <pre className="whitespace-pre-wrap font-sans text-[15px] font-medium leading-7 text-white/85 select-text">
                          {activeEntry.content}
                        </pre>
                      )
                    ) : (
                      <div className="h-full flex flex-col items-center justify-center text-center py-8 px-3 gap-3">
                        <p className="text-xs font-medium text-slate-300">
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
                                setFetchMsg(
                                  "No match found online. Open Lyrics Studio to search manually."
                                );
                              }
                            } catch (err) {
                              setFetchMsg(
                                err instanceof Error ? err.message : String(err)
                              );
                            } finally {
                              setFetching(false);
                            }
                          }}
                          className="inline-flex items-center gap-1.5 px-4 py-2 rounded-full text-xs font-semibold bg-white text-black hover:bg-white/90 disabled:opacity-50 transition-colors cursor-pointer"
                        >
                          {fetching ? (
                            <Loader2 className="w-3.5 h-3.5 animate-spin" />
                          ) : (
                            <Globe className="w-3.5 h-3.5" />
                          )}
                          <span>
                            {fetching ? "Finding Lyrics..." : "Find Lyrics Online"}
                          </span>
                        </button>
                        {fetchMsg && (
                          <p className="text-[11px] text-amber-300/90 leading-relaxed">
                            {fetchMsg}
                          </p>
                        )}
                      </div>
                    )}
                  </div>

                  {/* Seamless Unobtrusive Lyrics Footer (No hard divider; frosted grey active pills) */}
                  <div className="px-3.5 py-2.5 flex items-center justify-between gap-2 shrink-0">
                    <div className="flex items-center gap-1.5 overflow-x-auto scrollbar-none min-w-0">
                      {entries.map((entry) => {
                        const isActive = activeEntry?.language === entry.language;
                        return (
                          <button
                            key={entry.language}
                            type="button"
                            onClick={() => setSelectedLang(entry.language)}
                            className={`px-2.5 py-1 rounded-full text-[11px] border whitespace-nowrap transition-colors cursor-pointer ${
                              isActive
                                ? "bg-white/[0.18] text-white border-white/20 font-semibold shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
                                : "bg-white/[0.05] border-white/10 text-slate-300 hover:text-white hover:bg-white/[0.09]"
                            }`}
                          >
                            {entry.language}
                          </button>
                        );
                      })}
                    </div>

                    <button
                      type="button"
                      onClick={() => onOpenSideBySide(track)}
                      className="p-1.5 rounded-full text-slate-300 hover:text-white hover:bg-white/[0.1] transition-colors cursor-pointer shrink-0"
                      title="Open Multi-Language / Translate / Romaji Studio"
                    >
                      <Columns2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </>
              ) : (
                <div className="flex-1 flex flex-col items-center justify-center p-6 text-center text-slate-400">
                  <Music2 className="w-9 h-9 text-slate-600 mb-2.5" />
                  <p className="text-xs font-medium text-slate-300">
                    No song playing
                  </p>
                  <p className="text-[11px] text-slate-500 mt-1">
                    Play a song to follow time-synced lyrics here.
                  </p>
                </div>
              )}
            </motion.div>
          )}

          {activeTab === "details" && (
            <motion.div
              key="tab-details"
              initial={{ opacity: 0, y: 4 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -4 }}
              transition={{ duration: 0.14 }}
              className="flex-1 overflow-y-auto p-4 space-y-4"
            >
              {track ? (
                <>
                  {/* Large Rounded-Square Artwork */}
                  <div className="w-full aspect-square rounded-2xl bg-white/[0.05] border border-white/10 overflow-hidden shadow-2xl shadow-black/50 flex items-center justify-center">
                    {coverUrl ? (
                      <img
                        src={coverUrl}
                        alt={track.title}
                        className="w-full h-full object-cover"
                      />
                    ) : (
                      <Music2 className="w-16 h-16 text-slate-600" />
                    )}
                  </div>

                  {/* Title + Pink Heart Favourite Toggle + Artist */}
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0 flex-1">
                      <h3
                        className="text-lg font-bold text-white leading-snug line-clamp-2"
                        title={track.title}
                      >
                        {track.title}
                      </h3>
                      <p
                        className="text-sm text-slate-400 truncate mt-0.5"
                        title={track.artist}
                      >
                        {track.artist}
                      </p>
                    </div>

                    <motion.button
                      whileTap={{ scale: 0.85 }}
                      transition={MOTION_PRESS}
                      type="button"
                      onClick={() => onToggleFavourite(track.path)}
                      className={`p-2 rounded-full transition-colors shrink-0 cursor-pointer ${
                        track.isFavourite
                          ? "text-[#FF83AC] bg-[#FF83AC]/15 hover:bg-[#FF83AC]/25"
                          : "text-slate-400 hover:text-white hover:bg-white/[0.1]"
                      }`}
                      title={
                        track.isFavourite
                          ? "Remove from Favourite"
                          : "Add to Favourite"
                      }
                    >
                      <Heart
                        className={`w-5 h-5 ${
                          track.isFavourite ? "fill-[#FF83AC]" : ""
                        }`}
                      />
                    </motion.button>
                  </div>

                  {/* Subtle Metadata Card */}
                  <div className="glass-card p-3.5 space-y-2.5 text-xs">
                    {track.album && track.album !== "Unknown Album" && (
                      <div className="flex items-center justify-between gap-3">
                        <span className="text-slate-400">Album</span>
                        <span className="text-slate-100 font-medium truncate text-right">
                          {track.album}
                        </span>
                      </div>
                    )}
                    {track.genre?.trim() && (
                      <div className="flex items-center justify-between gap-3">
                        <span className="text-slate-400">Genre</span>
                        <span className="text-slate-100 font-medium truncate text-right">
                          {track.genre}
                        </span>
                      </div>
                    )}
                    <div className="flex items-center justify-between gap-3">
                      <span className="text-slate-400">Duration</span>
                      <span className="text-slate-100 font-medium tabular-nums">
                        {formatDuration(track.durationMs)}
                      </span>
                    </div>
                    <div className="flex items-center justify-between gap-3">
                      <span className="text-slate-400">Format</span>
                      <span className="text-slate-100 font-medium uppercase">
                        {track.format || "AUDIO"}
                      </span>
                    </div>
                    <div className="flex items-center justify-between gap-3">
                      <span className="text-slate-400">Status</span>
                      <span className="text-slate-100 font-medium">
                        {isCurrentTrack
                          ? isPlaying
                            ? "Playing"
                            : "Paused"
                          : "Selected"}
                      </span>
                    </div>
                  </div>

                  <button
                    type="button"
                    onClick={() => onEditTrackDetails([track.path])}
                    className="w-full inline-flex items-center justify-center gap-2 px-4 py-2 rounded-full glass-pill text-xs font-semibold text-slate-200 hover:text-white hover:bg-white/[0.12] transition-colors cursor-pointer"
                  >
                    <Pencil className="w-3.5 h-3.5" />
                    <span>Edit metadata</span>
                  </button>
                </>
              ) : (
                <div className="h-full flex flex-col items-center justify-center p-6 text-center text-slate-400">
                  <Music2 className="w-10 h-10 text-slate-600 mb-2.5" />
                  <p className="text-xs font-medium text-slate-300">
                    No track selected
                  </p>
                  <p className="text-[11px] text-slate-500 mt-1">
                    Play a song to inspect artwork and file details here.
                  </p>
                </div>
              )}
            </motion.div>
          )}
        </AnimatePresence>
      </div>
    </aside>
  );
};
