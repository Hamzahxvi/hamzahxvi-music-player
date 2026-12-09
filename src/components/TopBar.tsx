import React, { useEffect, useRef, useState } from "react";
import { Check, ChevronRight, PanelRight, RefreshCw, Search, Settings, X } from "lucide-react";

import { isGlacialCadenceTheme, OLD_MONEY_THEMES, type OldMoneyThemeId } from "../lib/theme";
import { api } from "../lib/api";

const APP_VERSION = "0.6.8";

function isRemoteNewer(remote: string, current: string): boolean {
  const r = remote.replace(/^v/i, "").split(".").map((n) => parseInt(n, 10) || 0);
  const c = current.replace(/^v/i, "").split(".").map((n) => parseInt(n, 10) || 0);
  const len = Math.max(r.length, c.length);
  for (let i = 0; i < len; i++) {
    const rv = r[i] ?? 0;
    const cv = c[i] ?? 0;
    if (rv > cv) return true;
    if (rv < cv) return false;
  }
  return false;
}

interface TopBarProps {
  title: string;
  subtitle: string;
  searchQuery: string;
  onSearchChange: (q: string) => void;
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
  themeId,
  onSelectTheme,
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
    setUpdateDownloadUrl(null);
    try {
      const resp = await fetch(
        "https://api.github.com/repos/Hamzahxvi/hamzahxvi-music-player/releases/latest",
        { headers: { Accept: "application/vnd.github+json" } }
      );
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      const data = await resp.json();
      const body: string = data.body || "";
      const winMatch = body.match(/windows_version_name:\s*([^\s\r\n]+)/i);
      const remoteVer = winMatch?.[1] || APP_VERSION;
      const winAsset = (data.assets || []).find((a: { name?: string }) =>
        a.name?.toLowerCase().endsWith("-setup.exe")
      );
      if (isRemoteNewer(remoteVer, APP_VERSION)) {
        setUpdateMsg(`New Windows version v${remoteVer} is available!`);
        setUpdateDownloadUrl(
          winAsset?.browser_download_url ||
            "https://github.com/Hamzahxvi/hamzahxvi-music-player/releases/latest/download/hamzahxvi-music-player-windows-setup.exe"
        );
      } else {
        setUpdateMsg(`You're up to date (v${APP_VERSION}).`);
      }
    } catch {
      setUpdateMsg("Could not reach GitHub Releases. Check your connection.");
    } finally {
      setCheckingUpdate(false);
    }
  };

  const handleDownloadAndInstall = async () => {
    if (!updateDownloadUrl || downloadingUpdate) return;
    setDownloadingUpdate(true);
    setUpdateMsg("Downloading Windows installer...");
    try {
      await api.downloadAndRunInstaller(updateDownloadUrl);
      setUpdateMsg("Installer launched! Follow the setup window to update.");
    } catch {
      try {
        await api.openExternalUrl(updateDownloadUrl);
        setUpdateMsg("Opened installer download in your browser.");
      } catch {
        setUpdateMsg("Download failed. Check your connection and try again.");
      }
    } finally {
      setDownloadingUpdate(false);
    }
  };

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

      {/* Right: Glacial Status Pill + Single Settings Menu & Lyrics Panel Toggle */}
      <div className="flex items-center justify-end gap-2 shrink-0">
        {isGlacialCadenceTheme(themeId) && (
          <div className="hidden xl:inline-flex items-center gap-1.5 px-2.5 py-1 rounded border border-[#A5D8FF]/30 bg-[#162338]/90 text-[10px] font-semibold tracking-[0.12em] uppercase text-[#B8E1FF] shadow-[0_0_12px_rgba(136,204,241,0.18)]">
            <span className="inline-block w-1.5 h-1.5 rotate-45 bg-[#88CCF1]" />
            <span>CRYO RESONANCE · HI-RES</span>
          </div>
        )}
        <div ref={settingsRef} className="relative">
          <button
            type="button"
            onClick={() => setSettingsOpen((o) => !o)}
            className={`p-2 rounded-md border transition-colors cursor-pointer ${
              settingsOpen
                ? "bg-teal-500/15 border-teal-500/40 text-teal-300"
                : "border-slate-800 bg-slate-900 text-slate-400 hover:text-teal-300 hover:border-slate-700"
            }`}
            title="Settings"
          >
            <Settings className="w-3.5 h-3.5" />
          </button>

          {settingsOpen && (
            <div className="animate-pop-in absolute right-0 mt-2 w-[312px] rounded-2xl bg-[#0B0D12]/96 backdrop-blur-2xl border border-white/14 shadow-2xl shadow-black/80 p-3.5 z-50 space-y-3 text-white">
              {/* Completely label-free combined swatch grid (Dynamic + Gradients + Glacial + Comic Ink + Solid Colors) */}
              <div className="rounded-2xl bg-black/55 border border-white/10 p-3">
                <div className="grid grid-cols-5 gap-2.5 justify-items-center">
                  {OLD_MONEY_THEMES.map((opt) => {
                    const active = opt.id === themeId;
                    return (
                      <button
                        key={opt.id}
                        type="button"
                        onClick={() => onSelectTheme(opt.id)}
                        aria-label={opt.label}
                        className={`relative w-9 h-9 rounded-full flex items-center justify-center transition-transform duration-150 hover:scale-110 active:scale-95 cursor-pointer ${
                          active
                            ? "ring-2 ring-[#EDE2CF] ring-offset-2 ring-offset-[#0B0D12] scale-105"
                            : "border border-white/25"
                        }`}
                        style={{ background: opt.swatch }}
                      >
                        {active && (
                          <Check
                            className={`w-4 h-4 stroke-[3] ${
                              opt.isLight ? "text-[#0A0C10]" : "text-white"
                            }`}
                          />
                        )}
                      </button>
                    );
                  })}
                </div>
              </div>

              <div className="border-t border-white/10 pt-3 space-y-2">
                <button
                  type="button"
                  disabled={checkingUpdate}
                  onClick={handleCheckForUpdates}
                  className="w-full flex items-center gap-3 px-3 py-2.5 rounded-2xl bg-white/[0.05] hover:bg-white/[0.1] border border-white/10 transition-all active:scale-[0.98] cursor-pointer disabled:opacity-55 text-left"
                >
                  <span className="w-9 h-9 rounded-xl bg-white/[0.08] border border-white/10 flex items-center justify-center shrink-0">
                    <RefreshCw
                      className={`w-4 h-4 text-[#EDE2CF] ${checkingUpdate ? "animate-spin" : ""}`}
                    />
                  </span>
                  <span className="flex-1 min-w-0">
                    <span className="block text-xs font-bold text-white">
                      {checkingUpdate ? "Checking for Updates..." : "Check for Updates"}
                    </span>
                    <span className="block text-[11px] text-white/55">
                      Version {APP_VERSION}
                    </span>
                  </span>
                  <ChevronRight className="w-4 h-4 text-white/45 shrink-0" />
                </button>
                {updateMsg && (
                  <p className="px-2 text-[11px] text-white/80">{updateMsg}</p>
                )}
                {updateDownloadUrl && (
                  <button
                    type="button"
                    disabled={downloadingUpdate}
                    onClick={handleDownloadAndInstall}
                    className="w-full text-center px-3 py-2 rounded-xl text-xs font-bold bg-[#EDE2CF] text-[#0A0C10] no-text-shadow hover:bg-white transition-all active:scale-[0.98] cursor-pointer disabled:opacity-60"
                  >
                    {downloadingUpdate ? "Downloading Installer..." : "Download & Install Update"}
                  </button>
                )}
              </div>
            </div>
          )}
        </div>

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
