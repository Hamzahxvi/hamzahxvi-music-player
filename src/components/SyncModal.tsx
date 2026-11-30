import React, { useEffect, useState } from "react";
import {
  AlertCircle,
  CheckCircle2,
  Download,
  FolderOpen,
  FolderSync,
  Loader2,
  Upload,
  X,
} from "lucide-react";

import type { LibrarySnapshot } from "../types/music";
import { api, pickMusicFolder } from "../lib/api";

interface SyncModalProps {
  onLibrarySynced: (snapshot: LibrarySnapshot) => void;
  onClose: () => void;
}

export const SyncModal: React.FC<SyncModalProps> = ({
  onLibrarySynced,
  onClose,
}) => {
  const [syncFolder, setSyncFolder] = useState<string>("");
  const [loadingFolder, setLoadingFolder] = useState(true);
  const [busy, setBusy] = useState<"export" | "import" | null>(null);
  const [status, setStatus] = useState<{
    type: "success" | "error";
    message: string;
  } | null>(null);

  useEffect(() => {
    let mounted = true;
    api
      .getSyncFolder()
      .then((saved) => {
        if (mounted && saved) setSyncFolder(saved);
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

  const handlePickFolder = async () => {
    const picked = await pickMusicFolder("Select Synced Music Folder (Syncthing / Drive)");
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
        message: `Exported hamzahxvi-sync.json (${res.playlistsCount} playlists, ${res.favouritesCount} favourites, ${res.tracksOrderedCount} ordered tracks).`,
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
        message: `Imported sync file: ${res.playlistsMerged} playlists merged, ${res.favouritesRestored} favourites restored, ${res.tracksMatched} tracks matched${
          res.tracksUnmatched > 0 ? ` (${res.tracksUnmatched} not on this device yet)` : ""
        }.`,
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
            <FolderSync className="w-4 h-4 text-teal-400" />
            <h3 className="text-sm font-semibold text-slate-100">
              Portable Library Sync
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
          <p className="text-xs text-slate-400 leading-relaxed">
            Sync playlists, favourites, cover pictures, and custom song order across
            Windows &amp; Android using relative paths (<code className="text-teal-300">hamzahxvi-sync.json</code>).
            Your MP3 tags, album art, and multi-language lyrics are already embedded in each
            audio file, so every device plays 100% offline even when other devices are off.
          </p>

          {/* Sync Folder Picker */}
          <div className="p-3 rounded-lg bg-slate-950 border border-slate-800 space-y-2">
            <div className="flex items-center justify-between gap-2">
              <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                Synced Folder (Syncthing / Drive / OneDrive)
              </span>
              <button
                type="button"
                onClick={handlePickFolder}
                className="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] bg-slate-800 hover:bg-slate-700 text-teal-300 border border-slate-700 cursor-pointer"
              >
                <FolderOpen className="w-3 h-3" />
                <span>{syncFolder ? "Change" : "Choose Folder"}</span>
              </button>
            </div>
            <p
              className="text-xs font-mono text-slate-300 truncate"
              title={syncFolder || undefined}
            >
              {loadingFolder
                ? "Loading..."
                : syncFolder || "No sync folder selected yet"}
            </p>
          </div>

          {/* Export & Import Buttons */}
          <div className="grid grid-cols-2 gap-2.5">
            <button
              type="button"
              disabled={!syncFolder || busy !== null}
              onClick={handleExport}
              className="flex items-center justify-center gap-2 px-3 py-2.5 rounded-md text-xs font-medium bg-teal-500 hover:bg-teal-400 text-slate-950 disabled:bg-slate-800 disabled:text-slate-500 transition-colors cursor-pointer"
            >
              {busy === "export" ? (
                <Loader2 className="w-3.5 h-3.5 animate-spin" />
              ) : (
                <Upload className="w-3.5 h-3.5" />
              )}
              <span>Export Sync File</span>
            </button>

            <button
              type="button"
              disabled={!syncFolder || busy !== null}
              onClick={handleImport}
              className="flex items-center justify-center gap-2 px-3 py-2.5 rounded-md text-xs font-medium bg-slate-800 hover:bg-slate-700 text-slate-100 border border-slate-700 disabled:opacity-45 transition-colors cursor-pointer"
            >
              {busy === "import" ? (
                <Loader2 className="w-3.5 h-3.5 animate-spin text-teal-400" />
              ) : (
                <Download className="w-3.5 h-3.5 text-teal-400" />
              )}
              <span>Import &amp; Merge</span>
            </button>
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
