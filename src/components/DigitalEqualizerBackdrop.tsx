import React, { useEffect, useRef } from "react";

interface DigitalEqualizerBackdropProps {
  isPlaying: boolean;
  seedKey?: string;
}

const BAR_COUNT = 34;

/**
 * Minimalist ambient digital music equalizer positioned behind the bottom dock,
 * rising gently from the bottom edge up to the middle of the screen.
 */
export const DigitalEqualizerBackdrop: React.FC<DigitalEqualizerBackdropProps> = ({
  isPlaying,
  seedKey = "",
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const playingRef = useRef(isPlaying);
  playingRef.current = isPlaying;

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    let seed = 1337;
    for (let i = 0; i < seedKey.length; i++) {
      seed = (seed * 31 + seedKey.charCodeAt(i)) >>> 0;
    }
    const phases = Array.from({ length: BAR_COUNT }, (_, i) => ((seed + i * 97) % 628) / 100);
    const speeds = Array.from({ length: BAR_COUNT }, (_, i) => 1.8 + ((seed + i * 37) % 19) * 0.14);
    const heights = new Float32Array(BAR_COUNT).fill(0.08);

    let rafId = 0;
    let lastFrameTime = 0;
    const FRAME_INTERVAL_MS = 1000 / 60;
    const startTime = performance.now();

    const resize = () => {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const rect = canvas.getBoundingClientRect();
      if (rect.width > 0 && rect.height > 0) {
        canvas.width = Math.round(rect.width * dpr);
        canvas.height = Math.round(rect.height * dpr);
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      }
    };
    resize();
    window.addEventListener("resize", resize);

    const draw = (now: number) => {
      if (now - lastFrameTime < FRAME_INTERVAL_MS) {
        rafId = requestAnimationFrame(draw);
        return;
      }
      lastFrameTime = now;
      const rect = canvas.getBoundingClientRect();
      const w = rect.width;
      const h = rect.height;
      if (w > 0 && h > 0) {
        ctx.clearRect(0, 0, w, h);
        const t = (now - startTime) / 1000;
        const active = playingRef.current;

        const gap = Math.max(6, w * 0.008);
        const totalGap = gap * (BAR_COUNT + 1);
        const barW = Math.max(4, (w - totalGap) / BAR_COUNT);
        const segH = 4;
        const segGap = 4;
        const step = segH + segGap;

        // Subtle neutral monochrome ambient bars
        const rgb = "230, 236, 248";
        const baseAlpha = active ? 0.055 : 0.018;

        for (let i = 0; i < BAR_COUNT; i++) {
          const normX = i / (BAR_COUNT - 1);
          const arch = 0.56 + 0.44 * Math.sin(normX * Math.PI);
          const target = active
            ? arch *
              (0.28 +
                0.32 * (0.5 + 0.5 * Math.sin(t * speeds[i] + phases[i])) +
                0.22 * (0.5 + 0.5 * Math.cos(t * (speeds[i] * 0.65) - i * 0.42)))
            : 0.1 * arch;

          heights[i] += (target - heights[i]) * (active ? 0.16 : 0.09);

          const barHeight = Math.max(segH * 2, heights[i] * h * 0.86);
          const segCount = Math.max(2, Math.floor(barHeight / step));
          const x = gap + i * (barW + gap);

          for (let s = 0; s < segCount; s++) {
            const y = h - (s + 1) * step;
            const verticalFade = Math.pow(Math.max(0.01, 1 - (s * step) / (h * 0.92)), 1.75);
            const alpha = baseAlpha * verticalFade;
            ctx.fillStyle = `rgba(${rgb}, ${alpha.toFixed(3)})`;
            ctx.beginPath();
            ctx.roundRect(x, y, barW, segH, 2);
            ctx.fill();
          }
        }
      }
      rafId = requestAnimationFrame(draw);
    };

    rafId = requestAnimationFrame(draw);

    return () => {
      cancelAnimationFrame(rafId);
      window.removeEventListener("resize", resize);
    };
  }, [seedKey]);

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      className="pointer-events-none fixed inset-x-0 bottom-0 h-[34vh] w-full z-[15]"
    />
  );
};
