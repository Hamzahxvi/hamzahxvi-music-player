import React, { useEffect, useState } from "react";
import { createPortal } from "react-dom";
import {
  Check,
  ChevronRight,
  Palette,
  RefreshCw,
  Settings,
  Smartphone,
  X,
} from "lucide-react";

import pkg from "../../package.json";
import { api } from "../lib/api";
import { APP_THEMES, type AppThemeId } from "../lib/theme";

const APP_VERSION = pkg.version;

interface SettingsModalProps {
  themeId: AppThemeId;
  onSelectTheme: (id: AppThemeId) => void;
  onOpenSync: () => void;
  onClose: () => void;
}

export const SettingsModal: React.FC<SettingsModalProps> = ({
  themeId,
  onSelectTheme,
  onOpenSync,
  onClose,
}) => {
  const [checkingUpdate, setCheckingUpdate] = useState(false);
  const [downloadingUpdate, setDownloadingUpdate] = useState(false);
  const [updateMsg, setUpdateMsg] = useState<string | null>(null);
  const [updateIsError, setUpdateIsError] = useState(false);
  const [updateDownloadUrl, setUpdateDownloadUrl] = useState<string | null>(null);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [onClose]);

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

  return createPortal(
    <div
      className="fixed inset-0 z-[100] bg-black/70 flex items-center justify-center p-4"
      onClick={onClose}
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className="animate-pop-in w-full max-w-md rounded-2xl bg-[var(--app-panel)] border border-white/10 shadow-2xl shadow-black/80 overflow-hidden text-slate-100"
      >
        {/* Header */}
        <div className="px-5 py-4 border-b border-white/10 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <span className="w-7 h-7 rounded-lg bg-white/[0.06] border border-white/10 flex items-center justify-center">
              <Settings className="w-3.5 h-3.5 text-[var(--app-accent)]" />
            </span>
            <div>
              <h2 className="text-sm font-semibold text-slate-100">Settings</h2>
              <p className="text-[11px] text-slate-500">
                Appearance, device sync, and updates
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-full text-slate-400 hover:text-slate-100 hover:bg-white/[0.08] transition-colors cursor-pointer"
            title="Close settings"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Body */}
        <div className="p-5 space-y-5 max-h-[78vh] overflow-y-auto">
          {/* 1. Theme */}
          <section className="space-y-2.5">
            <div className="flex items-center gap-2 text-xs font-semibold text-slate-200">
              <Palette className="w-3.5 h-3.5 text-[var(--app-accent)]" />
              <span>Theme</span>
            </div>

            <div className="grid grid-cols-2 gap-2">
              {APP_THEMES.map((t) => {
                const active = t.id === themeId;
                return (
                  <button
                    key={t.id}
                    type="button"
                    onClick={() => onSelectTheme(t.id)}
                    className={`flex items-center gap-2.5 p-2.5 rounded-xl border text-left transition-colors cursor-pointer ${
                      active
                        ? "bg-white/[0.08] border-[var(--app-accent)]/60"
                        : "bg-white/[0.03] border-white/10 hover:bg-white/[0.06]"
                    }`}
                  >
                    <span
                      className="w-7 h-7 rounded-lg border border-white/15 shrink-0 flex items-center justify-center"
                      style={{ backgroundColor: t.panelHex }}
                    >
                      <span
                        className="w-2.5 h-2.5 rounded-full"
                        style={{ backgroundColor: t.accentHex }}
                      />
                    </span>
                    <span className="min-w-0 flex-1">
                      <span className="block text-xs font-semibold text-slate-100 truncate">
                        {t.name}
                      </span>
                      <span className="block text-[10px] text-slate-400 truncate">
                        {t.description}
                      </span>
                    </span>
                    {active && (
                      <Check className="w-3.5 h-3.5 text-[var(--app-accent)] shrink-0" />
                    )}
                  </button>
                );
              })}
            </div>
          </section>

          <div className="border-t border-white/10" />

          {/* 2. Sync with another device */}
          <section className="space-y-2">
            <button
              type="button"
              onClick={() => {
                onClose();
                onOpenSync();
              }}
              className="w-full flex items-center gap-3 px-3.5 py-3 rounded-xl bg-white/[0.04] hover:bg-white/[0.08] border border-white/10 transition-colors cursor-pointer text-left"
            >
              <span className="w-9 h-9 rounded-lg bg-white/[0.06] border border-white/10 flex items-center justify-center shrink-0">
                <Smartphone className="w-4 h-4 text-[var(--app-accent)]" />
              </span>
              <span className="flex-1 min-w-0">
                <span className="block text-xs font-semibold text-slate-100">
                  Sync with another device
                </span>
                <span className="block text-[11px] text-slate-400 truncate">
                  LAN Wi-Fi pairing, 4-digit PIN &amp; portable library backup
                </span>
              </span>
              <ChevronRight className="w-4 h-4 text-slate-500 shrink-0" />
            </button>

            {/* 3. Check for Updates */}
            <button
              type="button"
              disabled={checkingUpdate}
              onClick={handleCheckForUpdates}
              className="w-full flex items-center gap-3 px-3.5 py-3 rounded-xl bg-white/[0.04] hover:bg-white/[0.08] border border-white/10 transition-colors cursor-pointer disabled:opacity-55 text-left"
            >
              <span className="w-9 h-9 rounded-lg bg-white/[0.06] border border-white/10 flex items-center justify-center shrink-0">
                <RefreshCw
                  className={`w-4 h-4 text-[var(--app-accent)] ${
                    checkingUpdate ? "animate-spin" : ""
                  }`}
                />
              </span>
              <span className="flex-1 min-w-0">
                <span className="block text-xs font-semibold text-slate-100">
                  {checkingUpdate ? "Checking for Updates..." : "Check for Updates"}
                </span>
                <span className="block text-[11px] text-slate-400">
                  Version {APP_VERSION}
                </span>
              </span>
              <ChevronRight className="w-4 h-4 text-slate-500 shrink-0" />
            </button>

            {updateMsg && (
              <p
                className={`px-1 text-[11px] leading-relaxed ${
                  updateIsError ? "text-rose-400" : "text-slate-300"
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
                className="w-full text-center px-3 py-2 rounded-full text-xs font-bold bg-[var(--app-accent)] text-[var(--app-accent-fg)] hover:opacity-90 transition-opacity cursor-pointer disabled:opacity-60"
              >
                {downloadingUpdate
                  ? "Downloading Installer..."
                  : "Download & Install Update"}
              </button>
            )}
          </section>
        </div>
      </div>
    </div>,
    document.body
  );
};
