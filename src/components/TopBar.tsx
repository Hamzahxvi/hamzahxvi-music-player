import React, { useEffect, useRef } from "react";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { motion } from "motion/react";
import { ChevronLeft, ChevronRight, Search, X } from "lucide-react";

import { MOTION_PRESS } from "../lib/motion";

interface TopBarProps {
  title: string;
  subtitle: string;
  canGoBack: boolean;
  canGoForward: boolean;
  onGoBack: () => void;
  onGoForward: () => void;
  searchQuery: string;
  onSearchChange: (q: string) => void;
  onSubmitLink?: (url: string) => void;
  selectedCount: number;
}

export const TopBar: React.FC<TopBarProps> = ({
  canGoBack,
  canGoForward,
  onGoBack,
  onGoForward,
  searchQuery,
  onSearchChange,
  onSubmitLink,
  selectedCount,
}) => {
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "f") {
        e.preventDefault();
        inputRef.current?.focus();
        inputRef.current?.select();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, []);

  const handleSearchKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === "Enter") {
      const trimmed = searchQuery.trim();
      if (/^https?:\/\//i.test(trimmed) && onSubmitLink) {
        e.preventDefault();
        onSubmitLink(trimmed);
      }
    }
  };

  const handleDoubleClickDrag = () => {
    getCurrentWindow().toggleMaximize().catch(() => {});
  };

  return (
    <header className="pointer-events-none absolute top-0 left-0 right-0 z-30 h-10 pt-0 px-0 flex items-center justify-between gap-3 select-none">
      {/* Left: Frosted Back / Forward Pill (< | >) flush with sidebar top edge */}
      <div
        data-tauri-drag-region
        onDoubleClick={handleDoubleClickDrag}
        className="pointer-events-auto flex-1 h-full flex items-center gap-2 min-w-0"
      >
        <div className="h-10 inline-flex items-center rounded-full glass-pill px-1 shrink-0">
          <motion.button
            whileTap={canGoBack ? { scale: 0.9 } : undefined}
            transition={MOTION_PRESS}
            type="button"
            disabled={!canGoBack}
            onClick={onGoBack}
            className="h-8 w-8 rounded-full flex items-center justify-center text-slate-200 hover:bg-white/[0.12] disabled:text-slate-600 disabled:hover:bg-transparent transition-colors cursor-pointer disabled:cursor-default"
            title="Back"
            aria-label="Go back"
          >
            <ChevronLeft className="w-4 h-4" />
          </motion.button>
          <span className="w-px h-4 bg-white/15 shrink-0" />
          <motion.button
            whileTap={canGoForward ? { scale: 0.9 } : undefined}
            transition={MOTION_PRESS}
            type="button"
            disabled={!canGoForward}
            onClick={onGoForward}
            className="h-8 w-8 rounded-full flex items-center justify-center text-slate-200 hover:bg-white/[0.12] disabled:text-slate-600 disabled:hover:bg-transparent transition-colors cursor-pointer disabled:cursor-default"
            title="Forward"
            aria-label="Go forward"
          >
            <ChevronRight className="w-4 h-4" />
          </motion.button>
        </div>

        {selectedCount > 1 && (
          <span className="px-3 py-1 rounded-full text-[11px] font-semibold glass-pill text-white shrink-0">
            {selectedCount} selected
          </span>
        )}
      </div>

      {/* Center: Floating Frosted Pill Search Bar (h-10 flush with top baseline) */}
      <div className="pointer-events-auto relative w-full max-w-[390px] h-10 flex items-center">
        <Search className="w-3.5 h-3.5 text-slate-300/80 absolute left-3.5 top-1/2 -translate-y-1/2 z-10 pointer-events-none" />
        <input
          ref={inputRef}
          type="text"
          value={searchQuery}
          onChange={(e) => onSearchChange(e.target.value)}
          onKeyDown={handleSearchKeyDown}
          placeholder="Search songs, artists, or paste a link"
          className="w-full h-10 pl-9 pr-8 text-xs glass-pill rounded-full text-slate-100 placeholder-slate-400/85 focus:outline-none focus:border-white/30 transition-colors"
        />
        {searchQuery && (
          <button
            type="button"
            onClick={() => onSearchChange("")}
            className="absolute right-2.5 top-1/2 -translate-y-1/2 z-10 text-slate-400 hover:text-white p-0.5 cursor-pointer"
            title="Clear search"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        )}
      </div>

      {/* Right: Open Drag Spacer */}
      <div
        data-tauri-drag-region
        onDoubleClick={handleDoubleClickDrag}
        className="pointer-events-auto flex-1 h-full min-w-[16px]"
      />
    </header>
  );
};
