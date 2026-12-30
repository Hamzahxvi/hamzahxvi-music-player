import React, { useEffect, useRef } from "react";
import { PanelRight, Search, X } from "lucide-react";

interface TopBarProps {
  title: string;
  subtitle: string;
  searchQuery: string;
  onSearchChange: (q: string) => void;
  onSubmitLink?: (url: string) => void;
  lyricsPanelOpen: boolean;
  onToggleLyricsPanel: () => void;
  selectedCount: number;
}

export const TopBar: React.FC<TopBarProps> = ({
  title,
  subtitle,
  searchQuery,
  onSearchChange,
  onSubmitLink,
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

  const handleSearchKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === "Enter") {
      const trimmed = searchQuery.trim();
      if (/^https?:\/\//i.test(trimmed) && onSubmitLink) {
        e.preventDefault();
        onSubmitLink(trimmed);
      }
    }
  };

  return (
    <header className="h-14 px-5 border-b border-white/10 bg-[var(--app-panel)] grid grid-cols-[1fr_minmax(240px,400px)_1fr] items-center gap-4 shrink-0">
      {/* Left: View Title */}
      <div className="min-w-0">
        <div className="flex items-center gap-2.5">
          <h2 className="font-editorial text-base font-bold text-slate-100 truncate">
            {title}
          </h2>
          {selectedCount > 1 && (
            <span className="px-2 py-0.5 rounded-full text-[11px] font-medium bg-[var(--app-accent-soft)] text-[var(--app-accent)] border border-[var(--app-accent)]/30 shrink-0">
              {selectedCount} selected
            </span>
          )}
        </div>
        <p className="text-[11px] text-slate-500 truncate">{subtitle}</p>
      </div>

      {/* Middle: Clean Pill Search Input */}
      <div className="relative w-full">
        <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
        <input
          ref={inputRef}
          type="text"
          value={searchQuery}
          onChange={(e) => onSearchChange(e.target.value)}
          onKeyDown={handleSearchKeyDown}
          placeholder="Search songs, artists, or paste a link"
          className="w-full pl-9 pr-8 py-2 text-xs bg-white/[0.05] hover:bg-white/[0.07] focus:bg-white/[0.08] border border-white/10 focus:border-[var(--app-accent)]/60 rounded-full text-slate-100 placeholder-slate-500 focus:outline-none transition-colors"
        />
        {searchQuery && (
          <button
            type="button"
            onClick={() => onSearchChange("")}
            className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-100 p-0.5 cursor-pointer"
            title="Clear search"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        )}
      </div>

      {/* Right: Lyrics / Right-Panel Toggle */}
      <div className="flex items-center justify-end gap-2 shrink-0">
        <button
          type="button"
          onClick={onToggleLyricsPanel}
          className={`p-2 rounded-full border transition-colors cursor-pointer ${
            lyricsPanelOpen
              ? "bg-[var(--app-accent-soft)] border-[var(--app-accent)]/40 text-[var(--app-accent)]"
              : "bg-white/[0.04] border-white/10 text-slate-400 hover:text-slate-100 hover:bg-white/[0.08]"
          }`}
          title={lyricsPanelOpen ? "Hide Lyrics panel" : "Show Lyrics panel"}
        >
          <PanelRight className="w-3.5 h-3.5" />
        </button>
      </div>
    </header>
  );
};
