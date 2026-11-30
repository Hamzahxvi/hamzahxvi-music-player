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
    <div className="h-8 w-full bg-[#0b111a] border-b border-slate-800/80 flex items-center justify-between select-none shrink-0 z-50">
      {/* Left: App Icon + Title (draggable) */}
      <div
        data-tauri-drag-region
        onDoubleClick={handleToggleMaximize}
        className="flex-1 h-full flex items-center gap-2 pl-3 pr-2 min-w-0"
      >
        <div
          data-tauri-drag-region
          className="w-4 h-4 rounded bg-teal-500/15 border border-teal-500/35 flex items-center justify-center gap-[1.5px] shrink-0 pointer-events-none"
        >
          <span className="w-[1.5px] h-1.5 bg-teal-400 rounded-full" />
          <span className="w-[1.5px] h-2.5 bg-teal-300 rounded-full" />
          <span className="w-[1.5px] h-2 bg-teal-400 rounded-full" />
        </div>
        <span
          data-tauri-drag-region
          className="text-[11px] font-medium tracking-wide text-slate-300 truncate pointer-events-none"
        >
          hamzahxvi music player
        </span>
      </div>

      {/* Right: Native-feel Window Controls */}
      <div className="h-full flex items-center shrink-0">
        <button
          type="button"
          onClick={handleMinimize}
          className="h-full w-11 flex items-center justify-center text-slate-400 hover:text-slate-100 hover:bg-slate-800/80 transition-colors cursor-default"
          title="Minimize"
          aria-label="Minimize window"
        >
          <Minus className="w-3.5 h-3.5" />
        </button>

        <button
          type="button"
          onClick={handleToggleMaximize}
          className="h-full w-11 flex items-center justify-center text-slate-400 hover:text-slate-100 hover:bg-slate-800/80 transition-colors cursor-default"
          title={isMaximized ? "Restore" : "Maximize"}
          aria-label={isMaximized ? "Restore window" : "Maximize window"}
        >
          {isMaximized ? (
            <Copy className="w-3 h-3 -scale-x-100" />
          ) : (
            <Square className="w-3 h-3" />
          )}
        </button>

        <button
          type="button"
          onClick={handleClose}
          className="h-full w-11 flex items-center justify-center text-slate-400 hover:text-white hover:bg-rose-600 transition-colors cursor-default"
          title="Close"
          aria-label="Close window"
        >
          <X className="w-3.5 h-3.5" />
        </button>
      </div>
    </div>
  );
};
