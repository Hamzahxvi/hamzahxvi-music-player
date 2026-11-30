import React, { useEffect, useState } from "react";
import {
  AlertCircle,
  CheckCircle2,
  ChevronDown,
  ChevronRight,
  Download,
  FolderOpen,
  Loader2,
  Power,
  Smartphone,
  Upload,
  Wifi,
  X,
} from "lucide-react";

import type { LibrarySnapshot, WifiSyncStatus } from "../types/music";
import { api, pickMusicFolder } from "../lib/api";

interface SyncModalProps {
  onLibrarySynced: (snapshot: LibrarySnapshot) => void;
  onClose: () => void;
}

export const SyncModal: React.FC<SyncModalProps> = ({
  onLibrarySynced,
  onClose,
}) => {
  const [wifiStatus, setWifiStatus] = useState<WifiSyncStatus | null>(null);
  const [wifiBusy, setWifiBusy] = useState(false);

  const [showManualBackup, setShowManualBackup] = useState(false);
  const [syncFolder, setSyncFolder] = useState<string>("");
  const [loadingFolder, setLoadingFolder] = useState(true);
  const [busy, setBusy] = useState<"export" | "import" | null>(null);
  const [status, setStatus] = useState<{
    type: "success" | "error";
    message: string;
  } | null>(null);

  useEffect(() => {
    let mounted = true;
    Promise.all([api.getWifiSyncStatus(), api.getSyncFolder()])
      .then(([wifi, saved]) => {
        if (!mounted) return;
        setWifiStatus(wifi);
        if (saved) setSyncFolder(saved);
      })
      .catch(() => {})
      .finally(() => {
        if (mounted) setLoadingFolder(false);
      });
    return () => {
      mounted = false;
    };
  }, []);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape" && !busy) onClose();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [busy, onClose]);

  const handleToggleWifiSync = async () => {
    setWifiBusy(true);
    setStatus(null);
    try {
      const next = wifiStatus?.running
        ? await api.stopWifiSync()
        : await api.startWifiSync();
      setWifiStatus(next);
    } catch (err) {
      setStatus({
        type: "error",
        message: err instanceof Error ? err.message : String(err),
      });
    } finally {
      setWifiBusy(false);
    }
  };

  const handlePickFolder = async () => {
    const picked = await pickMusicFolder("Choose Backup Folder");
    if (!picked) return;
    try {
      const saved = await api.setSyncFolder(picked);
      setSyncFolder(saved);
      setStatus(null);
    } catch (err) {
      setStatus({
        type: "error",
        message: err instanceof Error ? err.message : String(err),
      });
    }
  };

  const handleExport = async () => {
    if (!syncFolder) return;
    setBusy("export");
    setStatus(null);
    try {
      const res = await api.exportSyncBundle(syncFolder);
      setStatus({
        type: "success",
        message: `Saved hamzahxvi-sync.json (${res.playlistsCount} playlists, ${res.favouritesCount} favourites, ${res.tracksOrderedCount} songs).`,
      });
    } catch (err) {
      setStatus({
        type: "error",
        message: err instanceof Error ? err.message : String(err),
      });
    } finally {
      setBusy(null);
    }
  };

  const handleImport = async () => {
    if (!syncFolder) return;
    setBusy("import");
    setStatus(null);
    try {
      const res = await api.importSyncBundle(syncFolder);
      onLibrarySynced(res.snapshot);
      setStatus({
        type: "success",
        message: `Imported ${res.playlistsMerged} playlists, ${res.favouritesRestored} favourites, ${res.tracksMatched} songs matched.`,
      });
    } catch (err) {
      setStatus({
        type: "error",
        message: err instanceof Error ? err.message : String(err),
      });
    } finally {
      setBusy(null);
    }
  };

  const isRunning = wifiStatus?.running ?? false;

  return (
    <div
      className="fixed inset-0 z-50 bg-slate-950/85 backdrop-blur-sm flex items-center justify-center p-4"
      onClick={() => !busy && onClose()}
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className="w-full max-w-lg rounded-xl bg-slate-900 border border-slate-800 shadow-2xl shadow-black/75 overflow-hidden"
      >
        {/* Header */}
        <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Smartphone className="w-4 h-4 text-teal-400" />
            <h3 className="text-sm font-semibold text-slate-100">
              Sync with Phone (Wi-Fi)
            </h3>
          </div>
          <button
            type="button"
            disabled={busy !== null}
            onClick={onClose}
            className="p-1 rounded text-slate-400 hover:text-slate-100 hover:bg-slate-800 cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-5 space-y-4">
          {/* Primary: Easy 1-Click Wi-Fi Sync */}
          <div className="p-4 rounded-xl bg-slate-950 border border-slate-800 space-y-3.5">
            <div className="flex items-start justify-between gap-3">
              <div>
                <div className="flex items-center gap-2">
                  <Wifi
                    className={`w-4 h-4 ${
                      isRunning ? "text-teal-400" : "text-slate-400"
                    }`}
                  />
                  <span className="text-sm font-semibold text-slate-100">
                    Direct Wi-Fi Sync
                  </span>
                  {isRunning && (
                    <span className="px-2 py-0.5 rounded-full text-[10px] font-semibold bg-teal-500/20 text-teal-300 border border-teal-500/30">
                      READY
                    </span>
                  )}
                </div>
                <p className="text-xs text-slate-400 mt-1 leading-relaxed">
                  Copies your songs, album covers, multi-language lyrics,
                  playlists, and custom order directly to your phone over home
                  Wi-Fi. Everything stays offline on your phone even when this
                  PC is off.
                </p>
              </div>
            </div>

            {isRunning && wifiStatus ? (
              <div className="rounded-lg bg-slate-900 border border-teal-500/30 p-3.5 space-y-3">
                <div className="flex items-center justify-between gap-3">
                  <div>
                    <div className="text-[10px] uppercase tracking-wider text-slate-400 font-semibold">
                      4-Digit Pairing Code
                    </div>
                    <div className="text-2xl font-bold tracking-[0.25em] text-teal-400 font-mono mt-0.5">
                      {wifiStatus.pin}
                    </div>
                  </div>
                  <div className="text-right">
                    <div className="text-[10px] uppercase tracking-wider text-slate-400 font-semibold">
                      PC Address (Auto-found)
                    </div>
                    <div className="text-xs font-mono text-slate-200 mt-1">
                      {wifiStatus.ip}:{wifiStatus.port}
                    </div>
                    <div className="text-[11px] text-slate-500 mt-0.5">
                      {wifiStatus.trackCount} songs ready
                    </div>
                  </div>
                </div>

                <div className="text-xs text-slate-300 bg-slate-950/70 rounded-md p-2.5 space-y-1">
                  <div>
                    <strong className="text-teal-300">1.</strong> Make sure your
                    phone is on the same Wi-Fi.
                  </div>
                  <div>
                    <strong className="text-teal-300">2.</strong> Open{" "}
                    <strong>hamzahxvi</strong> on Android → tap{" "}
                    <strong>Sync</strong> → tap your PC → enter{" "}
                    <strong className="font-mono text-teal-300">
                      {wifiStatus.pin}
                    </strong>{" "}
                    and hit <strong>Sync Now</strong>.
                  </div>
                </div>

                <button
                  type="button"
                  disabled={wifiBusy}
                  onClick={handleToggleWifiSync}
                  className="w-full flex items-center justify-center gap-2 px-3 py-2 rounded-md text-xs font-medium bg-slate-800 hover:bg-rose-500/20 hover:text-rose-300 text-slate-200 border border-slate-700 transition-colors cursor-pointer"
                >
                  {wifiBusy ? (
                    <Loader2 className="w-3.5 h-3.5 animate-spin" />
                  ) : (
                    <Power className="w-3.5 h-3.5" />
                  )}
                  <span>Stop Wi-Fi Sync</span>
                </button>
              </div>
            ) : (
              <button
                type="button"
                disabled={wifiBusy}
                onClick={handleToggleWifiSync}
                className="w-full flex items-center justify-center gap-2 px-4 py-2.5 rounded-lg text-xs font-semibold bg-teal-500 hover:bg-teal-400 text-slate-950 transition-colors cursor-pointer"
              >
                {wifiBusy ? (
                  <Loader2 className="w-4 h-4 animate-spin" />
                ) : (
                  <Wifi className="w-4 h-4" />
                )}
                <span>Start Wi-Fi Sync</span>
              </button>
            )}
          </div>

          {/* Collapsible Optional Manual File Backup */}
          <div className="rounded-lg border border-slate-800/90 bg-slate-950/50 overflow-hidden">
            <button
              type="button"
              onClick={() => setShowManualBackup((v) => !v)}
              className="w-full px-3.5 py-2.5 flex items-center justify-between text-xs font-medium text-slate-400 hover:text-slate-200 cursor-pointer"
            >
              <span>Manual File Backup (hamzahxvi-sync.json)</span>
              {showManualBackup ? (
                <ChevronDown className="w-4 h-4" />
              ) : (
                <ChevronRight className="w-4 h-4" />
              )}
            </button>

            {showManualBackup && (
              <div className="px-3.5 pb-3.5 pt-1 space-y-3 border-t border-slate-800/70">
                <div className="flex items-center justify-between gap-2">
                  <span
                    className="text-xs font-mono text-slate-300 truncate"
                    title={syncFolder || undefined}
                  >
                    {loadingFolder
                      ? "Loading..."
                      : syncFolder || "No backup folder selected"}
                  </span>
                  <button
                    type="button"
                    onClick={handlePickFolder}
                    className="inline-flex items-center gap-1 px-2 py-1 rounded text-[11px] bg-slate-800 hover:bg-slate-700 text-teal-300 border border-slate-700 shrink-0 cursor-pointer"
                  >
                    <FolderOpen className="w-3 h-3" />
                    <span>{syncFolder ? "Change" : "Choose"}</span>
                  </button>
                </div>

                <div className="grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    disabled={!syncFolder || busy !== null}
                    onClick={handleExport}
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-md text-xs font-medium bg-slate-800 hover:bg-slate-700 text-teal-300 border border-slate-700 disabled:opacity-45 cursor-pointer"
                  >
                    {busy === "export" ? (
                      <Loader2 className="w-3.5 h-3.5 animate-spin" />
                    ) : (
                      <Upload className="w-3.5 h-3.5" />
                    )}
                    <span>Export File</span>
                  </button>
                  <button
                    type="button"
                    disabled={!syncFolder || busy !== null}
                    onClick={handleImport}
                    className="flex items-center justify-center gap-1.5 px-3 py-2 rounded-md text-xs font-medium bg-slate-800 hover:bg-slate-700 text-slate-200 border border-slate-700 disabled:opacity-45 cursor-pointer"
                  >
                    {busy === "import" ? (
                      <Loader2 className="w-3.5 h-3.5 animate-spin" />
                    ) : (
                      <Download className="w-3.5 h-3.5" />
                    )}
                    <span>Import File</span>
                  </button>
                </div>
              </div>
            )}
          </div>

          {status && (
            <div
              className={`flex items-start gap-2 px-3 py-2 rounded-md text-xs ${
                status.type === "success"
                  ? "bg-teal-500/15 text-teal-300 border border-teal-500/30"
                  : "bg-rose-500/15 text-rose-300 border border-rose-500/30"
              }`}
            >
              {status.type === "success" ? (
                <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5" />
              ) : (
                <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
              )}
              <span className="break-words">{status.message}</span>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
