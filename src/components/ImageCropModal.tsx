import React, { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Check, Crop, RotateCcw, X, ZoomIn, ZoomOut } from "lucide-react";

import type { ClipboardImage } from "../types/music";
import { blobToClipboardImage } from "../lib/api";

interface ImageCropModalProps {
  image: ClipboardImage;
  title?: string;
  onConfirm: (cropped: ClipboardImage) => void;
  onCancel: () => void;
}

const VIEWPORT_SIZE = 288;
const OUTPUT_SIZE = 640;

export const ImageCropModal: React.FC<ImageCropModalProps> = ({
  image,
  title = "Crop Cover Image",
  onConfirm,
  onCancel,
}) => {
  const [naturalSize, setNaturalSize] = useState<{ w: number; h: number } | null>(null);
  const [zoom, setZoom] = useState(1);
  const [offset, setOffset] = useState<{ x: number; y: number }>({ x: 0, y: 0 });
  const [dragging, setDragging] = useState(false);
  const [applying, setApplying] = useState(false);
  const dragStartRef = useRef<{ x: number; y: number; origX: number; origY: number } | null>(
    null
  );
  const imgRef = useRef<HTMLImageElement | null>(null);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") onCancel();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onCancel]);

  // Compute displayed image dimensions so at zoom = 1 it covers the square viewport completely
  const baseScale = naturalSize
    ? Math.max(VIEWPORT_SIZE / naturalSize.w, VIEWPORT_SIZE / naturalSize.h)
    : 1;
  const dispW = naturalSize ? naturalSize.w * baseScale * zoom : VIEWPORT_SIZE;
  const dispH = naturalSize ? naturalSize.h * baseScale * zoom : VIEWPORT_SIZE;

  const clampOffset = (nx: number, ny: number, z = zoom) => {
    if (!naturalSize) return { x: 0, y: 0 };
    const w = naturalSize.w * baseScale * z;
    const h = naturalSize.h * baseScale * z;
    const maxX = Math.max(0, (w - VIEWPORT_SIZE) / 2);
    const maxY = Math.max(0, (h - VIEWPORT_SIZE) / 2);
    return {
      x: Math.min(maxX, Math.max(-maxX, nx)),
      y: Math.min(maxY, Math.max(-maxY, ny)),
    };
  };

  const handleZoomChange = (nextZoom: number) => {
    const clamped = Math.min(3.5, Math.max(1, nextZoom));
    setZoom(clamped);
    setOffset((prev) => clampOffset(prev.x, prev.y, clamped));
  };

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    e.currentTarget.setPointerCapture(e.pointerId);
    setDragging(true);
    dragStartRef.current = {
      x: e.clientX,
      y: e.clientY,
      origX: offset.x,
      origY: offset.y,
    };
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!dragging || !dragStartRef.current) return;
    const dx = e.clientX - dragStartRef.current.x;
    const dy = e.clientY - dragStartRef.current.y;
    setOffset(clampOffset(dragStartRef.current.origX + dx, dragStartRef.current.origY + dy));
  };

  const handlePointerUp = () => {
    setDragging(false);
    dragStartRef.current = null;
  };

  const handleWheel = (e: React.WheelEvent<HTMLDivElement>) => {
    e.preventDefault();
    const delta = e.deltaY < 0 ? 0.12 : -0.12;
    handleZoomChange(zoom + delta);
  };

  const handleApplyCrop = async () => {
    const imgEl = imgRef.current;
    if (!imgEl || !naturalSize || applying) return;
    setApplying(true);
    try {
      const canvas = document.createElement("canvas");
      canvas.width = OUTPUT_SIZE;
      canvas.height = OUTPUT_SIZE;
      const ctx = canvas.getContext("2d");
      if (!ctx) {
        onConfirm(image);
        return;
      }

      // Map the visible square viewport back into natural image pixel coordinates
      const totalScale = baseScale * zoom;
      const imgLeftInViewport = (VIEWPORT_SIZE - dispW) / 2 + offset.x;
      const imgTopInViewport = (VIEWPORT_SIZE - dispH) / 2 + offset.y;

      const srcX = Math.max(0, -imgLeftInViewport / totalScale);
      const srcY = Math.max(0, -imgTopInViewport / totalScale);
      const srcW = Math.min(naturalSize.w - srcX, VIEWPORT_SIZE / totalScale);
      const srcH = Math.min(naturalSize.h - srcY, VIEWPORT_SIZE / totalScale);

      ctx.imageSmoothingEnabled = true;
      ctx.imageSmoothingQuality = "high";
      ctx.drawImage(imgEl, srcX, srcY, srcW, srcH, 0, 0, OUTPUT_SIZE, OUTPUT_SIZE);

      const blob = await new Promise<Blob | null>((resolve) =>
        canvas.toBlob(resolve, "image/jpeg", 0.92)
      );
      if (!blob) {
        onConfirm(image);
        return;
      }
      const cropped = await blobToClipboardImage(blob);
      onConfirm(cropped);
    } finally {
      setApplying(false);
    }
  };

  return createPortal(
    <div
      className="fixed inset-0 z-[120] bg-black/80 backdrop-blur-md flex items-center justify-center p-4"
      onClick={onCancel}
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className="animate-pop-in w-full max-w-md rounded-2xl bg-[#101218] border border-slate-700/80 shadow-2xl shadow-black/80 overflow-hidden flex flex-col"
      >
        {/* Header */}
        <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Crop className="w-4 h-4 text-[#EDE2CF]" />
            <h3 className="text-sm font-semibold text-white">{title}</h3>
          </div>
          <button
            type="button"
            onClick={onCancel}
            className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800 transition-colors cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Square Crop Viewport */}
        <div className="p-5 flex flex-col items-center gap-4 bg-[#0a0c10]">
          <div
            onPointerDown={handlePointerDown}
            onPointerMove={handlePointerMove}
            onPointerUp={handlePointerUp}
            onPointerCancel={handlePointerUp}
            onWheel={handleWheel}
            style={{ width: VIEWPORT_SIZE, height: VIEWPORT_SIZE }}
            className={`relative rounded-xl overflow-hidden bg-slate-950 border-2 border-[#EDE2CF]/70 shadow-xl select-none touch-none ${
              dragging ? "cursor-grabbing" : "cursor-grab"
            }`}
          >
            <img
              ref={imgRef}
              src={image.previewUrl}
              alt="Crop preview"
              draggable={false}
              onLoad={(e) => {
                const el = e.currentTarget;
                setNaturalSize({ w: el.naturalWidth || 1, h: el.naturalHeight || 1 });
                setZoom(1);
                setOffset({ x: 0, y: 0 });
              }}
              style={{
                width: `${dispW}px`,
                height: `${dispH}px`,
                maxWidth: "none",
                maxHeight: "none",
                transform: `translate(${(VIEWPORT_SIZE - dispW) / 2 + offset.x}px, ${
                  (VIEWPORT_SIZE - dispH) / 2 + offset.y
                }px)`,
              }}
              className="pointer-events-none select-none block"
            />

            {/* Subtle 3x3 Rule-of-Thirds Grid */}
            <div className="pointer-events-none absolute inset-0">
              <div className="absolute left-1/3 top-0 bottom-0 w-px bg-white/20" />
              <div className="absolute left-2/3 top-0 bottom-0 w-px bg-white/20" />
              <div className="absolute top-1/3 left-0 right-0 h-px bg-white/20" />
              <div className="absolute top-2/3 left-0 right-0 h-px bg-white/20" />
            </div>
          </div>

          {/* Zoom Controls */}
          <div className="w-full max-w-[288px] space-y-1.5">
            <div className="flex items-center gap-2.5">
              <button
                type="button"
                onClick={() => handleZoomChange(zoom - 0.2)}
                className="p-1.5 rounded-lg bg-slate-900 border border-slate-800 text-slate-300 hover:text-white hover:bg-slate-800 cursor-pointer"
                title="Zoom out"
              >
                <ZoomOut className="w-3.5 h-3.5" />
              </button>
              <input
                type="range"
                min={1}
                max={3.5}
                step={0.02}
                value={zoom}
                onChange={(e) => handleZoomChange(Number(e.target.value))}
                className="flex-1 accent-[#EDE2CF] cursor-pointer"
                aria-label="Zoom"
              />
              <button
                type="button"
                onClick={() => handleZoomChange(zoom + 0.2)}
                className="p-1.5 rounded-lg bg-slate-900 border border-slate-800 text-slate-300 hover:text-white hover:bg-slate-800 cursor-pointer"
                title="Zoom in"
              >
                <ZoomIn className="w-3.5 h-3.5" />
              </button>
              <button
                type="button"
                onClick={() => {
                  setZoom(1);
                  setOffset({ x: 0, y: 0 });
                }}
                className="p-1.5 rounded-lg bg-slate-900 border border-slate-800 text-slate-300 hover:text-white hover:bg-slate-800 cursor-pointer"
                title="Reset crop"
              >
                <RotateCcw className="w-3.5 h-3.5" />
              </button>
            </div>
            <p className="text-[11px] text-slate-400 text-center">
              Drag image to reposition · Scroll or slide to zoom
            </p>
          </div>
        </div>

        {/* Footer Actions */}
        <div className="px-5 py-3.5 border-t border-slate-800 bg-[#101218] flex items-center justify-between gap-2">
          <button
            type="button"
            onClick={() => onConfirm(image)}
            className="px-3 py-1.5 rounded-lg text-xs text-slate-300 hover:text-white hover:bg-slate-800 transition-colors cursor-pointer"
          >
            Use Original
          </button>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={onCancel}
              className="px-3 py-1.5 rounded-lg text-xs text-slate-400 hover:text-white hover:bg-slate-800 transition-colors cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="button"
              disabled={applying || !naturalSize}
              onClick={() => void handleApplyCrop()}
              className="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-lg text-xs font-semibold bg-[#EDE2CF] hover:bg-white text-[#0A0C10] no-text-shadow disabled:opacity-50 transition-colors cursor-pointer"
            >
              <Check className="w-3.5 h-3.5" />
              <span>{applying ? "Cropping..." : "Apply Crop"}</span>
            </button>
          </div>
        </div>
      </div>
    </div>,
    document.body
  );
};
