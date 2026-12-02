import React, { useEffect, useMemo, useRef, useState } from "react";
import { Check, Copy, Download, Music2, Play, Share2, X } from "lucide-react";

import type { Track } from "../types/music";
import { getCoverUrl } from "../lib/api";
import {
  computeListeningSummary,
  type AnalyticsPeriod,
  type ListeningLogEntry,
  type RankedTrackStat,
} from "../lib/analytics";
import { OLD_MONEY_7_PALETTE } from "../lib/theme";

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

async function loadImg(url: string): Promise<HTMLImageElement | null> {
  // First fetch via CORS-enabled protocol and decode through an object URL
  // so WebView2 never taints or blocks the <canvas> export.
  try {
    const resp = await fetch(url);
    if (resp.ok) {
      const blob = await resp.blob();
      const objUrl = URL.createObjectURL(blob);
      const decoded = await new Promise<HTMLImageElement | null>((resolve) => {
        const img = new Image();
        img.onload = () => {
          URL.revokeObjectURL(objUrl);
          resolve(img);
        };
        img.onerror = () => {
          URL.revokeObjectURL(objUrl);
          resolve(null);
        };
        img.src = objUrl;
      });
      if (decoded) return decoded;
    }
  } catch {
    // Fall back to direct image loading
  }

  return new Promise((resolve) => {
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => resolve(img);
    img.onerror = () => resolve(null);
    img.src = url;
  });
}

function drawCoverImage(
  ctx: CanvasRenderingContext2D,
  img: HTMLImageElement,
  dx: number,
  dy: number,
  dw: number,
  dh: number
) {
  const sw = img.naturalWidth || img.width;
  const sh = img.naturalHeight || img.height;
  if (!sw || !sh) return;
  const side = Math.min(sw, sh);
  const sx = (sw - side) / 2;
  const sy = (sh - side) / 2;
  ctx.drawImage(img, sx, sy, side, side, dx, dy, dw, dh);
}

function drawRoundedRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number
) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.arcTo(x + w, y, x + w, y + h, r);
  ctx.arcTo(x + w, y + h, x, y + h, r);
  ctx.arcTo(x, y + h, x, y, r);
  ctx.arcTo(x, y, x + w, y, r);
  ctx.closePath();
}

function truncateText(
  ctx: CanvasRenderingContext2D,
  text: string,
  maxWidth: number
): string {
  if (ctx.measureText(text).width <= maxWidth) return text;
  let s = text;
  while (s.length > 1 && ctx.measureText(s + "…").width > maxWidth) {
    s = s.slice(0, -1);
  }
  return s + "…";
}

async function renderRecapPosterBlob(
  summary: ReturnType<typeof computeListeningSummary>,
  displayTracks: RankedTrackStat[],
  period: AnalyticsPeriod
): Promise<Blob> {
  const cs = getComputedStyle(document.documentElement);
  const bg = cs.getPropertyValue("--color-slate-950").trim() || "#000000";
  const card = cs.getPropertyValue("--color-slate-900").trim() || "#121212";
  const border = cs.getPropertyValue("--color-slate-800").trim() || "#242422";
  const t1 = cs.getPropertyValue("--color-slate-100").trim() || "#f5f5f2";
  const t3 = cs.getPropertyValue("--color-slate-300").trim() || "#c4c4be";
  const t4 = cs.getPropertyValue("--color-slate-400").trim() || "#a8a49b";
  const t5 = cs.getPropertyValue("--color-slate-500").trim() || "#7f7c73";
  const accent = cs.getPropertyValue("--color-teal-400").trim() || "#d6c7ae";

  const w = 1080;
  const h = 1680;
  const canvas = document.createElement("canvas");
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext("2d")!;

  ctx.fillStyle = bg;
  ctx.fillRect(0, 0, w, h);

  const pad = 64;
  const contentW = w - pad * 2;

  ctx.fillStyle = accent;
  ctx.font = 'bold 24px Georgia, "Times New Roman", serif';
  ctx.fillText(
    `LISTENING RECAP  ·  ${period === "week" ? "WEEKLY" : "MONTHLY"}`,
    pad,
    104
  );

  ctx.fillStyle = t1;
  ctx.font = '60px Georgia, "Times New Roman", serif';
  ctx.fillText("My Listening Journal", pad, 178);

  // Analytics card
  const cardTop = 220;
  const cardH = 460;
  drawRoundedRect(ctx, pad, cardTop, contentW, cardH, 32);
  ctx.fillStyle = card;
  ctx.fill();
  ctx.strokeStyle = border;
  ctx.lineWidth = 2;
  ctx.stroke();

  ctx.fillStyle = t4;
  ctx.font = '28px Georgia, "Times New Roman", serif';
  ctx.fillText("Minutes Listened", pad + 40, cardTop + 60);

  ctx.fillStyle = t1;
  ctx.font = 'bold 72px Georgia, "Times New Roman", serif';
  const metric = `${summary.totalMinutes} min`;
  ctx.fillText(metric, pad + 40, cardTop + 144);

  const delta =
    summary.percentDelta >= 0
      ? `+${summary.percentDelta}%`
      : `${summary.percentDelta}%`;
  const mW = ctx.measureText(metric).width;
  ctx.font = 'bold 26px Georgia, "Times New Roman", serif';
  ctx.fillStyle = "#4F8A6E";
  ctx.fillText(delta, pad + 64 + mW, cardTop + 138);

  // Sparkline
  const cLeft = pad + 56;
  const cRight = w - pad - 56;
  const cTop = cardTop + 210;
  const cBottom = cardTop + cardH - 84;
  const maxVal = Math.max(10, ...summary.buckets.map((b) => b.minutes));
  const pts = summary.buckets.map((b, i) => ({
    x:
      cLeft +
      (i / Math.max(1, summary.buckets.length - 1)) * (cRight - cLeft),
    y: cTop + (1 - b.minutes / maxVal) * (cBottom - cTop),
    b,
  }));

  if (pts.length > 1) {
    ctx.beginPath();
    ctx.moveTo(pts[0].x, pts[0].y);
    for (let i = 0; i < pts.length - 1; i++) {
      const p0 = pts[Math.max(0, i - 1)];
      const p1 = pts[i];
      const p2 = pts[i + 1];
      const p3 = pts[Math.min(pts.length - 1, i + 2)];
      const cp1x = p1.x + (p2.x - p0.x) / 6;
      const cp1y = Math.min(cBottom, Math.max(cTop, p1.y + (p2.y - p0.y) / 6));
      const cp2x = p2.x - (p3.x - p1.x) / 6;
      const cp2y = Math.min(cBottom, Math.max(cTop, p2.y - (p3.y - p1.y) / 6));
      ctx.bezierCurveTo(cp1x, cp1y, cp2x, cp2y, p2.x, p2.y);
    }
    const lineGrad = ctx.createLinearGradient(cLeft, 0, cRight, 0);
    SPARKLINE_NODE_COLORS.forEach((hex, idx) =>
      lineGrad.addColorStop(idx / (SPARKLINE_NODE_COLORS.length - 1), hex)
    );
    ctx.strokeStyle = lineGrad;
    ctx.lineWidth = 5;
    ctx.stroke();

    pts.forEach((pt, idx) => {
      const isPeak = idx === summary.peakIndex && pt.b.minutes > 0;
      if (isPeak) {
        ctx.fillStyle = "#D6C7AE";
        ctx.font = 'bold 24px Georgia, "Times New Roman", serif';
        ctx.textAlign = "center";
        ctx.fillText(`${pt.b.minutes}m`, pt.x, pt.y - 22);
      }
      ctx.beginPath();
      ctx.arc(pt.x, pt.y, isPeak ? 13 : 10, 0, Math.PI * 2);
      ctx.fillStyle = card;
      ctx.fill();
      ctx.beginPath();
      ctx.arc(pt.x, pt.y, isPeak ? 9 : 7, 0, Math.PI * 2);
      ctx.fillStyle = SPARKLINE_NODE_COLORS[idx % SPARKLINE_NODE_COLORS.length];
      ctx.fill();

      ctx.fillStyle = t5;
      ctx.font = '24px Georgia, "Times New Roman", serif';
      ctx.textAlign = "center";
      ctx.fillText(pt.b.label, pt.x, cBottom + 44);
    });
    ctx.textAlign = "left";
  }

  // 7-Segment Mix Bar
  ctx.save();
  drawRoundedRect(ctx, pad, cardTop, contentW, cardH, 32);
  ctx.clip();
  const segW = contentW / 7;
  OLD_MONEY_7_PALETTE.forEach((seg, i) => {
    ctx.fillStyle = seg.hex;
    ctx.fillRect(pad + i * segW, cardTop + cardH - 16, segW + 1, 16);
  });
  ctx.restore();

  // Most Listened Tracks
  const secY = cardTop + cardH + 74;
  ctx.fillStyle = t1;
  ctx.font = '42px Georgia, "Times New Roman", serif';
  ctx.fillText("Most Listened Tracks", pad, secY);

  const primary = displayTracks[0];
  const heroTop = secY + 26;
  const heroH = 276;
  if (primary) {
    drawRoundedRect(ctx, pad, heroTop, contentW, heroH, 26);
    ctx.fillStyle = card;
    ctx.fill();
    ctx.strokeStyle = border;
    ctx.lineWidth = 2;
    ctx.stroke();

    const coverUrl = getCoverUrl(primary.track.coverHash);
    const img = coverUrl ? await loadImg(coverUrl) : null;
    ctx.save();
    drawRoundedRect(ctx, pad + 30, heroTop + 30, 216, 216, 20);
    ctx.clip();
    ctx.fillStyle = bg;
    ctx.fillRect(pad + 30, heroTop + 30, 216, 216);
    if (img) drawCoverImage(ctx, img, pad + 30, heroTop + 30, 216, 216);
    ctx.restore();

    const tx = pad + 276;
    const maxW = w - pad - 32 - tx;
    ctx.fillStyle = accent;
    ctx.font = 'bold 24px Georgia, "Times New Roman", serif';
    ctx.fillText("#01  ·  TOP TRACK", tx, heroTop + 74);

    ctx.fillStyle = t1;
    ctx.font = 'bold 40px Georgia, "Times New Roman", serif';
    ctx.fillText(truncateText(ctx, primary.track.title, maxW), tx, heroTop + 132);

    ctx.fillStyle = t4;
    ctx.font = '28px Georgia, "Times New Roman", serif';
    ctx.fillText(truncateText(ctx, primary.track.artist, maxW), tx, heroTop + 178);

    if (primary.minutes > 0) {
      ctx.fillStyle = t3;
      ctx.font = 'bold 25px Georgia, "Times New Roman", serif';
      ctx.fillText(`${primary.minutes} min listened`, tx, heroTop + 228);
    }
  }

  // Secondary 3 cards
  const secondary = displayTracks.slice(1, 4);
  const subTop = heroTop + heroH + 26;
  const subH = 418;
  if (secondary.length > 0) {
    const gap = 22;
    const colW = (contentW - gap * 2) / 3;
    for (let i = 0; i < secondary.length; i++) {
      const item = secondary[i];
      const lx = pad + i * (colW + gap);
      drawRoundedRect(ctx, lx, subTop, colW, subH, 22);
      ctx.fillStyle = card;
      ctx.fill();
      ctx.strokeStyle = border;
      ctx.lineWidth = 2;
      ctx.stroke();

      ctx.save();
      drawRoundedRect(ctx, lx, subTop, colW, subH, 22);
      ctx.clip();

      const thumbPad = 18;
      const thumbSize = colW - thumbPad * 2;
      const cUrl = getCoverUrl(item.track.coverHash);
      const img = cUrl ? await loadImg(cUrl) : null;
      ctx.save();
      drawRoundedRect(ctx, lx + thumbPad, subTop + thumbPad, thumbSize, thumbSize, 14);
      ctx.clip();
      ctx.fillStyle = bg;
      ctx.fillRect(lx + thumbPad, subTop + thumbPad, thumbSize, thumbSize);
      if (img) drawCoverImage(ctx, img, lx + thumbPad, subTop + thumbPad, thumbSize, thumbSize);
      ctx.restore();

      const ty = subTop + thumbPad + thumbSize + 36;
      ctx.fillStyle = accent;
      ctx.font = 'bold 21px Georgia, "Times New Roman", serif';
      ctx.fillText(`#0${i + 2}`, lx + thumbPad, ty);

      ctx.fillStyle = t1;
      ctx.font = 'bold 24px Georgia, "Times New Roman", serif';
      ctx.fillText(truncateText(ctx, item.track.title, thumbSize), lx + thumbPad, ty + 34);

      ctx.fillStyle = t4;
      ctx.font = '20px Georgia, "Times New Roman", serif';
      ctx.fillText(truncateText(ctx, item.track.artist, thumbSize), lx + thumbPad, ty + 66);

      ctx.restore();
    }
  }

  // Small App Logo Watermark Footer
  const logoImg = await loadImg("/logo.png");
  const wmY = h - 70;
  ctx.font = '24px Georgia, "Times New Roman", serif';
  const wmText = "hamzahxvi music player";
  const wmW = ctx.measureText(wmText).width;
  const totalW = 44 + 14 + wmW;
  const startX = (w - totalW) / 2;
  if (logoImg) {
    ctx.save();
    drawRoundedRect(ctx, startX, wmY - 34, 44, 44, 10);
    ctx.clip();
    ctx.drawImage(logoImg, startX, wmY - 34, 44, 44);
    ctx.restore();
  }
  ctx.fillStyle = t4;
  ctx.fillText(wmText, startX + 58, wmY - 4);

  return new Promise((resolve, reject) => {
    canvas.toBlob(
      (b) => (b ? resolve(b) : reject(new Error("Failed to render recap PNG"))),
      "image/png"
    );
  });
}

export const HomeView: React.FC<HomeViewProps> = ({
  tracks,
  listeningLog,
  currentPlayingPath,
  onPlayTrack,
}) => {
  const [period, setPeriod] = useState<AnalyticsPeriod>("week");
  const [shareModalOpen, setShareModalOpen] = useState(false);
  const [sharePreviewUrl, setSharePreviewUrl] = useState<string | null>(null);
  const [shareBlob, setShareBlob] = useState<Blob | null>(null);
  const [copiedNotice, setCopiedNotice] = useState(false);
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

  const deltaLabel =
    summary.percentDelta >= 0
      ? `+${summary.percentDelta}%`
      : `${summary.percentDelta}%`;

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

  const handleOpenShareRecap = async () => {
    setShareModalOpen(true);
    setRendering(true);
    setCopiedNotice(false);
    try {
      const blob = await renderRecapPosterBlob(summary, displayTracks, period);
      if (sharePreviewUrl) URL.revokeObjectURL(sharePreviewUrl);
      setShareBlob(blob);
      setSharePreviewUrl(URL.createObjectURL(blob));
    } catch (err) {
      console.error(err);
    } finally {
      setRendering(false);
    }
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

  const handleDownloadRecap = () => {
    if (!sharePreviewUrl) return;
    const a = document.createElement("a");
    a.href = sharePreviewUrl;
    a.download = `hamzahxvi-recap-${period}.png`;
    a.click();
  };

  return (
    <div className="flex-1 overflow-y-auto px-6 py-5 space-y-6 bg-slate-950">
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
          className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-slate-900 border border-teal-400/50 hover:border-teal-400 text-xs font-medium text-slate-100 transition-colors cursor-pointer"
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
                Minutes Listened
              </p>
              <div className="flex items-baseline gap-3 mt-1">
                <span className="text-4xl font-semibold tracking-tight text-slate-100 tabular-nums">
                  {summary.totalMinutes}{" "}
                  <span className="text-2xl font-normal text-slate-300">min</span>
                </span>
                <span className="px-2 py-0.5 rounded-md text-xs font-medium bg-slate-950/80 border border-slate-800 text-emerald-400 tabular-nums">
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
          {OLD_MONEY_7_PALETTE.map((seg) => (
            <div key={seg.name} style={{ backgroundColor: seg.hex }} title={seg.name} />
          ))}
        </div>
      </div>

      {/* Most Listened Tracks — #1 Primary Bigger Display + #2–#4 Three Secondary Smaller Cards */}
      <div className="space-y-3.5 pb-4">
        <div className="flex items-baseline justify-between">
          <h2 className="font-editorial text-xl font-normal text-slate-100">
            Most Listened Tracks
          </h2>
          <span className="text-xs text-slate-500">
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
                  className={`flex items-center gap-4 p-4 rounded-2xl bg-slate-900 border transition-colors cursor-pointer hover:bg-slate-800/50 ${
                    isPlaying ? "border-teal-400" : "border-teal-400/40"
                  }`}
                >
                  <div className="w-24 h-24 rounded-xl bg-slate-950 border border-slate-800 overflow-hidden shrink-0 flex items-center justify-center">
                    {coverUrl ? (
                      <img src={coverUrl} alt="" className="w-full h-full object-cover" />
                    ) : (
                      <Music2 className="w-8 h-8 text-slate-600" />
                    )}
                  </div>
                  <div className="min-w-0 flex-1 space-y-1">
                    <span className="text-[10px] font-bold uppercase tracking-[0.16em] text-teal-400">
                      #01 · Top Track
                    </span>
                    <p
                      className={`text-xl font-semibold truncate ${
                        isPlaying ? "text-teal-300" : "text-slate-100"
                      }`}
                    >
                      {primaryTrack.track.title}
                    </p>
                    <p className="text-sm text-slate-400 truncate">
                      {primaryTrack.track.artist}
                    </p>
                    {primaryTrack.minutes > 0 && (
                      <p className="text-xs text-slate-300 font-medium tabular-nums">
                        {primaryTrack.minutes} min listened
                      </p>
                    )}
                  </div>
                  <div className="w-10 h-10 rounded-full bg-teal-500 text-slate-950 flex items-center justify-center shrink-0">
                    <Play className="w-4 h-4 fill-current ml-0.5" />
                  </div>
                </div>
              );
            })()}

            {/* #2, #3, #4 Three Secondary Smaller Cards */}
            {secondaryTracks.length > 0 && (
              <div className="grid grid-cols-3 gap-3">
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
                      className={`p-3 rounded-xl bg-slate-900 border transition-colors cursor-pointer hover:bg-slate-800/60 space-y-2.5 ${
                        isPlaying ? "border-teal-400" : "border-slate-800"
                      }`}
                    >
                      <div className="aspect-square w-full rounded-lg bg-slate-950 border border-slate-800 overflow-hidden flex items-center justify-center">
                        {coverUrl ? (
                          <img src={coverUrl} alt="" className="w-full h-full object-cover" />
                        ) : (
                          <Music2 className="w-6 h-6 text-slate-600" />
                        )}
                      </div>
                      <div className="space-y-0.5 min-w-0">
                        <div className="flex items-center justify-between text-[10px]">
                          <span className="font-bold text-teal-400">#0{idx + 2}</span>
                          {item.minutes > 0 && (
                            <span className="text-slate-400 tabular-nums">{item.minutes}m</span>
                          )}
                        </div>
                        <p
                          className={`text-xs font-semibold truncate ${
                            isPlaying ? "text-teal-300" : "text-slate-100"
                          }`}
                        >
                          {item.track.title}
                        </p>
                        <p className="text-[11px] text-slate-400 truncate">
                          {item.track.artist}
                        </p>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}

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
                      {item.minutes > 0 && (
                        <span className="text-[11px] text-slate-400 tabular-nums">{item.minutes} min</span>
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

      {/* Share Recap Poster Preview Modal */}
      {shareModalOpen && (
        <div
          className="fixed inset-0 z-50 bg-slate-950/85 backdrop-blur-sm flex items-center justify-center p-4"
          onClick={() => setShareModalOpen(false)}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-md rounded-2xl bg-slate-900 border border-slate-800 shadow-2xl overflow-hidden flex flex-col max-h-[90vh]"
          >
            <div className="px-4 py-3 border-b border-slate-800 flex items-center justify-between">
              <h3 className="text-sm font-semibold text-slate-100">Share Listening Recap</h3>
              <button
                type="button"
                onClick={() => setShareModalOpen(false)}
                className="p-1 rounded text-slate-400 hover:text-slate-100 cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="p-4 flex-1 overflow-y-auto flex items-center justify-center bg-slate-950/60">
              {rendering || !sharePreviewUrl ? (
                <p className="text-xs text-slate-400 py-12">Rendering recap poster...</p>
              ) : (
                <img
                  src={sharePreviewUrl}
                  alt="Listening Recap"
                  className="max-h-[58vh] rounded-xl border border-slate-800 shadow-xl"
                />
              )}
            </div>
            <div className="px-4 py-3 border-t border-slate-800 flex items-center gap-2">
              <button
                type="button"
                disabled={!shareBlob}
                onClick={handleCopyRecap}
                className="flex-1 inline-flex items-center justify-center gap-2 px-3 py-2 rounded-lg text-xs font-semibold bg-[#25D366] hover:bg-[#22c55e] text-[#08120c] transition-colors cursor-pointer disabled:opacity-50"
              >
                {copiedNotice ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                <span>{copiedNotice ? "Copied! Paste into WhatsApp" : "Copy for WhatsApp"}</span>
              </button>
              <button
                type="button"
                disabled={!sharePreviewUrl}
                onClick={handleDownloadRecap}
                className="inline-flex items-center justify-center gap-1.5 px-3 py-2 rounded-lg text-xs font-medium bg-slate-800 hover:bg-slate-700 text-slate-100 border border-slate-700 transition-colors cursor-pointer disabled:opacity-50"
              >
                <Download className="w-3.5 h-3.5" />
                <span>Save PNG</span>
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
