import React, { useEffect, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Check, Copy, Download, Music2, Play, Share2, X } from "lucide-react";

import type { Track } from "../types/music";
import { getCoverUrl } from "../lib/api";
import {
  computeListeningSummary,
  formatListeningTime,
  formatListensCount,
  RECAP_SHARE_CAPTION,
  type AnalyticsPeriod,
  type ListeningLogEntry,
} from "../lib/analytics";
import {
  RECAP_CARD_OPTIONS,
  renderRecapCardBlob,
  type RecapCardKind,
} from "../lib/recapPoster";
import { PITCH_NOIR_SPECTRUM_PALETTE } from "../lib/theme";

interface HomeViewProps {
  tracks: Track[];
  listeningLog: ListeningLogEntry[];
  currentPlayingPath: string | null;
  onPlayTrack: (track: Track, queue: Track[]) => void;
}

const SPARKLINE_NODE_COLORS = [
  "#6B2737", // Maroon
  "#263B59", // Navy Blue
  "#2F5947", // Dark Green
  "#9E9173", // Khaki
  "#D6C7AE", // Beige
  "#C4C4BE", // Light Grey
  "#F5F5F2", // White
];

function buildSmoothSvgPath(points: Array<{ x: number; y: number }>): string {
  if (points.length === 0) return "";
  if (points.length === 1) return `M ${points[0].x} ${points[0].y}`;
  let d = `M ${points[0].x.toFixed(1)} ${points[0].y.toFixed(1)}`;
  for (let i = 0; i < points.length - 1; i++) {
    const p0 = points[Math.max(0, i - 1)];
    const p1 = points[i];
    const p2 = points[i + 1];
    const p3 = points[Math.min(points.length - 1, i + 2)];
    const cp1x = p1.x + (p2.x - p0.x) / 6;
    const cp1y = p1.y + (p2.y - p0.y) / 6;
    const cp2x = p2.x - (p3.x - p1.x) / 6;
    const cp2y = p2.y - (p3.y - p1.y) / 6;
    d += ` C ${cp1x.toFixed(1)} ${cp1y.toFixed(1)}, ${cp2x.toFixed(1)} ${cp2y.toFixed(1)}, ${p2.x.toFixed(1)} ${p2.y.toFixed(1)}`;
  }
  return d;
}

export const HomeView: React.FC<HomeViewProps> = ({
  tracks,
  listeningLog,
  currentPlayingPath,
  onPlayTrack,
}) => {
  const [period, setPeriod] = useState<AnalyticsPeriod>("week");
  const [shareModalOpen, setShareModalOpen] = useState(false);
  const [selectedCard, setSelectedCard] = useState<RecapCardKind>("summary");
  const [sharePreviewUrl, setSharePreviewUrl] = useState<string | null>(null);
  const [shareBlob, setShareBlob] = useState<Blob | null>(null);
  const [copiedNotice, setCopiedNotice] = useState(false);
  const [copiedCaption, setCopiedCaption] = useState(false);
  const [rendering, setRendering] = useState(false);
  const chartContainerRef = useRef<HTMLDivElement | null>(null);
  const [chartW, setChartW] = useState(540);

  useEffect(() => {
    const el = chartContainerRef.current;
    if (!el) return;
    const updateWidth = () => {
      const w = Math.round(el.clientWidth);
      if (w > 120) setChartW(w);
    };
    updateWidth();
    if (typeof ResizeObserver !== "undefined") {
      const ro = new ResizeObserver(updateWidth);
      ro.observe(el);
      return () => ro.disconnect();
    }
    window.addEventListener("resize", updateWidth);
    return () => window.removeEventListener("resize", updateWidth);
  }, []);

  const summary = useMemo(
    () => computeListeningSummary(listeningLog, tracks, period),
    [listeningLog, tracks, period]
  );

  const chartH = 136;
  const padX = 28;
  const topPad = 24;
  const bottomPad = 14;
  const maxVal = Math.max(10, ...summary.buckets.map((b) => b.minutes));

  const points = summary.buckets.map((b, i) => {
    const x =
      padX + (i / Math.max(1, summary.buckets.length - 1)) * (chartW - padX * 2);
    const ratio = b.minutes / maxVal;
    const y = topPad + (1 - ratio) * (chartH - topPad - bottomPad);
    return { x, y, minutes: b.minutes, label: b.label };
  });

  const linePath = buildSmoothSvgPath(points);
  const areaPath =
    points.length > 0
      ? `${linePath} L ${points[points.length - 1].x.toFixed(1)} ${chartH} L ${points[0].x.toFixed(1)} ${chartH} Z`
      : "";

  const displayTracks =
    summary.topTracks.length > 0
      ? summary.topTracks
      : tracks.slice(0, 4).map((t) => ({
          track: t,
          minutes: 0,
          seconds: 0,
          plays: 0,
        }));

  const primaryTrack = displayTracks[0] ?? null;
  const secondaryTracks = displayTracks.slice(1, 4);
  const extraTracks = displayTracks.slice(4);

  const renderCardPreview = async (kind: RecapCardKind) => {
    setSelectedCard(kind);
    setRendering(true);
    setCopiedNotice(false);
    try {
      const blob = await renderRecapCardBlob(kind, summary, displayTracks, period);
      if (sharePreviewUrl) URL.revokeObjectURL(sharePreviewUrl);
      setShareBlob(blob);
      setSharePreviewUrl(URL.createObjectURL(blob));
    } catch (err) {
      console.error(err);
    } finally {
      setRendering(false);
    }
  };

  const handleOpenShareRecap = () => {
    setShareModalOpen(true);
    void renderCardPreview(selectedCard);
  };

  const handleCopyRecap = async () => {
    if (!shareBlob) return;
    try {
      await navigator.clipboard.write([
        new ClipboardItem({ "image/png": shareBlob }),
      ]);
      setCopiedNotice(true);
      window.setTimeout(() => setCopiedNotice(false), 2500);
    } catch {
      handleDownloadRecap();
    }
  };

  const handleCopyCaption = async () => {
    try {
      await navigator.clipboard.writeText(RECAP_SHARE_CAPTION);
      setCopiedCaption(true);
      window.setTimeout(() => setCopiedCaption(false), 2500);
    } catch {
      // ignore
    }
  };

  const handleDownloadRecap = () => {
    if (!sharePreviewUrl) return;
    const a = document.createElement("a");
    a.href = sharePreviewUrl;
    a.download = `hamzahxvi-recap-${selectedCard}-${period}.png`;
    a.click();
  };

  return (
    <div className="animate-fade-slide flex-1 overflow-y-auto px-6 py-5 space-y-6 bg-slate-950">
      {/* Recap Header + Share Recap Button */}
      <div className="flex items-center justify-between gap-4">
        <div>
          <p className="text-[10px] font-semibold uppercase tracking-[0.2em] text-teal-400">
            {period === "week" ? "Weekly Recap" : "Monthly Recap"}
          </p>
          <h1 className="font-editorial text-2xl font-normal text-slate-100 mt-0.5">
            Listening Recap
          </h1>
        </div>

        <button
          type="button"
          onClick={handleOpenShareRecap}
          className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-slate-900 border border-teal-400/50 hover:border-teal-400 text-xs font-medium text-slate-100 transition-all hover:scale-[1.03] active:scale-95 cursor-pointer"
        >
          <Share2 className="w-3.5 h-3.5 text-teal-400" />
          <span>Share Recap</span>
        </button>
      </div>

      {/* Deep Obsidian Elevated Analytics Card */}
      <div className="rounded-2xl bg-slate-900 border border-slate-800 overflow-hidden shadow-2xl shadow-black/40">
        <div className="p-5 pb-4 space-y-4">
          <div className="flex items-start justify-between gap-4">
            <div>
              <p className="font-editorial text-sm text-slate-400">
                Time Listened
              </p>
              <div className="flex items-baseline gap-3 mt-1">
                <span className="text-4xl font-semibold tracking-tight text-slate-100 tabular-nums">
                  {formatListeningTime(summary.totalMinutes)}
                </span>
              </div>
              <p className="text-[11px] text-slate-500 mt-1">
                {period === "week"
                  ? "Based on weekly trends"
                  : "Based on 28-day monthly trends"}
              </p>
            </div>

            <div className="inline-flex items-center p-1 rounded-full bg-slate-950 border border-slate-800 text-xs">
              <button
                type="button"
                onClick={() => setPeriod("week")}
                className={`px-3.5 py-1 rounded-full font-medium transition-colors cursor-pointer ${
                  period === "week"
                    ? "bg-[#D6C7AE] text-[#111110]"
                    : "text-slate-400 hover:text-slate-200"
                }`}
              >
                Week
              </button>
              <button
                type="button"
                onClick={() => setPeriod("month")}
                className={`px-3.5 py-1 rounded-full font-medium transition-colors cursor-pointer ${
                  period === "month"
                    ? "bg-[#D6C7AE] text-[#111110]"
                    : "text-slate-400 hover:text-slate-200"
                }`}
              >
                Month
              </button>
            </div>
          </div>

          <div ref={chartContainerRef} className="w-full pt-1">
            <svg
              viewBox={`0 0 ${chartW} ${chartH + 24}`}
              width={chartW}
              height={chartH + 24}
              className="w-full h-40 overflow-visible block"
            >
              <defs>
                <linearGradient id="om-line-grad" x1="0%" y1="0%" x2="100%" y2="0%">
                  <stop offset="0%" stopColor="#6B2737" />
                  <stop offset="18%" stopColor="#263B59" />
                  <stop offset="36%" stopColor="#2F5947" />
                  <stop offset="55%" stopColor="#9E9173" />
                  <stop offset="72%" stopColor="#D6C7AE" />
                  <stop offset="88%" stopColor="#C4C4BE" />
                  <stop offset="100%" stopColor="#F5F5F2" />
                </linearGradient>
                <linearGradient id="om-area-grad" x1="0%" y1="0%" x2="0%" y2="100%">
                  <stop offset="0%" stopColor="#D6C7AE" stopOpacity="0.24" />
                  <stop offset="100%" stopColor="#D6C7AE" stopOpacity="0.0" />
                </linearGradient>
              </defs>

              {areaPath && <path d={areaPath} fill="url(#om-area-grad)" />}
              {linePath && (
                <path
                  d={linePath}
                  fill="none"
                  stroke="url(#om-line-grad)"
                  strokeWidth="2.4"
                  strokeLinecap="round"
                />
              )}

              {points.map((pt, idx) => {
                const isPeak = idx === summary.peakIndex && pt.minutes > 0;
                const nodeColor =
                  SPARKLINE_NODE_COLORS[idx % SPARKLINE_NODE_COLORS.length];
                return (
                  <g key={`${pt.label}-${idx}`}>
                    {isPeak && (
                      <text
                        x={pt.x}
                        y={pt.y - 12}
                        textAnchor="middle"
                        fill="#D6C7AE"
                        fontSize="11"
                        fontWeight="600"
                      >
                        {pt.minutes}m
                      </text>
                    )}
                    <circle
                      cx={pt.x}
                      cy={pt.y}
                      r={isPeak ? 6 : 4.8}
                      fill={nodeColor}
                      stroke="#0a0a0a"
                      strokeWidth="2"
                    />
                    <text
                      x={pt.x}
                      y={chartH + 16}
                      textAnchor="middle"
                      fill="#7f7c73"
                      fontSize="11"
                    >
                      {pt.label}
                    </text>
                  </g>
                );
              })}
            </svg>
          </div>
        </div>

        <div className="h-2.5 w-full grid grid-cols-7">
          {PITCH_NOIR_SPECTRUM_PALETTE.map((seg) => (
            <div key={seg.name} style={{ backgroundColor: seg.hex }} title={seg.name} />
          ))}
        </div>
      </div>

      {/* Most Listened Tracks — #1 Primary Bigger Hero + #2-#4 Three Smaller Secondary Cards */}
      <div className="space-y-3.5 pb-4">
        <div className="flex items-baseline justify-between">
          <h2 className="font-editorial text-xl font-semibold text-slate-100">
            Most Listened Tracks
          </h2>
          <span className="text-xs text-slate-400">
            {summary.topTracks.length > 0
              ? period === "week"
                ? "Top played this week"
                : "Top played this month"
              : "Start playing songs to build your recap"}
          </span>
        </div>

        {!primaryTrack ? (
          <div className="rounded-xl bg-slate-900 border border-slate-800 p-8 text-center">
            <Music2 className="w-8 h-8 text-slate-600 mx-auto mb-2" />
            <p className="text-xs text-slate-400">
              Add a music folder or download MP3s to see your most listened tracks.
            </p>
          </div>
        ) : (
          <div className="space-y-3">
            <div className="grid grid-cols-1 lg:grid-cols-[1.25fr_1fr] gap-3.5 items-stretch">
              {/* #1 Primary Bigger Spotlight Card */}
              {(() => {
                const isPlaying = currentPlayingPath === primaryTrack.track.path;
                const coverUrl = getCoverUrl(primaryTrack.track.coverHash);
                return (
                  <div
                    onClick={() =>
                      onPlayTrack(
                        primaryTrack.track,
                        displayTracks.map((d) => d.track)
                      )
                    }
                    className={`group flex flex-col sm:flex-row items-center gap-5 p-5 rounded-2xl bg-slate-900 border transition-all cursor-pointer hover:bg-slate-800/55 shadow-lg shadow-black/25 ${
                      isPlaying ? "border-teal-400" : "border-teal-400/40"
                    }`}
                  >
                    <div className="w-44 h-44 sm:w-48 sm:h-48 rounded-2xl bg-slate-950 border border-slate-700/70 overflow-hidden shrink-0 flex items-center justify-center shadow-xl shadow-black/45">
                      {coverUrl ? (
                        <img src={coverUrl} alt="" className="w-full h-full object-cover" />
                      ) : (
                        <Music2 className="w-12 h-12 text-slate-600" />
                      )}
                    </div>
                    <div className="min-w-0 flex-1 flex flex-col justify-between self-stretch py-1 text-center sm:text-left">
                      <div className="space-y-1.5">
                        <span className="inline-block px-2.5 py-0.5 rounded-full text-[10px] font-bold uppercase tracking-[0.14em] bg-teal-500 text-slate-950 no-text-shadow">
                          #01 · Top Track
                        </span>
                        <p
                          className={`text-2xl font-bold leading-snug line-clamp-2 ${
                            isPlaying ? "text-teal-300" : "text-slate-100"
                          }`}
                          title={primaryTrack.track.title}
                        >
                          {primaryTrack.track.title}
                        </p>
                        <p className="text-sm font-medium text-slate-300 truncate">
                          {primaryTrack.track.artist}
                        </p>
                        {primaryTrack.track.album &&
                          primaryTrack.track.album !== "Unknown Album" && (
                            <p className="text-xs text-slate-400 truncate">
                              {primaryTrack.track.album}
                            </p>
                          )}
                      </div>

                      <div className="mt-4 flex items-center justify-center sm:justify-between gap-3">
                        {primaryTrack.plays > 0 ? (
                          <span className="text-xs font-semibold text-teal-300 tabular-nums">
                            {formatListensCount(primaryTrack.plays)}
                          </span>
                        ) : (
                          <span className="text-xs text-slate-400">Ready to play</span>
                        )}
                        <div className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-full bg-teal-500 group-hover:bg-teal-400 text-slate-950 no-text-shadow text-xs font-bold shadow-md transition-all group-hover:scale-105 active:scale-95 shrink-0">
                          <Play className="w-3.5 h-3.5 fill-current" />
                          <span>Play</span>
                        </div>
                      </div>
                    </div>
                  </div>
                );
              })()}

              {/* #2, #3, #4 Three Secondary Smaller Cards */}
              {secondaryTracks.length > 0 && (
                <div className="flex flex-col justify-between gap-2.5">
                  {secondaryTracks.map((item, idx) => {
                    const isPlaying = currentPlayingPath === item.track.path;
                    const coverUrl = getCoverUrl(item.track.coverHash);
                    return (
                      <div
                        key={item.track.path}
                        onClick={() =>
                          onPlayTrack(
                            item.track,
                            displayTracks.map((d) => d.track)
                          )
                        }
                        className={`group flex-1 flex items-center gap-3.5 px-3.5 py-2.5 rounded-xl bg-slate-900 border transition-colors cursor-pointer hover:bg-slate-800/60 ${
                          isPlaying ? "border-teal-400" : "border-slate-800"
                        }`}
                      >
                        <span className="w-6 text-center text-xs font-bold text-teal-400 tabular-nums shrink-0">
                          #0{idx + 2}
                        </span>
                        <div className="w-14 h-14 rounded-lg bg-slate-950 border border-slate-800 overflow-hidden shrink-0 flex items-center justify-center">
                          {coverUrl ? (
                            <img src={coverUrl} alt="" className="w-full h-full object-cover" />
                          ) : (
                            <Music2 className="w-5 h-5 text-slate-600" />
                          )}
                        </div>
                        <div className="min-w-0 flex-1 space-y-0.5">
                          <p
                            className={`text-sm font-semibold truncate ${
                              isPlaying ? "text-teal-300" : "text-slate-100"
                            }`}
                            title={item.track.title}
                          >
                            {item.track.title}
                          </p>
                          <p className="text-xs text-slate-400 truncate">
                            {item.track.artist}
                          </p>
                        </div>
                        {item.plays > 0 && (
                          <span className="text-xs font-medium text-slate-300 tabular-nums shrink-0">
                            {formatListensCount(item.plays)}
                          </span>
                        )}
                      </div>
                    );
                  })}
                </div>
              )}
            </div>

            {/* Remaining #5+ compact rows */}
            {extraTracks.length > 0 && (
              <div className="rounded-xl bg-slate-900 border border-slate-800 divide-y divide-slate-800/70 overflow-hidden">
                {extraTracks.map((item, idx) => {
                  const isPlaying = currentPlayingPath === item.track.path;
                  const coverUrl = getCoverUrl(item.track.coverHash);
                  return (
                    <div
                      key={item.track.path}
                      onClick={() =>
                        onPlayTrack(
                          item.track,
                          displayTracks.map((d) => d.track)
                        )
                      }
                      className="flex items-center gap-3 px-3.5 py-2.5 hover:bg-slate-800/60 transition-colors cursor-pointer"
                    >
                      <span className="w-6 text-center text-xs text-slate-500 tabular-nums shrink-0">
                        {String(idx + 5).padStart(2, "0")}
                      </span>
                      <div className="w-8 h-8 rounded bg-slate-950 border border-slate-800 overflow-hidden shrink-0 flex items-center justify-center">
                        {coverUrl ? (
                          <img src={coverUrl} alt="" className="w-full h-full object-cover" />
                        ) : (
                          <Music2 className="w-3.5 h-3.5 text-slate-600" />
                        )}
                      </div>
                      <div className="min-w-0 flex-1">
                        <p className={`text-xs font-medium truncate ${isPlaying ? "text-teal-300" : "text-slate-100"}`}>
                          {item.track.title}
                        </p>
                        <p className="text-[11px] text-slate-400 truncate">{item.track.artist}</p>
                      </div>
                      {item.plays > 0 && (
                        <span className="text-[11px] text-slate-400 tabular-nums">
                          {formatListensCount(item.plays)}
                        </span>
                      )}
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        )}

        {/* Small App Logo Watermark Footer */}
        <div className="pt-2 flex items-center justify-center gap-2 text-[11px] text-slate-500">
          <img
            src="/logo.png"
            alt=""
            className="w-4 h-4 rounded object-cover border border-slate-700/70"
          />
          <span>hamzahxvi music player</span>
        </div>
      </div>

      {/* Share Recap Poster Preview Modal (True Centered Popup Portal) */}
      {shareModalOpen &&
        createPortal(
          <div
            className="fixed inset-0 z-[100] bg-black/78 backdrop-blur-md flex items-center justify-center p-4"
            onClick={() => setShareModalOpen(false)}
          >
            <div
              onClick={(e) => e.stopPropagation()}
              className="animate-pop-in w-full max-w-lg rounded-2xl bg-[#101218] border border-slate-700/80 shadow-2xl shadow-black/80 overflow-hidden flex flex-col max-h-[90vh]"
            >
              <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between shrink-0">
                <h3 className="text-sm font-semibold text-white">Share Listening Recap</h3>
                <button
                  type="button"
                  onClick={() => setShareModalOpen(false)}
                  className="p-1.5 rounded-lg text-slate-300 hover:text-white hover:bg-slate-800 transition-colors cursor-pointer"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              {/* 3 Recap Card Tabs */}
              <div className="px-5 pt-3 pb-2.5 border-b border-slate-800/80 flex items-center gap-2 bg-[#0c0e13] shrink-0">
                {RECAP_CARD_OPTIONS.map((opt) => {
                  const active = selectedCard === opt.id;
                  return (
                    <button
                      key={opt.id}
                      type="button"
                      onClick={() => void renderCardPreview(opt.id)}
                      className={`flex-1 px-3 py-1.5 rounded-lg text-xs font-medium transition-colors cursor-pointer ${
                        active
                          ? "bg-[#EDE2CF] text-[#0A0C10] no-text-shadow font-semibold"
                          : "bg-slate-900 text-slate-200 border border-slate-800 hover:border-slate-700"
                      }`}
                    >
                      {opt.label}
                    </button>
                  );
                })}
              </div>

              <div className="p-4 flex-1 min-h-0 overflow-y-auto flex items-center justify-center bg-[#0a0c10]">
                {rendering || !sharePreviewUrl ? (
                  <p className="text-xs text-slate-300 py-16">Rendering recap poster...</p>
                ) : (
                  <img
                    src={sharePreviewUrl}
                    alt="Listening Recap"
                    className="max-h-[54vh] rounded-xl border border-slate-800 shadow-xl"
                  />
                )}
              </div>

              {/* Caption preview & copy */}
              <div className="px-4 py-2.5 border-t border-slate-800 bg-[#0c0e13] flex items-center gap-2 shrink-0">
                <p className="flex-1 text-[11px] text-slate-300 truncate" title={RECAP_SHARE_CAPTION}>
                  {RECAP_SHARE_CAPTION}
                </p>
                <button
                  type="button"
                  onClick={handleCopyCaption}
                  className="px-2.5 py-1 rounded-md text-[11px] font-medium bg-slate-900 hover:bg-slate-800 border border-slate-700 text-[#EDE2CF] shrink-0 cursor-pointer"
                >
                  {copiedCaption ? "Copied Caption" : "Copy Caption"}
                </button>
              </div>

              <div className="px-4 py-3 border-t border-slate-800 bg-[#101218] flex items-center gap-2 shrink-0">
                <button
                  type="button"
                  disabled={!shareBlob}
                  onClick={handleCopyRecap}
                  className="flex-1 inline-flex items-center justify-center gap-2 px-3 py-2 rounded-lg text-xs font-semibold bg-[#25D366] hover:bg-[#22c55e] text-[#08120c] no-text-shadow transition-colors cursor-pointer disabled:opacity-50"
                >
                  {copiedNotice ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                  <span>{copiedNotice ? "Copied! Paste into WhatsApp" : "Copy Image for WhatsApp"}</span>
                </button>
                <button
                  type="button"
                  disabled={!sharePreviewUrl}
                  onClick={handleDownloadRecap}
                  className="inline-flex items-center justify-center gap-1.5 px-3 py-2 rounded-lg text-xs font-medium bg-slate-800 hover:bg-slate-700 text-white border border-slate-700 transition-colors cursor-pointer disabled:opacity-50"
                >
                  <Download className="w-3.5 h-3.5" />
                  <span>Save PNG</span>
                </button>
              </div>
            </div>
          </div>,
          document.body
        )}
    </div>
  );
};
