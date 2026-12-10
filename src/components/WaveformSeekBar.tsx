import React, { useMemo, useRef, useState } from "react";

interface WaveformSeekBarProps {
  seedKey: string;
  positionMs: number;
  durationMs: number;
  isPlaying: boolean;
  disabled?: boolean;
  barCount?: number;
  heightClass?: string;
  variant?: "default" | "glacial";
  onSeek: (positionMs: number) => void;
  onScrubPreview?: (positionMs: number | null) => void;
}

/**
 * Generates deterministic, realistic musical waveform bar heights (0.18..1.0)
 * seeded from the track identifier so each song has its own signature waveform.
 */
function buildWaveformBars(seedKey: string, count: number): number[] {
  let hash = 2166136261 >>> 0;
  for (let i = 0; i < seedKey.length; i++) {
    hash ^= seedKey.charCodeAt(i);
    hash = Math.imul(hash, 16777619) >>> 0;
  }
  const bars: number[] = [];
  let state = hash || 0x9e3779b9;
  for (let i = 0; i < count; i++) {
    state ^= state << 13;
    state ^= state >>> 17;
    state ^= state << 5;
    const rand = ((state >>> 0) % 1000) / 1000;
    const t = i / Math.max(1, count - 1);
    // Musical envelope: gentle intro, energetic verse/chorus swells, clean outro taper
    const envelope =
      0.52 +
      0.26 * Math.sin(t * Math.PI) +
      0.16 * Math.sin(t * Math.PI * 5.2 + (hash % 7)) +
      0.1 * Math.cos(t * Math.PI * 11.4);
    const val = Math.max(0.18, Math.min(1, envelope * (0.58 + rand * 0.56)));
    bars.push(val);
  }
  return bars;
}

export const WaveformSeekBar: React.FC<WaveformSeekBarProps> = ({
  seedKey,
  positionMs,
  durationMs,
  isPlaying,
  disabled = false,
  barCount = 56,
  heightClass = "h-7",
  variant = "default",
  onSeek,
  onScrubPreview,
}) => {
  const isGlacial = variant === "glacial";
  const containerRef = useRef<HTMLDivElement>(null);
  const [hoverFrac, setHoverFrac] = useState<number | null>(null);
  const [dragFrac, setDragFrac] = useState<number | null>(null);

  const bars = useMemo(() => buildWaveformBars(seedKey || "idle", barCount), [seedKey, barCount]);

  const progressFrac =
    dragFrac !== null
      ? dragFrac
      : durationMs > 0
      ? Math.min(1, Math.max(0, positionMs / durationMs))
      : 0;

  const fractionFromClientX = (clientX: number): number => {
    const rect = containerRef.current?.getBoundingClientRect();
    if (!rect || rect.width <= 0) return 0;
    return Math.min(1, Math.max(0, (clientX - rect.left) / rect.width));
  };

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (disabled || durationMs <= 0) return;
    e.currentTarget.setPointerCapture(e.pointerId);
    const frac = fractionFromClientX(e.clientX);
    setDragFrac(frac);
    onScrubPreview?.(Math.round(frac * durationMs));
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (disabled || durationMs <= 0) return;
    const frac = fractionFromClientX(e.clientX);
    setHoverFrac(frac);
    if (dragFrac !== null) {
      setDragFrac(frac);
      onScrubPreview?.(Math.round(frac * durationMs));
    }
  };

  const handlePointerUp = (e: React.PointerEvent<HTMLDivElement>) => {
    if (dragFrac === null) return;
    const frac = fractionFromClientX(e.clientX);
    setDragFrac(null);
    onScrubPreview?.(null);
    if (e.currentTarget.hasPointerCapture(e.pointerId)) {
      e.currentTarget.releasePointerCapture(e.pointerId);
    }
    onSeek(Math.round(frac * durationMs));
  };

  const handlePointerCancel = () => {
    setDragFrac(null);
    onScrubPreview?.(null);
  };

  const activeIdx = Math.min(bars.length - 1, Math.floor(progressFrac * bars.length));

  return (
    <div
      ref={containerRef}
      role="slider"
      tabIndex={disabled ? -1 : 0}
      aria-label="Waveform seek bar"
      aria-valuemin={0}
      aria-valuemax={durationMs || 1}
      aria-valuenow={Math.round(progressFrac * (durationMs || 0))}
      onPointerDown={handlePointerDown}
      onPointerMove={handlePointerMove}
      onPointerUp={handlePointerUp}
      onPointerCancel={handlePointerCancel}
      onPointerLeave={() => {
        if (dragFrac === null) setHoverFrac(null);
      }}
      onKeyDown={(e) => {
        if (disabled || durationMs <= 0) return;
        const step = Math.max(5000, Math.round(durationMs * 0.03));
        if (e.key === "ArrowRight") {
          e.preventDefault();
          onSeek(Math.min(durationMs, positionMs + step));
        } else if (e.key === "ArrowLeft") {
          e.preventDefault();
          onSeek(Math.max(0, positionMs - step));
        }
      }}
      className={`relative w-full ${heightClass} flex items-center gap-[2.5px] px-1 select-none touch-none ${
        disabled ? "opacity-40 cursor-default" : "cursor-pointer"
      }`}
    >
      {isGlacial && (
        <span
          aria-hidden="true"
          className="pointer-events-none absolute inset-x-1 top-1/2 -translate-y-1/2 h-[1.5px] bg-[#263752]"
        />
      )}
      {bars.map((amp, idx) => {
        const barFrac = (idx + 0.5) / bars.length;
        const isPlayed = barFrac <= progressFrac;
        const isHead = idx === activeIdx && durationMs > 0;
        const isHoverBetween =
          hoverFrac !== null &&
          ((barFrac <= hoverFrac && barFrac > progressFrac) ||
            (barFrac >= hoverFrac && barFrac <= progressFrac));

        return (
          <span
            key={idx}
            className="relative z-[1] flex-1 rounded-full transition-[background-color,transform] duration-100"
            style={{
              height: `${Math.max(4, Math.round(amp * 22))}px`,
              backgroundColor: isGlacial
                ? isHead
                  ? "#F0F4F8"
                  : isPlayed
                  ? "#A5D8FF"
                  : isHoverBetween
                  ? "rgba(165, 216, 255, 0.48)"
                  : "#263752"
                : isHead
                ? "#FFFFFF"
                : isPlayed
                ? "#E9DEC9"
                : isHoverBetween
                ? "rgba(233, 222, 201, 0.52)"
                : "rgba(255, 255, 255, 0.22)",
              transform:
                isHead && isPlaying
                  ? "scaleY(1.12)"
                  : isHoverBetween
                  ? "scaleY(1.06)"
                  : "scaleY(1)",
              boxShadow: isGlacial
                ? isPlayed
                  ? "0 0 8px rgba(136, 204, 241, 0.45)"
                  : undefined
                : isHead
                ? "0 0 8px rgba(255, 255, 255, 0.65)"
                : undefined,
            }}
          />
        );
      })}
      {isGlacial && durationMs > 0 && (
        <span
          aria-hidden="true"
          className="pointer-events-none absolute z-[2] top-1/2 -translate-y-1/2 -translate-x-1/2 w-2.5 h-2.5 rotate-45 bg-[#B8E1FF] border border-[#F0F4F8] shadow-[0_0_12px_rgba(136,204,241,0.9)]"
          style={{ left: `${Math.min(99, Math.max(1, progressFrac * 100))}%` }}
        />
      )}
    </div>
  );
};
