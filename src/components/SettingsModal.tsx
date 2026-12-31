import React, { useEffect, useState } from "react";
import { createPortal } from "react-dom";
import { motion } from "motion/react";
import {
  Check,
  ChevronRight,
  Download,
  Palette,
  RefreshCw,
  RotateCcw,
  Settings,
  Smartphone,
  Sparkles,
  X,
} from "lucide-react";

import pkg from "../../package.json";
import { api } from "../lib/api";
import {
  APP_THEMES,
  DEFAULT_GLASS_SETTINGS,
  GLASS_MODE_PRESETS,
  type AppThemeId,
  type GlassMode,
  type GlassSettings,
} from "../lib/theme";
import type { PendingUpdateInfo } from "./UpdateAvailableModal";

const APP_VERSION = pkg.version;

interface SettingsModalProps {
  themeId: AppThemeId;
  glassSettings: GlassSettings;
  availableUpdate?: PendingUpdateInfo | null;
  onSelectTheme: (id: AppThemeId) => void;
  onUpdateGlassSettings: (next: GlassSettings) => void;
  onOpenSync: () => void;
  onUpdateFound: (info: PendingUpdateInfo) => void;
  onInstallAvailableUpdate?: (info: PendingUpdateInfo) => void;
  onDismissAvailableUpdate?: () => void;
  onClose: () => void;
}

const GLASS_MODES: Array<{ id: GlassMode; label: string }> = [
  { id: "clear", label: "Clear" },
  { id: "default", label: "Default" },
  { id: "tinted", label: "Tinted" },
];

interface SliderSpec {
  key: keyof Omit<GlassSettings, "mode">;
  label: string;
  min: number;
  max: number;
  unit: string;
}

const SLIDER_SPECS: SliderSpec[] = [
  { key: "transparency", label: "Transparency", min: 0, max: 100, unit: "%" },
  { key: "blur", label: "Blur", min: 0, max: 100, unit: "%" },
  { key: "refraction", label: "Refraction", min: 0, max: 100, unit: "%" },
  { key: "edgeHighlights", label: "Edge highlights", min: 0, max: 100, unit: "%" },
  { key: "roundedCorners", label: "Rounded corners", min: 10, max: 26, unit: "px" },
];

export const SettingsModal: React.FC<SettingsModalProps> = ({
  themeId,
  glassSettings,
  availableUpdate = null,
  onSelectTheme,
  onUpdateGlassSettings,
  onOpenSync,
  onUpdateFound,
  onInstallAvailableUpdate,
  onDismissAvailableUpdate,
  onClose,
}) => {
  const [checkingUpdate, setCheckingUpdate] = useState(false);
  const [updateMsg, setUpdateMsg] = useState<string | null>(null);
  const [updateIsError, setUpdateIsError] = useState(false);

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
    try {
      const res = await api.checkWindowsUpdate();
      if (res.updateAvailable && res.downloadUrl) {
        onClose();
        onUpdateFound({
          remoteVersion: res.remoteVersion,
          currentVersion: res.currentVersion,
          downloadUrl: res.downloadUrl,
        });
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

  return createPortal(
    <motion.div
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      exit={{ opacity: 0 }}
      transition={{ duration: 0.16 }}
      className="fixed inset-0 z-[100] bg-black/60 flex items-center justify-center p-4"
      onClick={onClose}
    >
      <motion.div
        initial={{ opacity: 0, scale: 0.94, y: 12 }}
        animate={{ opacity: 1, scale: 1, y: 0 }}
        exit={{ opacity: 0, scale: 0.95, y: 8 }}
        transition={{ type: "spring", stiffness: 400, damping: 32 }}
        onClick={(e) => e.stopPropagation()}
        className="liquid-glass-popover w-full max-w-[480px] overflow-hidden text-slate-100"
      >
        {/* Header */}
        <div className="px-5 py-4 border-b border-white/10 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <span className="w-7 h-7 rounded-lg bg-white/[0.07] border border-white/10 flex items-center justify-center">
              <Settings className="w-3.5 h-3.5 text-[var(--app-accent)]" />
            </span>
            <div>
              <h2 className="text-sm font-semibold text-slate-100">Settings</h2>
              <p className="text-[11px] text-slate-400">
                Appearance, liquid glass, sync &amp; updates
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
        <div className="p-5 space-y-5 max-h-[80vh] overflow-y-auto">
          {/* Relocated App Update Glass Card (top of Settings — never intrudes on Home) */}
          {availableUpdate && (
            <div className="rounded-2xl bg-white/[0.08] border border-white/15 p-4 space-y-3 shadow-[inset_0_1px_0_rgba(255,255,255,0.22)]">
              <div className="flex items-start justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                  <span className="w-9 h-9 rounded-full bg-white/[0.14] border border-white/15 flex items-center justify-center shrink-0">
                    <Download className="w-4 h-4 text-white" />
                  </span>
                  <div className="min-w-0">
                    <p className="text-xs font-semibold text-white truncate">
                      Update Available · v{availableUpdate.remoteVersion}
                    </p>
                    <p className="text-[11px] text-slate-300/80">
                      Current: v{availableUpdate.currentVersion} · Ready to install
                    </p>
                  </div>
                </div>
                {onDismissAvailableUpdate && (
                  <button
                    type="button"
                    onClick={onDismissAvailableUpdate}
                    className="p-1 rounded-full text-slate-400 hover:text-white hover:bg-white/[0.1] transition-colors cursor-pointer shrink-0"
                    title="Dismiss"
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                )}
              </div>
              <button
                type="button"
                onClick={() => onInstallAvailableUpdate?.(availableUpdate)}
                className="w-full py-2 rounded-full text-xs font-semibold bg-white text-black hover:bg-white/90 active:scale-[0.98] transition-all cursor-pointer"
              >
                Update Now
              </button>
            </div>
          )}

          {/* 1. Appearance / Theme */}
          <section className="space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 text-xs font-semibold text-slate-200">
                <Palette className="w-3.5 h-3.5 text-[var(--app-accent)]" />
                <span>Appearance / Theme</span>
              </div>
              <button
                type="button"
                onClick={() => onUpdateGlassSettings({ ...DEFAULT_GLASS_SETTINGS })}
                className="inline-flex items-center gap-1 text-[11px] text-slate-400 hover:text-slate-100 transition-colors cursor-pointer"
                title="Reset all glass sliders to defaults"
              >
                <RotateCcw className="w-3 h-3" />
                <span>Reset glass</span>
              </button>
            </div>

            {/* Theme Presets */}
            <div className="grid grid-cols-2 gap-2">
              {APP_THEMES.map((t) => {
                const active = t.id === themeId;
                return (
                  <motion.button
                    key={t.id}
                    whileHover={{ scale: 1.015 }}
                    whileTap={{ scale: 0.985 }}
                    type="button"
                    onClick={() => onSelectTheme(t.id)}
                    className={`flex items-center gap-2.5 p-2.5 rounded-xl border text-left transition-colors cursor-pointer ${
                      active
                        ? "bg-white/[0.1] border-[var(--app-accent)]/60"
                        : "bg-white/[0.035] border-white/10 hover:bg-white/[0.07]"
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
                  </motion.button>
                );
              })}
            </div>

            {/* Glass Mode Segmented Pill: Clear / Default / Tinted */}
            <div className="pt-1 space-y-2">
              <div className="flex items-center justify-between">
                <span className="inline-flex items-center gap-1.5 text-[11px] font-medium text-slate-300">
                  <Sparkles className="w-3 h-3 text-[var(--app-accent)]" />
                  <span>Glass mode</span>
                </span>
                <div className="inline-flex items-center p-0.5 rounded-full bg-white/[0.05] border border-white/10">
                  {GLASS_MODES.map((m) => {
                    const active = glassSettings.mode === m.id;
                    return (
                      <button
                        key={m.id}
                        type="button"
                        onClick={() =>
                          onUpdateGlassSettings({
                            ...GLASS_MODE_PRESETS[m.id],
                            roundedCorners: glassSettings.roundedCorners,
                          })
                        }
                        className={`px-3 py-1 rounded-full text-[11px] font-semibold transition-colors cursor-pointer ${
                          active
                            ? "bg-white text-black shadow-sm"
                            : "text-slate-300 hover:text-white"
                        }`}
                      >
                        {m.label}
                      </button>
                    );
                  })}
                </div>
              </div>

              {/* 5 Live Glass Sliders with Reset-to-Default Icon */}
              <div className="space-y-2.5 pt-1 rounded-xl bg-white/[0.03] border border-white/10 p-3">
                {SLIDER_SPECS.map((spec) => {
                  const value = glassSettings[spec.key];
                  const defVal = DEFAULT_GLASS_SETTINGS[spec.key];
                  const isModified = value !== defVal;
                  const pct = ((value - spec.min) / (spec.max - spec.min)) * 100;

                  return (
                    <div key={spec.key} className="space-y-1">
                      <div className="flex items-center justify-between text-[11px]">
                        <span className="text-slate-300 font-medium">
                          {spec.label}
                        </span>
                        <div className="flex items-center gap-1.5">
                          <span className="text-slate-400 tabular-nums font-medium">
                            {value}
                            {spec.unit}
                          </span>
                          <button
                            type="button"
                            onClick={() =>
                              onUpdateGlassSettings({
                                ...glassSettings,
                                [spec.key]: defVal,
                              })
                            }
                            disabled={!isModified}
                            className={`p-1 rounded-full transition-colors ${
                              isModified
                                ? "text-slate-300 hover:text-white hover:bg-white/[0.1] cursor-pointer"
                                : "text-slate-600 opacity-40 cursor-default"
                            }`}
                            title={`Reset ${spec.label} to ${defVal}${spec.unit}`}
                          >
                            <RotateCcw className="w-3 h-3" />
                          </button>
                        </div>
                      </div>

                      <div className="relative h-4 flex items-center">
                        <div className="w-full h-1 rounded-full bg-white/15 overflow-hidden">
                          <div
                            className="h-full rounded-full bg-[var(--app-accent)] transition-[width] duration-75"
                            style={{ width: `${Math.min(100, Math.max(0, pct))}%` }}
                          />
                        </div>
                        <input
                          type="range"
                          min={spec.min}
                          max={spec.max}
                          value={value}
                          onChange={(e) =>
                            onUpdateGlassSettings({
                              ...glassSettings,
                              [spec.key]: Number(e.target.value),
                            })
                          }
                          className="player-slider absolute inset-0 w-full h-full m-0"
                          aria-label={spec.label}
                        />
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          </section>

          <div className="border-t border-white/10" />

          {/* 2. Sync with another device + 3. Check for Updates */}
          <section className="space-y-2">
            <motion.button
              whileHover={{ scale: 1.01 }}
              whileTap={{ scale: 0.99 }}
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
            </motion.button>

            <motion.button
              whileHover={{ scale: 1.01 }}
              whileTap={{ scale: 0.99 }}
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
            </motion.button>

            {updateMsg && (
              <p
                className={`px-1 text-[11px] leading-relaxed ${
                  updateIsError ? "text-rose-400" : "text-slate-300"
                }`}
              >
                {updateMsg}
              </p>
            )}
          </section>
        </div>
      </motion.div>
    </motion.div>,
    document.body
  );
};
