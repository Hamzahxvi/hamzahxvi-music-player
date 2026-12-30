import React, { useEffect, useState } from "react";
import { createPortal } from "react-dom";
import { AnimatePresence, motion } from "motion/react";

import { api } from "../lib/api";

export interface PendingUpdateInfo {
  remoteVersion: string;
  currentVersion: string;
  downloadUrl: string;
}

interface UpdateAvailableModalProps {
  update: PendingUpdateInfo | null;
  onDismiss: () => void;
}

export const UpdateAvailableModal: React.FC<UpdateAvailableModalProps> = ({
  update,
  onDismiss,
}) => {
  const [downloading, setDownloading] = useState(false);
  const [statusNote, setStatusNote] = useState<string | null>(null);
  const [isError, setIsError] = useState(false);

  useEffect(() => {
    if (!update) {
      setDownloading(false);
      setStatusNote(null);
      setIsError(false);
      return;
    }
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape" && !downloading) onDismiss();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [update, downloading, onDismiss]);

  const handleUpdateAndRestart = async () => {
    if (!update || downloading) return;
    setDownloading(true);
    setIsError(false);
    setStatusNote("Downloading installer...");
    try {
      await api.downloadAndRunInstaller(update.downloadUrl);
      setStatusNote("Download complete · Launching installer...");
    } catch (err) {
      try {
        await api.openExternalUrl(update.downloadUrl);
        setStatusNote("Opened installer download in your browser.");
      } catch {
        const detail = err instanceof Error ? err.message : String(err);
        setIsError(true);
        setStatusNote(`Download failed: ${detail}`);
      }
    } finally {
      setDownloading(false);
    }
  };

  return createPortal(
    <AnimatePresence>
      {update && (
        <motion.div
          key="update-modal-backdrop"
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.18 }}
          className="fixed inset-0 z-[120] bg-black/60 flex items-center justify-center p-4"
          onClick={() => !downloading && onDismiss()}
        >
          <motion.div
            key="update-modal-card"
            initial={{ opacity: 0, scale: 0.92, y: 12 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.94, y: 8 }}
            transition={{ type: "spring", stiffness: 420, damping: 32 }}
            onClick={(e) => e.stopPropagation()}
            className="liquid-glass-popover w-full max-w-[360px] p-6 text-center space-y-5 text-slate-100"
          >
            <div className="space-y-1.5">
              <h2 className="text-lg font-bold tracking-tight text-white">
                Update Available
              </h2>
              <p className="text-xs text-slate-300/85">
                {downloading
                  ? `hamzahxvi music player ${update.remoteVersion} · Downloading...`
                  : `hamzahxvi music player ${update.remoteVersion} · Download complete`}
              </p>
              {statusNote && (
                <p
                  className={`text-[11px] pt-1 ${
                    isError ? "text-rose-400" : "text-[var(--app-accent)]"
                  }`}
                >
                  {statusNote}
                </p>
              )}
            </div>

            <div className="space-y-2.5">
              <motion.button
                whileHover={{ scale: 1.015 }}
                whileTap={{ scale: 0.98 }}
                type="button"
                disabled={downloading}
                onClick={handleUpdateAndRestart}
                className="w-full py-2.5 px-4 rounded-full bg-white text-black font-bold text-xs shadow-lg shadow-black/30 hover:bg-white/95 transition-colors disabled:opacity-60 cursor-pointer"
              >
                {downloading ? "Downloading Update..." : "Update & Restart"}
              </motion.button>

              <motion.button
                whileHover={{ scale: 1.015 }}
                whileTap={{ scale: 0.98 }}
                type="button"
                disabled={downloading}
                onClick={onDismiss}
                className="w-full py-2.5 px-4 rounded-full liquid-glass-pill text-slate-200 hover:text-white font-semibold text-xs transition-colors disabled:opacity-50 cursor-pointer"
              >
                Not Now
              </motion.button>
            </div>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>,
    document.body
  );
};
