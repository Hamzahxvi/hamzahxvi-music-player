import React, { useEffect, useState } from "react";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { Copy, Minus, Square, X } from "lucide-react";

export const TitleBar: React.FC = () => {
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
    <div className="h-9 w-full bg-[var(--app-titlebar)] border-b border-white/10 flex items-center justify-between px-3 select-none shrink-0 z-50">
      {/* Left: App Icon + Title (draggable) */}
      <div
        data-tauri-drag-region
        onDoubleClick={handleToggleMaximize}
        className="flex-1 h-full flex items-center gap-2 pr-3 min-w-0"
      >
        <img
          src="/logo.png"
          alt="hamzahxvi"
          draggable={false}
          data-tauri-drag-region
          className="w-4 h-4 rounded-md object-cover border border-white/10 shrink-0 pointer-events-none"
        />
        <span
          data-tauri-drag-region
          className="text-[11px] font-medium tracking-wide text-slate-300/90 truncate pointer-events-none"
        >
          hamzahxvi music player
        </span>
      </div>

      {/* Right: Pill-Shaped Window Controls (-, restore, x) */}
      <div className="flex items-center gap-1.5 shrink-0">
        <div className="inline-flex items-center gap-0.5 p-0.5 rounded-full bg-white/[0.04] border border-white/10">
          <button
            type="button"
            onClick={handleMinimize}
            className="h-6 w-8 rounded-full flex items-center justify-center text-slate-400 hover:text-slate-100 hover:bg-white/[0.1] transition-colors cursor-default"
            title="Minimize"
            aria-label="Minimize window"
          >
            <Minus className="w-3 h-3" />
          </button>

          <button
            type="button"
            onClick={handleToggleMaximize}
            className="h-6 w-8 rounded-full flex items-center justify-center text-slate-400 hover:text-slate-100 hover:bg-white/[0.1] transition-colors cursor-default"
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
            className="h-6 w-8 rounded-full flex items-center justify-center text-slate-400 hover:text-white hover:bg-rose-500/85 transition-colors cursor-default"
            title="Close"
            aria-label="Close window"
          >
            <X className="w-3 h-3" />
          </button>
        </div>
      </div>
    </div>
  );
};
