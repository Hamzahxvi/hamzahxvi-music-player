import React, { useEffect, useRef, useState } from "react";
import { Check, Download, PanelRight, Search, Settings, X } from "lucide-react";

import { OLD_MONEY_THEMES, type OldMoneyThemeId } from "../lib/theme";
import { api } from "../lib/api";

const APP_VERSION = "0.4.1";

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

      {/* Right: Single Settings Menu (Background Color + Check for Updates) & Lyrics Panel Toggle */}
      <div className="flex items-center justify-end gap-2 shrink-0">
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
            <div className="absolute right-0 mt-2 w-68 max-h-[78vh] overflow-y-auto rounded-2xl bg-[#0D1016]/95 backdrop-blur-xl border border-white/14 shadow-2xl shadow-black/80 p-3 z-50 space-y-2.5 text-white">
              {(
                [
                  { key: "dynamic", label: "Dynamic Background" },
                  { key: "gradient", label: "Smooth Gradient" },
                  { key: "solid", label: "Background Color" },
                ] as const
              ).map((group, groupIdx) => {
                const items = OLD_MONEY_THEMES.filter((t) => t.category === group.key);
                return (
                  <div
                    key={group.key}
                    className={groupIdx > 0 ? "border-t border-white/10 pt-2 space-y-1" : "space-y-1"}
                  >
                    <div className="px-2 py-0.5 text-[10px] font-bold uppercase tracking-wider text-white/60">
                      {group.label}
                    </div>
                    <div className="space-y-0.5">
                      {items.map((opt) => {
                        const active = opt.id === themeId;
                        return (
                          <button
                            key={opt.id}
                            type="button"
                            onClick={() => onSelectTheme(opt.id)}
                            className={`w-full flex items-center gap-2.5 px-2.5 py-1.5 rounded-xl text-xs transition-colors cursor-pointer ${
                              active
                                ? "bg-white/15 text-white font-semibold border border-white/20"
                                : "text-white/85 hover:bg-white/8 border border-transparent"
                            }`}
                          >
                            <span
                              className="w-4 h-4 rounded-full border border-white/35 shrink-0 shadow-sm"
                              style={{ background: opt.swatch }}
                            />
                            <span className="flex-1 text-left min-w-0">
                              <span className="block truncate">{opt.label}</span>
                              {opt.subtitle && (
                                <span className="block text-[10px] text-white/55 font-normal truncate">
                                  {opt.subtitle}
                                </span>
                              )}
                            </span>
                            {active && <Check className="w-3.5 h-3.5 text-[#EDE2CF] shrink-0" />}
                          </button>
                        );
                      })}
                    </div>
                  </div>
                );
              })}

              <div className="border-t border-white/10 pt-2.5 space-y-1.5">
                <div className="px-2 text-[10px] font-bold uppercase tracking-wider text-white/60">
                  App Updates (v{APP_VERSION})
                </div>
                <button
                  type="button"
                  disabled={checkingUpdate}
                  onClick={handleCheckForUpdates}
                  className="w-full flex items-center justify-center gap-1.5 px-2.5 py-1.5 rounded-xl text-xs bg-white/8 hover:bg-white/14 text-[#EDE2CF] border border-white/12 transition-colors cursor-pointer disabled:opacity-50"
                >
                  <Download className="w-3.5 h-3.5" />
                  <span>{checkingUpdate ? "Checking..." : "Check for Updates"}</span>
                </button>
                {updateMsg && (
                  <p className="px-2 text-[11px] text-white/80">{updateMsg}</p>
                )}
                {updateDownloadUrl && (
                  <button
                    type="button"
                    disabled={downloadingUpdate}
                    onClick={handleDownloadAndInstall}
                    className="w-full text-center px-2.5 py-1.5 rounded-xl text-xs font-semibold bg-[#EDE2CF] text-[#0A0C10] no-text-shadow hover:bg-white transition-colors cursor-pointer disabled:opacity-60"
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
