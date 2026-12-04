import React, { useEffect, useRef, useState } from "react";
import {
  AlertCircle,
  ArrowLeftRight,
  BookOpen,
  Check,
  CheckCircle2,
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

  return (
    <div className="fixed inset-0 z-40 bg-slate-950/90 backdrop-blur-sm flex items-center justify-center p-5">
      <div className="w-full max-w-5xl h-[86vh] bg-slate-900 border border-slate-800 rounded-xl flex flex-col overflow-hidden shadow-2xl shadow-black/70">
        {/* Top Bar */}
        <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between gap-4 shrink-0">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-10 h-10 rounded-md bg-slate-800 border border-slate-700/60 overflow-hidden shrink-0 flex items-center justify-center">
              {coverUrl ? (
                <img src={coverUrl} alt="" className="w-full h-full object-cover" />
              ) : (
                <Music2 className="w-5 h-5 text-slate-600" />
              )}
            </div>
            <div className="min-w-0">
              <h2 className="text-sm font-semibold text-slate-100 truncate">
                {track.title}
              </h2>
              <p className="text-xs text-slate-400 truncate">
                {track.artist} · {track.album}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            {/* Single vs Side-by-Side Toggle */}
            <div className="flex items-center bg-slate-950 border border-slate-800 rounded-md p-0.5 text-xs">
              <button
                type="button"
                onClick={() => setLayout("single")}
                className={`flex items-center gap-1.5 px-2.5 py-1 rounded transition-colors cursor-pointer ${
                  layout === "single"
                    ? "bg-teal-500/20 text-teal-300 font-medium"
                    : "text-slate-400 hover:text-slate-200"
                }`}
                title="Display one language"
              >
                <FileText className="w-3.5 h-3.5" />
                <span>Single</span>
              </button>
              <button
                type="button"
                onClick={() => setLayout("side-by-side")}
                className={`flex items-center gap-1.5 px-2.5 py-1 rounded transition-colors cursor-pointer ${
                  layout === "side-by-side"
                    ? "bg-teal-500/20 text-teal-300 font-medium"
                    : "text-slate-400 hover:text-slate-200"
                }`}
                title="Compare two languages side by side"
              >
                <Columns2 className="w-3.5 h-3.5" />
                <span>Side by Side</span>
              </button>
            </div>

            {/* Sync Scroll Toggle (Side by Side mode) */}
            {layout === "side-by-side" && (
              <button
                type="button"
                onClick={() => setSyncScroll((s) => !s)}
                className={`flex items-center gap-1.5 px-2.5 py-1.5 rounded-md text-xs border transition-colors cursor-pointer ${
                  syncScroll
                    ? "bg-teal-500/15 border-teal-500/40 text-teal-300 font-medium"
                    : "bg-slate-950 border-slate-800 text-slate-400 hover:text-slate-200"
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

            {/* Read vs Edit Toggle */}
            <div className="flex items-center bg-slate-950 border border-slate-800 rounded-md p-0.5 text-xs">
              <button
                type="button"
                onClick={() => setMode("read")}
                className={`flex items-center gap-1.5 px-2.5 py-1 rounded transition-colors cursor-pointer ${
                  mode === "read"
                    ? "bg-slate-800 text-slate-100 font-medium"
                    : "text-slate-400 hover:text-slate-200"
                }`}
              >
                <BookOpen className="w-3.5 h-3.5" />
                <span>Read</span>
              </button>
              <button
                type="button"
                onClick={() => setMode("edit")}
                className={`flex items-center gap-1.5 px-2.5 py-1 rounded transition-colors cursor-pointer ${
                  mode === "edit"
                    ? "bg-slate-800 text-slate-100 font-medium"
                    : "text-slate-400 hover:text-slate-200"
                }`}
              >
                <Pencil className="w-3.5 h-3.5" />
                <span>Edit</span>
              </button>
            </div>

            <button
              type="button"
              onClick={onClose}
              className="p-1.5 rounded-md text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors cursor-pointer"
              title="Close Lyrics View"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        </div>

        {/* Language Pills & Add Language Bar */}
        <div className="px-5 py-2.5 bg-slate-950/60 border-b border-slate-800/80 flex flex-wrap items-center justify-between gap-2 shrink-0">
          <div className="flex flex-wrap items-center gap-1.5">
            <Languages className="w-3.5 h-3.5 text-teal-400 mr-1" />
            {entries.length === 0 ? (
              <span className="text-xs text-slate-500">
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
                    className={`inline-flex items-center gap-1 rounded-md text-xs border transition-colors ${
                      active
                        ? "bg-teal-500/15 border-teal-500/40 text-teal-300"
                        : "bg-slate-900 border-slate-800 text-slate-400 hover:text-slate-200"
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
                      className="px-2.5 py-1 cursor-pointer"
                    >
                      {entry.language}
                    </button>
                    {mode === "edit" && (
                      <button
                        type="button"
                        onClick={() => setConfirmDeleteLang(entry.language)}
                        className="pr-1.5 text-slate-500 hover:text-rose-400 cursor-pointer"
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
                className="inline-flex items-center gap-1 bg-slate-900 border border-teal-500/50 rounded-md px-2 py-0.5"
              >
                <input
                  type="text"
                  autoFocus
                  value={customLang}
                  onChange={(e) => setCustomLang(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === "Escape") {
                      setAddingLang(false);
                      setCustomLang("");
                    }
                  }}
                  placeholder="Language (e.g. Japanese)"
                  className="w-36 bg-transparent text-xs text-slate-100 placeholder-slate-500 focus:outline-none"
                />
                <button
                  type="submit"
                  className="text-teal-400 hover:text-teal-300 p-0.5 cursor-pointer"
                >
                  <Check className="w-3.5 h-3.5" />
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setAddingLang(false);
                    setCustomLang("");
                  }}
                  className="text-slate-500 hover:text-slate-300 p-0.5 cursor-pointer"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </form>
            ) : (
              <button
                type="button"
                onClick={() => setAddingLang(true)}
                className="inline-flex items-center gap-1 px-2.5 py-1 rounded-md text-xs font-medium bg-slate-900 border border-dashed border-slate-700 text-teal-400 hover:border-teal-500/60 hover:bg-slate-800 transition-colors cursor-pointer"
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
              className="inline-flex items-center gap-1.5 px-3 py-1 rounded-md text-xs font-medium bg-teal-500 hover:bg-teal-400 text-slate-950 disabled:bg-slate-800 disabled:text-slate-500 transition-colors cursor-pointer"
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
          <div className="px-5 py-2 bg-slate-950/40 border-b border-slate-800/60 flex flex-wrap items-center gap-1.5 shrink-0">
            <span className="text-[11px] text-slate-500 mr-1">Quick add:</span>
            {availablePresets.map((preset) => (
              <button
                key={preset}
                type="button"
                onClick={() => addLanguage(preset)}
                className="px-2 py-0.5 rounded text-[11px] bg-slate-800/80 hover:bg-teal-500/20 text-slate-300 hover:text-teal-300 border border-slate-700/70 transition-colors cursor-pointer"
              >
                + {preset}
              </button>
            ))}
          </div>
        )}

        {/* Delete Lyric Language Confirmation Banner */}
        {confirmDeleteLang && (
          <div className="px-5 py-2.5 bg-rose-500/15 border-b border-rose-500/40 flex items-center justify-between gap-3 text-xs shrink-0">
            <div className="flex items-center gap-2 text-rose-200">
              <Trash2 className="w-3.5 h-3.5 text-rose-400 shrink-0" />
              <span>
                Are you sure you want to delete <strong>{confirmDeleteLang}</strong> lyrics?
              </span>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={() => setConfirmDeleteLang(null)}
                className="px-2.5 py-1 rounded bg-slate-800 hover:bg-slate-700 text-slate-200 text-xs cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  removeLanguage(confirmDeleteLang);
                  setConfirmDeleteLang(null);
                }}
                className="px-2.5 py-1 rounded bg-rose-500 hover:bg-rose-400 text-slate-950 font-semibold text-xs cursor-pointer"
              >
                Confirm Delete
              </button>
            </div>
          </div>
        )}

        {/* Status Toast */}
        {status && (
          <div
            className={`px-5 py-2 text-xs flex items-center gap-2 border-b shrink-0 ${
              status.type === "success"
                ? "bg-teal-500/10 border-teal-500/30 text-teal-300"
                : "bg-rose-500/10 border-rose-500/30 text-rose-300"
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
        <div className="flex-1 min-h-0 overflow-hidden flex flex-col">
          {entries.length === 0 ? (
            <div className="flex-1 flex flex-col items-center justify-center p-8 text-center">
              <Languages className="w-11 h-11 text-slate-700 mb-3" />
              <h3 className="text-sm font-medium text-slate-200">
                Add multi-language lyrics for this song
              </h3>
              <p className="text-xs text-slate-500 max-w-md mt-1.5 leading-relaxed">
                Add Japanese, English, Romaji, Malay, or any custom language above. View one
                language at a time or compare two languages side by side.
              </p>
            </div>
          ) : layout === "single" ? (
            /* Single Language View / Editor */
            <div className="flex-1 min-h-0 flex flex-col max-w-3xl w-full mx-auto p-6">
              {singleEntry && (
                <>
                  <div className="flex items-center justify-between mb-3 shrink-0">
                    <span className="text-xs font-semibold uppercase tracking-wider text-teal-400">
                      {singleEntry.language}
                    </span>
                    {mode === "edit" && (
                      <button
                        type="button"
                        onClick={() => setConfirmDeleteLang(singleEntry.language)}
                        className="inline-flex items-center gap-1 text-[11px] text-slate-500 hover:text-rose-400 cursor-pointer"
                      >
                        <Trash2 className="w-3 h-3" />
                        <span>Delete language</span>
                      </button>
                    )}
                  </div>

                  {mode === "read" ? (
                    <div className="flex-1 overflow-y-auto pr-2">
                      <pre className="whitespace-pre-wrap font-sans text-sm leading-7 text-slate-200 select-text">
                        {stripLrcTimestamps(singleEntry.content) || "No lyrics written yet for this language."}
                      </pre>
                    </div>
                  ) : (
                    <textarea
                      value={singleEntry.content}
                      onChange={(e) =>
                        updateContent(singleEntry.language, e.target.value)
                      }
                      placeholder={`Paste or type ${singleEntry.language} lyrics...`}
                      className="flex-1 w-full p-4 rounded-lg bg-slate-950 border border-slate-800 text-sm leading-7 text-slate-100 placeholder-slate-600 focus:outline-none focus:border-teal-500/60 resize-none"
                    />
                  )}
                </>
              )}
            </div>
          ) : (
            /* Side-by-Side View / Editor */
            <div className="flex-1 min-h-0 flex flex-col">
              {/* Column Language Selectors */}
              <div className="px-5 py-2.5 border-b border-slate-800/70 grid grid-cols-[1fr_auto_1fr] items-center gap-3 shrink-0 bg-slate-900/50">
                <div className="flex items-center gap-2">
                  <span className="text-[11px] uppercase tracking-wider text-slate-500 font-medium">
                    Left:
                  </span>
                  <select
                    value={leftEntry?.language ?? ""}
                    onChange={(e) => setLeftLang(e.target.value)}
                    className="px-2.5 py-1 rounded bg-slate-950 border border-slate-800 text-xs text-teal-300 focus:outline-none focus:border-teal-500/60"
                  >
                    {entries.map((e) => (
                      <option key={e.language} value={e.language}>
                        {e.language}
                      </option>
                    ))}
                  </select>
                </div>

                <button
                  type="button"
                  onClick={swapSideBySide}
                  disabled={entries.length < 2}
                  className="p-1.5 rounded-md bg-slate-950 border border-slate-800 text-slate-400 hover:text-teal-300 hover:border-teal-500/50 disabled:opacity-40 transition-colors cursor-pointer"
                  title="Swap left and right languages"
                >
                  <ArrowLeftRight className="w-3.5 h-3.5" />
                </button>

                <div className="flex items-center gap-2 justify-end">
                  <span className="text-[11px] uppercase tracking-wider text-slate-500 font-medium">
                    Right:
                  </span>
                  {entries.length >= 2 ? (
                    <select
                      value={rightEntry?.language ?? ""}
                      onChange={(e) => setRightLang(e.target.value)}
                      className="px-2.5 py-1 rounded bg-slate-950 border border-slate-800 text-xs text-teal-300 focus:outline-none focus:border-teal-500/60"
                    >
                      {entries.map((e) => (
                        <option key={e.language} value={e.language}>
                          {e.language}
                        </option>
                      ))}
                    </select>
                  ) : (
                    <button
                      type="button"
                      onClick={() => setAddingLang(true)}
                      className="px-2.5 py-1 rounded text-xs bg-teal-500/15 border border-teal-500/40 text-teal-300 hover:bg-teal-500/25 cursor-pointer"
                    >
                      + Add 2nd Language
                    </button>
                  )}
                </div>
              </div>

              {/* Side-by-Side Columns */}
              <div className="flex-1 min-h-0 grid grid-cols-2 divide-x divide-slate-800/80">
                {/* Left Column */}
                <div className="flex flex-col min-h-0 p-5">
                  {leftEntry &&
                    (mode === "read" ? (
                      <div
                        ref={leftScrollRef}
                        onScroll={() => handlePaneScroll("left", false)}
                        className="flex-1 overflow-y-auto pr-2"
                      >
                        <pre className="whitespace-pre-wrap font-sans text-sm leading-7 text-slate-100 select-text">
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
                        className="flex-1 w-full p-3.5 rounded-lg bg-slate-950 border border-slate-800 text-sm leading-7 text-slate-100 placeholder-slate-600 focus:outline-none focus:border-teal-500/60 resize-none"
                      />
                    ))}
                </div>

                {/* Right Column */}
                <div className="flex flex-col min-h-0 p-5">
                  {entries.length < 2 ? (
                    <div className="flex-1 flex flex-col items-center justify-center text-center p-6">
                      <p className="text-xs font-medium text-slate-300 mb-2">
                        Add a second language to view side by side
                      </p>
                      <div className="flex flex-wrap justify-center gap-1.5 max-w-xs">
                        {availablePresets.slice(0, 6).map((preset) => (
                          <button
                            key={preset}
                            type="button"
                            onClick={() => addLanguage(preset)}
                            className="px-2.5 py-1 rounded text-xs bg-slate-800 hover:bg-teal-500/20 text-slate-300 hover:text-teal-300 border border-slate-700 cursor-pointer"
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
                        className="flex-1 overflow-y-auto pr-2"
                      >
                        <pre className="whitespace-pre-wrap font-sans text-sm leading-7 text-slate-200 select-text">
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
                        className="flex-1 w-full p-3.5 rounded-lg bg-slate-950 border border-slate-800 text-sm leading-7 text-slate-100 placeholder-slate-600 focus:outline-none focus:border-teal-500/60 resize-none"
                      />
                    ))
                  )}
                </div>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
