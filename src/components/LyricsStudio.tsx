import React, { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { AnimatePresence, motion } from "motion/react";
import {
  AlertCircle,
  ArrowLeftRight,
  BookOpen,
  Check,
  CheckCircle2,
  ChevronDown,
  Columns2,
  FileText,
  Languages,
  Link2,
  Loader2,
  Music2,
  Pencil,
  Plus,
  Save,
  Trash2,
  Unlink2,
  X,
} from "lucide-react";

import type { LyricEntry, TagUpdate, Track } from "../types/music";
import { getCoverUrl } from "../lib/api";
import { MOTION_APPEAR } from "../lib/motion";
import { stripLrcTimestamps } from "../lib/syncedLyrics";

export const LANGUAGE_PRESETS = [
  "Japanese",
  "English",
  "Romaji",
  "Malay",
  "Korean",
  "Chinese",
  "Indonesian",
  "Arabic",
  "Spanish",
  "French",
];

const READ_FADE_MASK: React.CSSProperties = {
  maskImage:
    "linear-gradient(to bottom, transparent 0%, black 8%, black 90%, transparent 100%)",
  WebkitMaskImage:
    "linear-gradient(to bottom, transparent 0%, black 8%, black 90%, transparent 100%)",
};

interface FrostedSelectPillProps {
  value: string;
  options: string[];
  onChange: (value: string) => void;
  align?: "left" | "right";
}

const FrostedSelectPill: React.FC<FrostedSelectPillProps> = ({
  value,
  options,
  onChange,
  align = "left",
}) => {
  const [open, setOpen] = useState(false);
  const [coords, setCoords] = useState<{ top: number; left: number; minWidth: number } | null>(
    null
  );
  const btnRef = useRef<HTMLButtonElement | null>(null);
  const menuRef = useRef<HTMLDivElement | null>(null);

  const updatePosition = () => {
    const rect = btnRef.current?.getBoundingClientRect();
    if (!rect) return;
    const menuWidth = Math.max(rect.width, 152);
    const estHeight = Math.min(options.length * 36 + 12, 260);
    let left = align === "right" ? rect.right - menuWidth : rect.left;
    left = Math.max(12, Math.min(left, window.innerWidth - menuWidth - 12));
    let top = rect.bottom + 8;
    if (top + estHeight > window.innerHeight - 12) {
      top = Math.max(12, rect.top - estHeight - 8);
    }
    setCoords({ top, left, minWidth: menuWidth });
  };

  useEffect(() => {
    if (!open) return;
    updatePosition();

    const handleClickOutside = (e: MouseEvent) => {
      const target = e.target as Node;
      if (
        btnRef.current?.contains(target) ||
        menuRef.current?.contains(target)
      ) {
        return;
      }
      setOpen(false);
    };
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        e.stopPropagation();
        setOpen(false);
      }
    };
    const handleCloseOnViewport = () => setOpen(false);

    window.addEventListener("mousedown", handleClickOutside);
    window.addEventListener("keydown", handleKeyDown, true);
    window.addEventListener("resize", handleCloseOnViewport);
    window.addEventListener("scroll", handleCloseOnViewport, true);
    return () => {
      window.removeEventListener("mousedown", handleClickOutside);
      window.removeEventListener("keydown", handleKeyDown, true);
      window.removeEventListener("resize", handleCloseOnViewport);
      window.removeEventListener("scroll", handleCloseOnViewport, true);
    };
  }, [open, options.length, align]);

  return (
    <>
      <button
        ref={btnRef}
        type="button"
        onClick={() => setOpen((v) => !v)}
        className="inline-flex items-center gap-2 px-3 py-1 rounded-full text-xs font-medium bg-white/[0.08] hover:bg-white/[0.14] border border-white/14 text-white transition-colors cursor-pointer"
      >
        <span>{value || "Select"}</span>
        <ChevronDown
          className={`w-3.5 h-3.5 text-white/60 transition-transform duration-200 ${
            open ? "rotate-180" : ""
          }`}
        />
      </button>

      {createPortal(
        <AnimatePresence>
          {open && coords && (
            <motion.div
              ref={menuRef}
              initial={{ opacity: 0, scale: 0.96, y: -4 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={{ opacity: 0, scale: 0.96, y: -4 }}
              transition={MOTION_APPEAR}
              style={{
                position: "fixed",
                top: coords.top,
                left: coords.left,
                minWidth: coords.minWidth,
              }}
              className="z-[9999] p-1.5 rounded-2xl glass-popover border border-white/15 max-h-64 overflow-y-auto scrollbar-none"
            >
              {options.map((opt) => {
                const isActive = opt === value;
                return (
                  <button
                    key={opt}
                    type="button"
                    onClick={() => {
                      onChange(opt);
                      setOpen(false);
                    }}
                    className={`w-full flex items-center justify-between gap-2 px-3 py-1.5 rounded-xl text-xs transition-colors cursor-pointer ${
                      isActive
                        ? "bg-white/[0.16] text-white font-semibold"
                        : "text-white/75 hover:text-white hover:bg-white/[0.09]"
                    }`}
                  >
                    <span className="truncate">{opt}</span>
                    {isActive && <Check className="w-3.5 h-3.5 text-white shrink-0" />}
                  </button>
                );
              })}
            </motion.div>
          )}
        </AnimatePresence>,
        document.body
      )}
    </>
  );
};

interface LyricsStudioProps {
  track: Track;
  initialLayout?: "single" | "side-by-side";
  onSaveTrackTags: (update: TagUpdate) => Promise<void>;
  onClose: () => void;
}

export const LyricsStudio: React.FC<LyricsStudioProps> = ({
  track,
  initialLayout = "side-by-side",
  onSaveTrackTags,
  onClose,
}) => {
  const [entries, setEntries] = useState<LyricEntry[]>([]);
  const [layout, setLayout] = useState<"single" | "side-by-side">(initialLayout);
  const [mode, setMode] = useState<"read" | "edit">("read");
  const [syncScroll, setSyncScroll] = useState(true);

  const leftScrollRef = useRef<HTMLDivElement | null>(null);
  const rightScrollRef = useRef<HTMLDivElement | null>(null);
  const leftTextareaRef = useRef<HTMLTextAreaElement | null>(null);
  const rightTextareaRef = useRef<HTMLTextAreaElement | null>(null);
  const isSyncingScrollRef = useRef(false);

  const handlePaneScroll = (source: "left" | "right", isTextarea: boolean) => {
    if (!syncScroll || isSyncingScrollRef.current) return;
    const src = isTextarea
      ? source === "left"
        ? leftTextareaRef.current
        : rightTextareaRef.current
      : source === "left"
      ? leftScrollRef.current
      : rightScrollRef.current;
    const dst = isTextarea
      ? source === "left"
        ? rightTextareaRef.current
        : leftTextareaRef.current
      : source === "left"
      ? rightScrollRef.current
      : leftScrollRef.current;

    if (!src || !dst) return;
    const maxSrc = src.scrollHeight - src.clientHeight;
    const maxDst = dst.scrollHeight - dst.clientHeight;
    if (maxSrc <= 0 || maxDst <= 0) return;

    const ratio = src.scrollTop / maxSrc;
    isSyncingScrollRef.current = true;
    dst.scrollTop = ratio * maxDst;
    window.requestAnimationFrame(() => {
      isSyncingScrollRef.current = false;
    });
  };

  const [singleLang, setSingleLang] = useState<string>("");
  const [leftLang, setLeftLang] = useState<string>("");
  const [rightLang, setRightLang] = useState<string>("");

  const [addingLang, setAddingLang] = useState(false);
  const [customLang, setCustomLang] = useState("");
  const [confirmDeleteLang, setConfirmDeleteLang] = useState<string | null>(null);

  const [dirty, setDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [status, setStatus] = useState<{
    type: "success" | "error";
    message: string;
  } | null>(null);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape" && !addingLang) onClose();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose, addingLang]);

  // Sync with track changes
  useEffect(() => {
    const initial = track.lyricEntries.map((e) => ({ ...e }));
    setEntries(initial);
    setDirty(false);
    setStatus(null);
    setAddingLang(false);
    setCustomLang("");
    setConfirmDeleteLang(null);

    if (initial.length === 0) {
      setMode("edit");
      setSingleLang("");
      setLeftLang("");
      setRightLang("");
    } else {
      setSingleLang(initial[0].language);
      setLeftLang(initial[0].language);
      setRightLang(initial[1]?.language ?? initial[0].language);
      if (initial.length >= 2) {
        setLayout(initialLayout);
      } else if (initialLayout === "single") {
        setLayout("single");
      }
    }
  }, [track.path, track.modifiedMs, track.lyrics, initialLayout]);

  const coverUrl = getCoverUrl(track.coverHash);
  const existingLangs = new Set(entries.map((e) => e.language.toLowerCase()));

  const addLanguage = (langName: string) => {
    const trimmed = langName.trim();
    if (!trimmed) return;
    const existing = entries.find(
      (e) => e.language.toLowerCase() === trimmed.toLowerCase()
    );
    if (existing) {
      setSingleLang(existing.language);
      if (layout === "side-by-side" && rightLang === leftLang) {
        setRightLang(existing.language);
      }
      setAddingLang(false);
      setCustomLang("");
      return;
    }

    const next = [...entries, { language: trimmed, content: "" }];
    setEntries(next);
    setDirty(true);
    setMode("edit");
    setStatus(null);

    if (next.length === 1) {
      setSingleLang(trimmed);
      setLeftLang(trimmed);
      setRightLang(trimmed);
    } else {
      setSingleLang(trimmed);
      if (!leftLang) setLeftLang(next[0].language);
      setRightLang(trimmed);
    }
    setAddingLang(false);
    setCustomLang("");
    setConfirmDeleteLang(null);
  };

  const updateContent = (language: string, content: string) => {
    setEntries((prev) =>
      prev.map((e) => (e.language === language ? { ...e, content } : e))
    );
    setDirty(true);
    setStatus(null);
  };

  const removeLanguage = (language: string) => {
    const next = entries.filter((e) => e.language !== language);
    setEntries(next);
    setDirty(true);
    setStatus(null);
    if (singleLang === language) setSingleLang(next[0]?.language ?? "");
    if (leftLang === language) setLeftLang(next[0]?.language ?? "");
    if (rightLang === language)
      setRightLang(next[1]?.language ?? next[0]?.language ?? "");
  };

  const handleSave = async () => {
    setSaving(true);
    setStatus(null);
    try {
      await onSaveTrackTags({
        path: track.path,
        lyricEntries: entries,
      });
      setDirty(false);
      setStatus({
        type: "success",
        message: "Multi-language lyrics embedded directly in audio file",
      });
    } catch (err) {
      setStatus({
        type: "error",
        message: err instanceof Error ? err.message : String(err),
      });
    } finally {
      setSaving(false);
    }
  };

  const swapSideBySide = () => {
    const prevLeft = leftLang;
    setLeftLang(rightLang);
    setRightLang(prevLeft);
  };

  const singleEntry = entries.find((e) => e.language === singleLang) ?? entries[0] ?? null;
  const leftEntry = entries.find((e) => e.language === leftLang) ?? entries[0] ?? null;
  const rightEntry = entries.find((e) => e.language === rightLang) ?? entries[1] ?? null;

  const availablePresets = LANGUAGE_PRESETS.filter(
    (p) => !existingLangs.has(p.toLowerCase())
  );
  const entryLanguages = entries.map((e) => e.language);

  return (
    <div
      className="fixed inset-0 z-50 bg-black/65 backdrop-blur-md flex items-center justify-center p-4 sm:p-5"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <motion.div
        initial={{ opacity: 0, scale: 0.96, y: 8 }}
        animate={{ opacity: 1, scale: 1, y: 0 }}
        transition={MOTION_APPEAR}
        className="relative w-full max-w-5xl h-[86vh] rounded-[28px] glass-popover border border-white/15 backdrop-blur-2xl flex flex-col overflow-hidden"
      >
        {/* Subtle ambient cover-art tint */}
        {coverUrl && (
          <div className="absolute inset-0 pointer-events-none overflow-hidden">
            <img
              src={coverUrl}
              alt=""
              aria-hidden="true"
              className="w-full h-full object-cover scale-125 blur-3xl opacity-[0.18] saturate-150"
            />
            <div className="absolute inset-0 bg-gradient-to-br from-[#0c0e14]/76 via-[#0c0e14]/84 to-[#08090c]/94" />
          </div>
        )}

        {/* Top Bar */}
        <div className="relative z-10 px-6 pt-5 pb-3 flex flex-wrap items-center justify-between gap-3 shrink-0">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-11 h-11 rounded-xl bg-white/[0.06] border border-white/12 overflow-hidden shrink-0 flex items-center justify-center shadow-md">
              {coverUrl ? (
                <img src={coverUrl} alt="" className="w-full h-full object-cover" />
              ) : (
                <Music2 className="w-5 h-5 text-white/30" />
              )}
            </div>
            <div className="min-w-0">
              <h2 className="text-[15px] font-semibold text-white truncate">
                {track.title}
              </h2>
              <p className="text-xs text-white/55 truncate">
                {track.artist}
                {track.album && track.album !== "Unknown Album" ? ` · ${track.album}` : ""}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2 shrink-0">
            {/* Single vs Side-by-Side Segmented Pill */}
            <div className="flex items-center bg-white/[0.06] border border-white/10 rounded-full p-0.5 text-xs">
              <button
                type="button"
                onClick={() => setLayout("single")}
                className={`flex items-center gap-1.5 px-3 py-1 rounded-full transition-colors cursor-pointer ${
                  layout === "single"
                    ? "bg-white/[0.18] text-white font-semibold shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
                    : "text-white/60 hover:text-white"
                }`}
                title="Display one language"
              >
                <FileText className="w-3.5 h-3.5" />
                <span>Single</span>
              </button>
              <button
                type="button"
                onClick={() => setLayout("side-by-side")}
                className={`flex items-center gap-1.5 px-3 py-1 rounded-full transition-colors cursor-pointer ${
                  layout === "side-by-side"
                    ? "bg-white/[0.18] text-white font-semibold shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
                    : "text-white/60 hover:text-white"
                }`}
                title="Compare two languages side by side"
              >
                <Columns2 className="w-3.5 h-3.5" />
                <span>Side by Side</span>
              </button>
            </div>

            {/* Sync Scroll Pill (Side by Side mode) */}
            {layout === "side-by-side" && (
              <button
                type="button"
                onClick={() => setSyncScroll((s) => !s)}
                className={`flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs border transition-colors cursor-pointer ${
                  syncScroll
                    ? "bg-white/[0.18] border-white/20 text-white font-semibold shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
                    : "bg-white/[0.06] border-white/10 text-white/60 hover:text-white hover:bg-white/[0.1]"
                }`}
                title={
                  syncScroll
                    ? "Synced scrolling ON — both panes scroll together"
                    : "Synced scrolling OFF — panes scroll independently"
                }
              >
                {syncScroll ? (
                  <Link2 className="w-3.5 h-3.5" />
                ) : (
                  <Unlink2 className="w-3.5 h-3.5" />
                )}
                <span>Sync Scroll</span>
              </button>
            )}

            {/* Read vs Edit Segmented Pill */}
            <div className="flex items-center bg-white/[0.06] border border-white/10 rounded-full p-0.5 text-xs">
              <button
                type="button"
                onClick={() => setMode("read")}
                className={`flex items-center gap-1.5 px-3 py-1 rounded-full transition-colors cursor-pointer ${
                  mode === "read"
                    ? "bg-white/[0.18] text-white font-semibold shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
                    : "text-white/60 hover:text-white"
                }`}
              >
                <BookOpen className="w-3.5 h-3.5" />
                <span>Read</span>
              </button>
              <button
                type="button"
                onClick={() => setMode("edit")}
                className={`flex items-center gap-1.5 px-3 py-1 rounded-full transition-colors cursor-pointer ${
                  mode === "edit"
                    ? "bg-white/[0.18] text-white font-semibold shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
                    : "text-white/60 hover:text-white"
                }`}
              >
                <Pencil className="w-3.5 h-3.5" />
                <span>Edit</span>
              </button>
            </div>

            <button
              type="button"
              onClick={onClose}
              className="w-8 h-8 rounded-full bg-white/[0.06] hover:bg-white/[0.14] border border-white/10 text-white/70 hover:text-white flex items-center justify-center transition-colors cursor-pointer"
              title="Close Lyrics View"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        </div>

        {/* Language Pills & Add Language Bar */}
        <div className="relative z-10 px-6 py-2 flex flex-wrap items-center justify-between gap-2 shrink-0">
          <div className="flex flex-wrap items-center gap-1.5">
            <Languages className="w-3.5 h-3.5 text-white/50 mr-1" />
            {entries.length === 0 ? (
              <span className="text-xs text-white/50">
                No languages added yet — add Japanese, English, Romaji, or any language:
              </span>
            ) : (
              entries.map((entry) => {
                const isSelectedSingle =
                  layout === "single" && singleEntry?.language === entry.language;
                const isSelectedSide =
                  layout === "side-by-side" &&
                  (leftEntry?.language === entry.language ||
                    rightEntry?.language === entry.language);
                const active = isSelectedSingle || isSelectedSide;

                return (
                  <div
                    key={entry.language}
                    className={`inline-flex items-center rounded-full text-xs border transition-colors ${
                      active
                        ? "bg-white/[0.18] border-white/20 text-white font-semibold shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
                        : "bg-white/[0.05] border-white/10 text-white/65 hover:text-white hover:bg-white/[0.1]"
                    }`}
                  >
                    <button
                      type="button"
                      onClick={() => {
                        if (layout === "single") {
                          setSingleLang(entry.language);
                        } else {
                          if (leftLang !== entry.language) {
                            setRightLang(entry.language);
                          }
                        }
                      }}
                      className="px-3 py-1 cursor-pointer"
                    >
                      {entry.language}
                    </button>
                    {mode === "edit" && (
                      <button
                        type="button"
                        onClick={() => setConfirmDeleteLang(entry.language)}
                        className="pr-2 text-white/45 hover:text-[#FF83AC] cursor-pointer"
                        title={`Delete ${entry.language} lyrics`}
                      >
                        <X className="w-3 h-3" />
                      </button>
                    )}
                  </div>
                );
              })
            )}

            {addingLang ? (
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  addLanguage(customLang);
                }}
                className="inline-flex items-center gap-1 bg-white/[0.08] border border-white/25 rounded-full px-3 py-0.5"
              >
                <input
                  type="text"
                  autoFocus
                  value={customLang}
                  onChange={(e) => setCustomLang(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === "Escape") {
                      e.stopPropagation();
                      setAddingLang(false);
                      setCustomLang("");
                    }
                  }}
                  placeholder="Language (e.g. Japanese)"
                  className="w-36 bg-transparent text-xs text-white placeholder-white/40 focus:outline-none"
                />
                <button
                  type="submit"
                  className="text-white/80 hover:text-white p-0.5 cursor-pointer"
                >
                  <Check className="w-3.5 h-3.5" />
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setAddingLang(false);
                    setCustomLang("");
                  }}
                  className="text-white/45 hover:text-white p-0.5 cursor-pointer"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </form>
            ) : (
              <button
                type="button"
                onClick={() => setAddingLang(true)}
                className="inline-flex items-center gap-1 px-3 py-1 rounded-full text-xs font-medium bg-white/[0.06] border border-dashed border-white/20 text-white/80 hover:text-white hover:bg-white/[0.12] hover:border-white/35 transition-colors cursor-pointer"
              >
                <Plus className="w-3.5 h-3.5" />
                <span>Add Language</span>
              </button>
            )}
          </div>

          {/* Save Button */}
          {(dirty || mode === "edit") && (
            <button
              type="button"
              onClick={handleSave}
              disabled={saving || !dirty}
              className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-full text-xs font-semibold bg-white/[0.22] hover:bg-white/[0.3] border border-white/25 text-white disabled:bg-white/[0.05] disabled:border-white/10 disabled:text-white/35 transition-colors cursor-pointer"
            >
              {saving ? (
                <Loader2 className="w-3.5 h-3.5 animate-spin" />
              ) : (
                <Save className="w-3.5 h-3.5" />
              )}
              <span>{saving ? "Saving..." : "Save Lyrics"}</span>
            </button>
          )}
        </div>

        {/* Quick Preset Chips when adding or when empty */}
        {(addingLang || entries.length === 0) && availablePresets.length > 0 && (
          <div className="relative z-10 px-6 py-1.5 flex flex-wrap items-center gap-1.5 shrink-0">
            <span className="text-[11px] text-white/45 mr-1">Quick add:</span>
            {availablePresets.map((preset) => (
              <button
                key={preset}
                type="button"
                onClick={() => addLanguage(preset)}
                className="px-3 py-1 rounded-full text-[11px] bg-white/[0.06] hover:bg-white/[0.15] text-white/75 hover:text-white border border-white/12 transition-colors cursor-pointer"
              >
                + {preset}
              </button>
            ))}
          </div>
        )}

        {/* Delete Lyric Language Confirmation Banner */}
        {confirmDeleteLang && (
          <div className="relative z-10 mx-6 mt-2 px-4 py-2 rounded-2xl bg-[#FF83AC]/12 border border-[#FF83AC]/30 flex items-center justify-between gap-3 text-xs shrink-0">
            <div className="flex items-center gap-2 text-rose-100">
              <Trash2 className="w-3.5 h-3.5 text-[#FF83AC] shrink-0" />
              <span>
                Are you sure you want to delete <strong>{confirmDeleteLang}</strong> lyrics?
              </span>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={() => setConfirmDeleteLang(null)}
                className="px-3 py-1 rounded-full bg-white/[0.08] hover:bg-white/[0.14] text-white/80 text-xs cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  removeLanguage(confirmDeleteLang);
                  setConfirmDeleteLang(null);
                }}
                className="px-3 py-1 rounded-full bg-[#FF4757] hover:bg-[#ff5f6d] text-white font-semibold text-xs cursor-pointer"
              >
                Confirm Delete
              </button>
            </div>
          </div>
        )}

        {/* Status Toast */}
        {status && (
          <div
            className={`relative z-10 mx-6 mt-2 px-4 py-2 rounded-2xl text-xs flex items-center gap-2 border shrink-0 ${
              status.type === "success"
                ? "bg-white/[0.1] border-white/20 text-white"
                : "bg-rose-500/15 border-rose-500/35 text-rose-200"
            }`}
          >
            {status.type === "success" ? (
              <CheckCircle2 className="w-3.5 h-3.5 shrink-0" />
            ) : (
              <AlertCircle className="w-3.5 h-3.5 shrink-0" />
            )}
            <span>{status.message}</span>
          </div>
        )}

        {/* Main Content Area */}
        <div className="relative z-10 flex-1 min-h-0 overflow-hidden flex flex-col px-6 pb-6 pt-3">
          {entries.length === 0 ? (
            <div className="flex-1 flex flex-col items-center justify-center p-8 text-center rounded-3xl bg-white/[0.03] border border-white/[0.07]">
              <Languages className="w-11 h-11 text-white/20 mb-3" />
              <h3 className="text-sm font-medium text-white">
                Add multi-language lyrics for this song
              </h3>
              <p className="text-xs text-white/50 max-w-md mt-1.5 leading-relaxed">
                Add Japanese, English, Romaji, Malay, or any custom language above. View one
                language at a time or compare two languages side by side.
              </p>
            </div>
          ) : layout === "single" ? (
            /* Single Language View / Editor */
            <div className="flex-1 min-h-0 flex flex-col max-w-3xl w-full mx-auto rounded-3xl bg-white/[0.035] border border-white/[0.08] p-5">
              {singleEntry && (
                <>
                  <div className="flex items-center justify-between mb-3 shrink-0">
                    <span className="text-xs font-semibold uppercase tracking-wider text-white/70">
                      {singleEntry.language}
                    </span>
                    {mode === "edit" && (
                      <button
                        type="button"
                        onClick={() => setConfirmDeleteLang(singleEntry.language)}
                        className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] text-white/50 hover:text-[#FF83AC] hover:bg-white/[0.06] transition-colors cursor-pointer"
                      >
                        <Trash2 className="w-3 h-3" />
                        <span>Delete language</span>
                      </button>
                    )}
                  </div>

                  {mode === "read" ? (
                    <div
                      className="flex-1 overflow-y-auto scrollbar-none py-4"
                      style={READ_FADE_MASK}
                    >
                      <pre className="whitespace-pre-wrap font-sans text-sm leading-7 text-white/85 select-text">
                        {stripLrcTimestamps(singleEntry.content) ||
                          "No lyrics written yet for this language."}
                      </pre>
                    </div>
                  ) : (
                    <textarea
                      value={singleEntry.content}
                      onChange={(e) =>
                        updateContent(singleEntry.language, e.target.value)
                      }
                      placeholder={`Paste or type ${singleEntry.language} lyrics...`}
                      className="flex-1 w-full p-4 rounded-2xl bg-white/[0.05] border border-white/10 text-sm leading-7 text-white placeholder-white/35 focus:outline-none focus:border-white/30 resize-none"
                    />
                  )}
                </>
              )}
            </div>
          ) : (
            /* Side-by-Side View / Editor */
            <div className="flex-1 min-h-0 flex flex-col gap-3">
              {/* Column Language Selectors */}
              <div className="px-4 py-2 rounded-2xl bg-white/[0.04] border border-white/[0.08] grid grid-cols-[1fr_auto_1fr] items-center gap-3 shrink-0">
                <div className="flex items-center gap-2.5">
                  <span className="text-[11px] uppercase tracking-wider text-white/45 font-semibold">
                    Left
                  </span>
                  <FrostedSelectPill
                    value={leftEntry?.language ?? ""}
                    options={entryLanguages}
                    onChange={setLeftLang}
                    align="left"
                  />
                </div>

                <button
                  type="button"
                  onClick={swapSideBySide}
                  disabled={entries.length < 2}
                  className="w-8 h-8 rounded-full bg-white/[0.07] hover:bg-white/[0.15] border border-white/12 text-white/75 hover:text-white disabled:opacity-35 flex items-center justify-center transition-colors cursor-pointer"
                  title="Swap left and right languages"
                >
                  <ArrowLeftRight className="w-3.5 h-3.5" />
                </button>

                <div className="flex items-center gap-2.5 justify-end">
                  <span className="text-[11px] uppercase tracking-wider text-white/45 font-semibold">
                    Right
                  </span>
                  {entries.length >= 2 ? (
                    <FrostedSelectPill
                      value={rightEntry?.language ?? ""}
                      options={entryLanguages}
                      onChange={setRightLang}
                      align="right"
                    />
                  ) : (
                    <button
                      type="button"
                      onClick={() => setAddingLang(true)}
                      className="px-3 py-1 rounded-full text-xs font-medium bg-white/[0.12] hover:bg-white/[0.2] border border-white/18 text-white transition-colors cursor-pointer"
                    >
                      + Add 2nd Language
                    </button>
                  )}
                </div>
              </div>

              {/* Side-by-Side Columns */}
              <div className="flex-1 min-h-0 grid grid-cols-2 gap-4">
                {/* Left Column */}
                <div className="flex flex-col min-h-0 rounded-3xl bg-white/[0.035] border border-white/[0.08] p-5">
                  {leftEntry &&
                    (mode === "read" ? (
                      <div
                        ref={leftScrollRef}
                        onScroll={() => handlePaneScroll("left", false)}
                        className="flex-1 overflow-y-auto scrollbar-none py-3"
                        style={READ_FADE_MASK}
                      >
                        <pre className="whitespace-pre-wrap font-sans text-sm leading-7 text-white/90 select-text">
                          {stripLrcTimestamps(leftEntry.content) || "No lyrics written yet."}
                        </pre>
                      </div>
                    ) : (
                      <textarea
                        ref={leftTextareaRef}
                        onScroll={() => handlePaneScroll("left", true)}
                        value={leftEntry.content}
                        onChange={(e) =>
                          updateContent(leftEntry.language, e.target.value)
                        }
                        placeholder={`Paste or type ${leftEntry.language} lyrics...`}
                        className="flex-1 w-full p-3.5 rounded-2xl bg-white/[0.05] border border-white/10 text-sm leading-7 text-white placeholder-white/35 focus:outline-none focus:border-white/30 resize-none"
                      />
                    ))}
                </div>

                {/* Right Column */}
                <div className="flex flex-col min-h-0 rounded-3xl bg-white/[0.035] border border-white/[0.08] p-5">
                  {entries.length < 2 ? (
                    <div className="flex-1 flex flex-col items-center justify-center text-center p-6">
                      <p className="text-xs font-medium text-white/75 mb-3">
                        Add a second language to view side by side
                      </p>
                      <div className="flex flex-wrap justify-center gap-1.5 max-w-xs">
                        {availablePresets.slice(0, 6).map((preset) => (
                          <button
                            key={preset}
                            type="button"
                            onClick={() => addLanguage(preset)}
                            className="px-3 py-1 rounded-full text-xs bg-white/[0.06] hover:bg-white/[0.15] text-white/75 hover:text-white border border-white/12 transition-colors cursor-pointer"
                          >
                            + {preset}
                          </button>
                        ))}
                      </div>
                    </div>
                  ) : (
                    rightEntry &&
                    (mode === "read" ? (
                      <div
                        ref={rightScrollRef}
                        onScroll={() => handlePaneScroll("right", false)}
                        className="flex-1 overflow-y-auto scrollbar-none py-3"
                        style={READ_FADE_MASK}
                      >
                        <pre className="whitespace-pre-wrap font-sans text-sm leading-7 text-white/80 select-text">
                          {stripLrcTimestamps(rightEntry.content) || "No lyrics written yet."}
                        </pre>
                      </div>
                    ) : (
                      <textarea
                        ref={rightTextareaRef}
                        onScroll={() => handlePaneScroll("right", true)}
                        value={rightEntry.content}
                        onChange={(e) =>
                          updateContent(rightEntry.language, e.target.value)
                        }
                        placeholder={`Paste or type ${rightEntry.language} lyrics...`}
                        className="flex-1 w-full p-3.5 rounded-2xl bg-white/[0.05] border border-white/10 text-sm leading-7 text-white placeholder-white/35 focus:outline-none focus:border-white/30 resize-none"
                      />
                    ))
                  )}
                </div>
              </div>
            </div>
          )}
        </div>
      </motion.div>
    </div>
  );
};
