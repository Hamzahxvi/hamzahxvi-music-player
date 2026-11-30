import React, { useEffect, useRef } from "react";
import { FolderSync, PanelRight, RefreshCw, Search, X } from "lucide-react";

interface TopBarProps {
  title: string;
  subtitle: string;
  searchQuery: string;
  onSearchChange: (q: string) => void;
  isScanning: boolean;
  onRescan: () => void;
  onOpenSync: () => void;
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
  onOpenSync,
  lyricsPanelOpen,
  onToggleLyricsPanel,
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

  return (
    <header className="h-14 px-5 border-b border-slate-800/80 bg-slate-950/90 grid grid-cols-[1fr_minmax(220px,360px)_1fr] items-center gap-4 shrink-0">
      {/* Left: View Title */}
      <div className="min-w-0">
        <div className="flex items-center gap-2.5">
          <h2 className="text-sm font-semibold text-slate-100 truncate">{title}</h2>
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

      {/* Right: Sync, Rescan & Right Lyrics Panel Toggle */}
      <div className="flex items-center justify-end gap-2 shrink-0">
        <button
          type="button"
          onClick={onOpenSync}
          className="p-2 rounded-md border border-slate-800 bg-slate-900 text-slate-400 hover:text-teal-300 hover:border-slate-700 transition-colors cursor-pointer"
          title="Portable Library Sync (Export / Import hamzahxvi-sync.json)"
        >
          <FolderSync className="w-3.5 h-3.5" />
        </button>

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
