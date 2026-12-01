import React, { useMemo, useState } from "react";
import { Music2, Palette, Play } from "lucide-react";

import type { Track } from "../types/music";
import { getCoverUrl } from "../lib/api";
import {
  computeListeningSummary,
  type AnalyticsPeriod,
  type ListeningLogEntry,
} from "../lib/analytics";
import {
  OLD_MONEY_7_PALETTE,
  OLD_MONEY_THEMES,
  type OldMoneyThemeId,
} from "../lib/theme";

interface HomeViewProps {
  tracks: Track[];
  listeningLog: ListeningLogEntry[];
  currentPlayingPath: string | null;
  themeId: OldMoneyThemeId;
  onSelectTheme: (id: OldMoneyThemeId) => void;
  onPlayTrack: (track: Track, queue: Track[]) => void;
}

// Ordered dark-to-bright across the 7 days (Maroon -> Navy -> Dark Green -> Khaki -> Beige -> Light Grey -> White)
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
  themeId,
  onSelectTheme,
  onPlayTrack,
}) => {
  const [period, setPeriod] = useState<AnalyticsPeriod>("week");
  const [showThemePicker, setShowThemePicker] = useState(false);

  const summary = useMemo(
    () => computeListeningSummary(listeningLog, tracks, period),
    [listeningLog, tracks, period]
  );

  // Build SVG coordinates for the Smooth Trend Sparkline
  const chartW = 540;
  const chartH = 128;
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

  const deltaLabel =
    summary.percentDelta >= 0
      ? `+${summary.percentDelta}%`
      : `${summary.percentDelta}%`;

  const displayTracks =
    summary.topTracks.length > 0
      ? summary.topTracks
      : tracks.slice(0, 6).map((t) => ({
          track: t,
          minutes: 0,
          seconds: 0,
          plays: 0,
        }));

  return (
    <div className="flex-1 overflow-y-auto px-6 py-5 space-y-6 bg-slate-950">
      {/* Editorial Header + Background Colour Picker */}
      <div className="flex items-center justify-between gap-4">
        <div>
          <h1 className="font-editorial text-2xl font-normal text-slate-100">
            Home
          </h1>
          <p className="text-xs text-slate-500 mt-0.5">
            Your private listening journal &amp; heritage archive
          </p>
        </div>

        <button
          type="button"
          onClick={() => setShowThemePicker((v) => !v)}
          className="inline-flex items-center gap-2 px-3 py-1.5 rounded-full bg-slate-900 border border-slate-800 hover:border-slate-700 text-xs text-slate-200 transition-colors cursor-pointer"
          title="Change Old Money background colour"
        >
          <Palette className="w-3.5 h-3.5 text-teal-400" />
          <span>Atmosphere</span>
        </button>
      </div>

      {/* Collapsible Old Money Background Colour Switcher */}
      {showThemePicker && (
        <div className="rounded-2xl bg-slate-900 border border-slate-800 p-4 space-y-3">
          <div className="flex items-center justify-between">
            <span className="font-editorial text-sm text-slate-100">
              Background Palette
            </span>
            <span className="text-[11px] text-slate-500">
              7-Color Old Money Heritage Sequence
            </span>
          </div>
          <div className="flex flex-wrap gap-2">
            {OLD_MONEY_THEMES.map((opt) => {
              const active = opt.id === themeId;
              return (
                <button
                  key={opt.id}
                  type="button"
                  onClick={() => onSelectTheme(opt.id)}
                  className={`inline-flex items-center gap-2 px-3 py-1.5 rounded-full text-xs border transition-all cursor-pointer ${
                    active
                      ? "bg-teal-500/20 border-teal-400 text-slate-100 font-semibold"
                      : "bg-slate-950/70 border-slate-800 text-slate-300 hover:border-slate-700"
                  }`}
                >
                  <span
                    className="w-3.5 h-3.5 rounded-full border border-slate-500/60 shrink-0"
                    style={{ backgroundColor: opt.swatch }}
                  />
                  <span>{opt.label}</span>
                </button>
              );
            })}
          </div>
        </div>
      )}

      {/* Deep Obsidian Elevated Analytics Card */}
      <div className="rounded-2xl bg-slate-900 border border-slate-800 overflow-hidden shadow-2xl shadow-black/40">
        <div className="p-5 pb-4 space-y-4">
          {/* Card Header + Week / Month Toggle */}
          <div className="flex items-start justify-between gap-4">
            <div>
              <p className="font-editorial text-sm text-slate-400">
                Minutes Listened
              </p>
              <div className="flex items-baseline gap-3 mt-1">
                <span className="text-4xl font-semibold tracking-tight text-slate-100 tabular-nums">
                  {summary.totalMinutes}{" "}
                  <span className="text-2xl font-normal text-slate-300">min</span>
                </span>
                <span className="px-2 py-0.5 rounded-md text-xs font-medium bg-slate-950/80 border border-slate-800 text-slate-300 tabular-nums">
                  {deltaLabel}
                </span>
              </div>
              <p className="text-xs text-slate-400 mt-1.5">
                {period === "week" ? "This Week" : "This Month"}
              </p>
              <p className="text-[11px] text-slate-500">
                {period === "week"
                  ? "Based on weekly trends"
                  : "Based on 28-day monthly trends"}
              </p>
            </div>

            {/* Week | Month Pill Switcher */}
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

          {/* Smooth Trend Sparkline */}
          <div className="w-full pt-1">
            <svg
              viewBox={`0 0 ${chartW} ${chartH + 22}`}
              className="w-full h-40 overflow-visible"
              preserveAspectRatio="none"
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

        {/* 7-Segment Old Money Mix Bar (Ordered by Luminance) */}
        <div className="h-2.5 w-full grid grid-cols-7">
          {OLD_MONEY_7_PALETTE.map((seg) => (
            <div
              key={seg.name}
              style={{ backgroundColor: seg.hex }}
              title={seg.name}
            />
          ))}
        </div>
      </div>

      {/* Most Listened Tracks */}
      <div className="space-y-3 pb-4">
        <div className="flex items-baseline justify-between">
          <h2 className="font-editorial text-xl font-normal text-slate-100">
            Most Listened Tracks
          </h2>
          <span className="text-xs text-slate-500">
            {summary.topTracks.length > 0
              ? period === "week"
                ? "Top played this week"
                : "Top played this month"
              : "Start playing songs to build your chart"}
          </span>
        </div>

        {displayTracks.length === 0 ? (
          <div className="rounded-xl bg-slate-900 border border-slate-800 p-8 text-center">
            <Music2 className="w-8 h-8 text-slate-600 mx-auto mb-2" />
            <p className="text-xs text-slate-400">
              Add a music folder or download MP3s to see your most listened tracks.
            </p>
          </div>
        ) : (
          <div className="rounded-2xl bg-slate-900 border border-slate-800 divide-y divide-slate-800/70 overflow-hidden">
            {displayTracks.map((item, idx) => {
              const isPlayingHere = currentPlayingPath === item.track.path;
              const coverUrl = getCoverUrl(item.track.coverHash);
              const accentSwatch =
                OLD_MONEY_7_PALETTE[idx % OLD_MONEY_7_PALETTE.length].hex;
              return (
                <div
                  key={item.track.path}
                  onClick={() =>
                    onPlayTrack(
                      item.track,
                      displayTracks.map((d) => d.track)
                    )
                  }
                  className={`flex items-center gap-3.5 px-4 py-3 hover:bg-slate-800/60 transition-colors cursor-pointer ${
                    isPlayingHere ? "bg-teal-500/10" : ""
                  }`}
                >
                  <span
                    className="w-6 text-center font-editorial text-sm tabular-nums shrink-0"
                    style={{ color: idx < 3 ? "#D6C7AE" : undefined }}
                  >
                    {String(idx + 1).padStart(2, "0")}
                  </span>

                  <div className="w-10 h-10 rounded-lg bg-slate-950 border border-slate-800 overflow-hidden shrink-0 flex items-center justify-center">
                    {coverUrl ? (
                      <img
                        src={coverUrl}
                        alt=""
                        className="w-full h-full object-cover"
                      />
                    ) : (
                      <Music2 className="w-4 h-4 text-slate-600" />
                    )}
                  </div>

                  <div className="min-w-0 flex-1">
                    <p
                      className={`text-sm font-medium truncate ${
                        isPlayingHere ? "text-teal-300" : "text-slate-100"
                      }`}
                    >
                      {item.track.title}
                    </p>
                    <p className="text-xs text-slate-400 truncate">
                      {item.track.artist}
                    </p>
                  </div>

                  <div className="flex items-center gap-2.5 shrink-0">
                    {item.minutes > 0 ? (
                      <span className="text-xs text-slate-300 tabular-nums font-medium">
                        {item.minutes} min
                      </span>
                    ) : (
                      <span className="text-[11px] text-slate-500">Ready</span>
                    )}
                    <span
                      className="w-2 h-2 rounded-full shrink-0"
                      style={{ backgroundColor: accentSwatch }}
                    />
                    <Play className="w-3.5 h-3.5 text-slate-400" />
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
};
