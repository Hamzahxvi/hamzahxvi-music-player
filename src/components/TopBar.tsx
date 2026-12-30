import React, { useEffect, useRef, useState } from "react";
import { ChevronRight, PanelRight, RefreshCw, Search, Settings, X } from "lucide-react";

import pkg from "../../package.json";
import { api } from "../lib/api";

const APP_VERSION = pkg.version;

interface TopBarProps {
  title: string;
  subtitle: string;
  searchQuery: string;
  onSearchChange: (q: string) => void;
  lyricsPanelOpen: boolean;
  onToggleLyricsPanel: () => void;
  selectedCount: number;
}

export const TopBar: React.FC<TopBarProps> = ({
  title,
  subtitle,
  searchQuery,
  onSearchChange,
  lyricsPanelOpen,
  onToggleLyricsPanel,
  selectedCount,
}) => {
  const inputRef = useRef<HTMLInputElement>(null);
  const settingsRef = useRef<HTMLDivElement>(null);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [checkingUpdate, setCheckingUpdate] = useState(false);
  const [downloadingUpdate, setDownloadingUpdate] = useState(false);
  const [updateMsg, setUpdateMsg] = useState<string | null>(null);
  const [updateIsError, setUpdateIsError] = useState(false);
  const [updateDownloadUrl, setUpdateDownloadUrl] = useState<string | null>(null);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "f") {
        e.preventDefault();
        inputRef.current?.focus();
        inputRef.current?.select();
      } else if (e.key === "Escape") {
        setSettingsOpen(false);
      }
    };
    const onMouseDown = (e: MouseEvent) => {
      if (settingsRef.current && !settingsRef.current.contains(e.target as Node)) {
        setSettingsOpen(false);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    window.addEventListener("mousedown", onMouseDown);
    return () => {
      window.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("mousedown", onMouseDown);
    };
  }, []);

  const handleCheckForUpdates = async () => {
    setCheckingUpdate(true);
    setUpdateMsg(null);
    setUpdateIsError(false);
    setUpdateDownloadUrl(null);
    try {
      const res = await api.checkWindowsUpdate();
      if (res.updateAvailable) {
        setUpdateMsg(
          `New Windows version v${res.remoteVersion} is available (installed: v${res.currentVersion}).`
        );
        setUpdateDownloadUrl(res.downloadUrl);
      } else {
        setUpdateMsg(`You're up to date (v${res.currentVersion}).`);
      }
    } catch (err) {
      const detail = err instanceof Error ? err.message : String(err);
      setUpdateIsError(true);
      setUpdateMsg(`Update check failed: ${detail}`);
    } finally {
      setCheckingUpdate(false);
    }
  };

  const handleDownloadAndInstall = async () => {
    if (!updateDownloadUrl || downloadingUpdate) return;
    setDownloadingUpdate(true);
    setUpdateIsError(false);
    setUpdateMsg("Downloading Windows installer...");
    try {
      await api.downloadAndRunInstaller(updateDownloadUrl);
      setUpdateMsg("Installer launched! Follow the setup window to update.");
    } catch (err) {
      try {
        await api.openExternalUrl(updateDownloadUrl);
        setUpdateMsg("Opened installer download in your browser.");
      } catch {
        const detail = err instanceof Error ? err.message : String(err);
        setUpdateIsError(true);
        setUpdateMsg(`Download failed: ${detail}`);
      }
    } finally {
      setDownloadingUpdate(false);
    }
  };

  return (
    <header className="h-14 px-5 border-b border-white/10 bg-[#121212] grid grid-cols-[1fr_minmax(220px,360px)_1fr] items-center gap-4 shrink-0">
      {/* Left: View Title */}
      <div className="min-w-0">
        <div className="flex items-center gap-2.5">
          <h2 className="font-editorial text-base font-bold text-slate-100 truncate">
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
          className="w-full pl-8 pr-7 py-1.5 text-xs bg-[#1F1F1F] border border-white/10 rounded-full text-slate-100 placeholder-slate-500 focus:outline-none focus:border-teal-500/70 transition-colors"
        />
        {searchQuery && (
          <button
            type="button"
            onClick={() => onSearchChange("")}
            className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-500 hover:text-slate-200 p-0.5 cursor-pointer"
            title="Clear filter"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        )}
      </div>

      {/* Right: Settings Menu & Lyrics Panel Toggle */}
      <div className="flex items-center justify-end gap-2 shrink-0">
        <div ref={settingsRef} className="relative">
          <button
            type="button"
            onClick={() => setSettingsOpen((o) => !o)}
            className={`p-2 rounded-lg border transition-colors cursor-pointer ${
              settingsOpen
                ? "bg-teal-500/15 border-teal-500/40 text-teal-400"
                : "border-white/10 bg-[#1F1F1F] text-slate-400 hover:text-slate-100 hover:border-white/20"
            }`}
            title="Settings"
          >
            <Settings className="w-3.5 h-3.5" />
          </button>

          {settingsOpen && (
            <div className="animate-pop-in absolute right-0 mt-2 w-[300px] rounded-xl bg-[#1F1F1F] border border-white/10 shadow-2xl shadow-black/80 p-3 z-50 space-y-2 text-[#FAF9FF]">
              <button
                type="button"
                disabled={checkingUpdate}
                onClick={handleCheckForUpdates}
                className="w-full flex items-center gap-3 px-3 py-2.5 rounded-lg bg-white/[0.05] hover:bg-white/[0.1] border border-white/10 transition-colors active:scale-[0.98] cursor-pointer disabled:opacity-55 text-left"
              >
                <span className="w-9 h-9 rounded-lg bg-white/[0.07] border border-white/10 flex items-center justify-center shrink-0">
                  <RefreshCw
                    className={`w-4 h-4 text-[#1ED760] ${checkingUpdate ? "animate-spin" : ""}`}
                  />
                </span>
                <span className="flex-1 min-w-0">
                  <span className="block text-xs font-bold text-[#FAF9FF]">
                    {checkingUpdate ? "Checking for Updates..." : "Check for Updates"}
                  </span>
                  <span className="block text-[11px] text-[#B9B7CB]">
                    Version {APP_VERSION}
                  </span>
                </span>
                <ChevronRight className="w-4 h-4 text-[#9896AF] shrink-0" />
              </button>
              {updateMsg && (
                <p
                  className={`px-2 text-[11px] leading-relaxed ${
                    updateIsError ? "text-[#FF83AC]" : "text-[#B9B7CB]"
                  }`}
                >
                  {updateMsg}
                </p>
              )}
              {updateDownloadUrl && (
                <button
                  type="button"
                  disabled={downloadingUpdate}
                  onClick={handleDownloadAndInstall}
                  className="w-full text-center px-3 py-2 rounded-full text-xs font-bold bg-[#1ED760] text-black hover:bg-[#3be477] transition-colors active:scale-[0.98] cursor-pointer disabled:opacity-60"
                >
                  {downloadingUpdate ? "Downloading Installer..." : "Download & Install Update"}
                </button>
              )}
            </div>
          )}
        </div>

        <button
          type="button"
          onClick={onToggleLyricsPanel}
          className={`p-2 rounded-lg border transition-colors cursor-pointer ${
            lyricsPanelOpen
              ? "bg-teal-500/15 border-teal-500/40 text-teal-400"
              : "bg-[#1F1F1F] border-white/10 text-slate-400 hover:text-slate-100 hover:border-white/20"
          }`}
          title={lyricsPanelOpen ? "Hide Lyrics panel" : "Show Lyrics panel"}
        >
          <PanelRight className="w-3.5 h-3.5" />
        </button>
      </div>
    </header>
  );
};
