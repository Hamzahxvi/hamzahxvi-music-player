import React, { useEffect, useRef, useState } from "react";
import { Palette, PanelRight, RefreshCw, Search, X } from "lucide-react";

import { OLD_MONEY_THEMES, type OldMoneyThemeId } from "../lib/theme";

interface TopBarProps {
  title: string;
  subtitle: string;
  searchQuery: string;
  onSearchChange: (q: string) => void;
  isScanning: boolean;
  onRescan: () => void;
  themeId: OldMoneyThemeId;
  onSelectTheme: (id: OldMoneyThemeId) => void;
  lyricsPanelOpen: boolean;
  onToggleLyricsPanel: () => void;
  selectedCount: number;
}

export const TopBar: React.FC<TopBarProps> = ({
  title,
  subtitle,
  searchQuery,
  onSearchChange,
  isScanning,
  onRescan,
  themeId,
  onSelectTheme,
  lyricsPanelOpen,
  onToggleLyricsPanel,
  selectedCount,
}) => {
  const inputRef = useRef<HTMLInputElement>(null);
  const paletteRef = useRef<HTMLDivElement>(null);
  const [paletteOpen, setPaletteOpen] = useState(false);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "f") {
        e.preventDefault();
        inputRef.current?.focus();
        inputRef.current?.select();
      } else if (e.key === "Escape") {
        setPaletteOpen(false);
      }
    };
    const onMouseDown = (e: MouseEvent) => {
      if (paletteRef.current && !paletteRef.current.contains(e.target as Node)) {
        setPaletteOpen(false);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    window.addEventListener("mousedown", onMouseDown);
    return () => {
      window.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("mousedown", onMouseDown);
    };
  }, []);

  return (
    <header className="h-14 px-5 border-b border-slate-800/80 bg-slate-950/90 grid grid-cols-[1fr_minmax(220px,360px)_1fr] items-center gap-4 shrink-0">
      {/* Left: Editorial View Title */}
      <div className="min-w-0">
        <div className="flex items-center gap-2.5">
          <h2 className="font-editorial text-base font-normal text-slate-100 truncate">
            {title}
          </h2>
          {selectedCount > 1 && (
            <span className="px-2 py-0.5 rounded-full text-[11px] font-medium bg-teal-500/15 text-teal-300 border border-teal-500/30 shrink-0">
              {selectedCount} selected
            </span>
          )}
        </div>
        <p className="text-[11px] text-slate-500 truncate">{subtitle}</p>
      </div>

      {/* Middle: Centered Search Bar */}
      <div className="relative w-full">
        <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
        <input
          ref={inputRef}
          type="text"
          value={searchQuery}
          onChange={(e) => onSearchChange(e.target.value)}
          placeholder="Search title, artist, album..."
          className="w-full pl-8 pr-7 py-1.5 text-xs bg-slate-900 border border-slate-800 rounded-md text-slate-100 placeholder-slate-500 focus:outline-none focus:border-teal-500/60 transition-colors"
        />
        {searchQuery && (
          <button
            type="button"
            onClick={() => onSearchChange("")}
            className="absolute right-2 top-1/2 -translate-y-1/2 text-slate-500 hover:text-slate-200 p-0.5 cursor-pointer"
            title="Clear filter"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        )}
      </div>

      {/* Right: Theme Palette, Rescan & Right Lyrics Panel Toggle */}
      <div className="flex items-center justify-end gap-2 shrink-0">
        <div ref={paletteRef} className="relative">
          <button
            type="button"
            onClick={() => setPaletteOpen((o) => !o)}
            className={`p-2 rounded-md border transition-colors cursor-pointer ${
              paletteOpen
                ? "bg-teal-500/15 border-teal-500/40 text-teal-300"
                : "border-slate-800 bg-slate-900 text-slate-400 hover:text-teal-300 hover:border-slate-700"
            }`}
            title="Change Old Money background colour"
          >
            <Palette className="w-3.5 h-3.5" />
          </button>

          {paletteOpen && (
            <div className="absolute right-0 mt-2 w-52 rounded-xl bg-slate-900 border border-slate-800 shadow-2xl shadow-black/70 p-2 z-50 space-y-1">
              <div className="px-2 py-1 text-[10px] font-semibold uppercase tracking-wider text-slate-500">
                Old Money Background
              </div>
              {OLD_MONEY_THEMES.map((opt) => {
                const active = opt.id === themeId;
                return (
                  <button
                    key={opt.id}
                    type="button"
                    onClick={() => {
                      onSelectTheme(opt.id);
                      setPaletteOpen(false);
                    }}
                    className={`w-full flex items-center gap-2.5 px-2.5 py-1.5 rounded-lg text-xs transition-colors cursor-pointer ${
                      active
                        ? "bg-teal-500/15 text-slate-100 font-semibold"
                        : "text-slate-300 hover:bg-slate-800"
                    }`}
                  >
                    <span
                      className="w-3.5 h-3.5 rounded-full border border-slate-500/60 shrink-0"
                      style={{ backgroundColor: opt.swatch }}
                    />
                    <span className="flex-1 text-left">{opt.label}</span>
                  </button>
                );
              })}
            </div>
          )}
        </div>

        <button
          type="button"
          onClick={onRescan}
          disabled={isScanning}
          className="p-2 rounded-md border border-slate-800 bg-slate-900 text-slate-400 hover:text-slate-100 hover:border-slate-700 transition-colors disabled:opacity-50 cursor-pointer"
          title="Rescan music folders"
        >
          <RefreshCw
            className={`w-3.5 h-3.5 ${isScanning ? "animate-spin text-teal-400" : ""}`}
          />
        </button>

        <button
          type="button"
          onClick={onToggleLyricsPanel}
          className={`p-2 rounded-md border transition-colors cursor-pointer ${
            lyricsPanelOpen
              ? "bg-teal-500/15 border-teal-500/40 text-teal-300"
              : "bg-slate-900 border-slate-800 text-slate-400 hover:text-slate-100 hover:border-slate-700"
          }`}
          title={lyricsPanelOpen ? "Hide Lyrics panel" : "Show Lyrics panel"}
        >
          <PanelRight className="w-3.5 h-3.5" />
        </button>
      </div>
    </header>
  );
};
