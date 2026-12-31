import React, { useEffect, useState } from "react";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { Copy, Minus, Square, X } from "lucide-react";

/**
 * Compact floating frosted pill window controls (-, restore/maximize, x)
 * pinned cleanly to the top-right corner of the frameless window.
 */
export const WindowControlsPill: React.FC = () => {
  const [isMaximized, setIsMaximized] = useState(false);

  useEffect(() => {
    const win = getCurrentWindow();
    let mounted = true;
    let unlisten: (() => void) | null = null;

    const syncMax = async () => {
      try {
        const max = await win.isMaximized();
        if (mounted) setIsMaximized(max);
      } catch {
        // Ignore when running outside Tauri webview
      }
    };

    void syncMax();
    win
      .onResized(() => {
        void syncMax();
      })
      .then((fn) => {
        if (mounted) unlisten = fn;
        else fn();
      })
      .catch(() => {});

    return () => {
      mounted = false;
      unlisten?.();
    };
  }, []);

  const handleMinimize = () => {
    getCurrentWindow().minimize().catch(console.error);
  };

  const handleToggleMaximize = () => {
    getCurrentWindow().toggleMaximize().catch(console.error);
  };

  const handleClose = () => {
    getCurrentWindow().close().catch(console.error);
  };

  return (
    <div className="fixed top-1.5 right-3 z-40 h-6 inline-flex items-center gap-0.5 px-1 rounded-full glass-pill shrink-0 pointer-events-auto select-none">
      <button
        type="button"
        onClick={handleMinimize}
        className="h-4.5 w-6.5 rounded-full flex items-center justify-center text-slate-300 hover:text-white hover:bg-white/[0.14] transition-colors cursor-default"
        title="Minimize"
        aria-label="Minimize window"
      >
        <Minus className="w-3 h-3" />
      </button>

      <button
        type="button"
        onClick={handleToggleMaximize}
        className="h-4.5 w-6.5 rounded-full flex items-center justify-center text-slate-300 hover:text-white hover:bg-white/[0.14] transition-colors cursor-default"
        title={isMaximized ? "Restore" : "Maximize"}
        aria-label={isMaximized ? "Restore window" : "Maximize window"}
      >
        {isMaximized ? (
          <Copy className="w-2.5 h-2.5 -scale-x-100" />
        ) : (
          <Square className="w-2.5 h-2.5" />
        )}
      </button>

      <button
        type="button"
        onClick={handleClose}
        className="h-4.5 w-6.5 rounded-full flex items-center justify-center text-slate-300 hover:text-white hover:bg-rose-500/85 transition-colors cursor-default"
        title="Close"
        aria-label="Close window"
      >
        <X className="w-3 h-3" />
      </button>
    </div>
  );
};

export const TitleBar: React.FC = () => <WindowControlsPill />;
