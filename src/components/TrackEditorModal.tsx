import React, { useEffect, useMemo, useRef, useState } from "react";
import {
  AlertCircle,
  Check,
  CheckCircle2,
  ClipboardPaste,
  Columns2,
  Disc3,
  Globe,
  ImagePlus,
  Languages,
  Layers,
  Loader2,
  Music2,
  Plus,
  Save,
  Search,
  Sparkles,
  Trash2,
  X,
} from "lucide-react";

import type {
  BatchFetchLyricsRequest,
  BatchFetchLyricsSummary,
  BatchTagUpdate,
  ClipboardImage,
  LyricEntry,
  OnlineLyricResult,
  TagUpdate,
  Track,
} from "../types/music";
import {
  api,
  extractImageFromClipboardData,
  getCoverUrl,
  pickCoverImage,
  readCoverImageFile,
  readImageFromClipboard,
} from "../lib/api";
import { ImageCropModal } from "./ImageCropModal";
import { formatDuration, formatFileSize } from "../lib/format";
import { LANGUAGE_PRESETS } from "./LyricsStudio";

const TRANSLATE_TARGETS = [
  { code: "en", label: "English" },
  { code: "romaji", label: "Romaji" },
  { code: "ms", label: "Malay" },
  { code: "id", label: "Indonesian" },
  { code: "ja", label: "Japanese" },
  { code: "ko", label: "Korean" },
  { code: "zh-CN", label: "Chinese" },
  { code: "ar", label: "Arabic" },
  { code: "es", label: "Spanish" },
  { code: "fr", label: "French" },
];

interface TrackEditorModalProps {
  tracks: Track[];
  onSaveTrackTags: (update: TagUpdate) => Promise<void>;
  onBatchSaveTags: (update: BatchTagUpdate) => Promise<void>;
  onBatchFetchLyrics: (
    request: BatchFetchLyricsRequest
  ) => Promise<BatchFetchLyricsSummary>;
  onOpenLyricsStudio: (track: Track, layout: "single" | "side-by-side") => void;
  onClose: () => void;
}

export const TrackEditorModal: React.FC<TrackEditorModalProps> = ({
  tracks,
  onSaveTrackTags,
  onBatchSaveTags,
  onBatchFetchLyrics,
  onOpenLyricsStudio,
  onClose,
}) => {
  const titleInputRef = useRef<HTMLInputElement>(null);
  const isBatch = tracks.length > 1;
  const activeTrack = !isBatch ? tracks[0] ?? null : null;

  // Single-track editor fields
  const [title, setTitle] = useState("");
  const [artist, setArtist] = useState("");
  const [album, setAlbum] = useState("");
  const [genre, setGenre] = useState("");
  const [lyricEntries, setLyricEntries] = useState<LyricEntry[]>([]);
  const [activeLang, setActiveLang] = useState<string>("");
  const [addingLang, setAddingLang] = useState(false);
  const [newLangInput, setNewLangInput] = useState("");
  const [confirmDeleteLang, setConfirmDeleteLang] = useState<string | null>(null);
  const [lyricsDirty, setLyricsDirty] = useState(false);
  const [pendingCoverPath, setPendingCoverPath] = useState<string | null>(null);
  const [pastedCover, setPastedCover] = useState<ClipboardImage | null>(null);
  const [cropCandidate, setCropCandidate] = useState<ClipboardImage | null>(null);

  // Online lyrics search state (single track)
  const [onlinePanelOpen, setOnlinePanelOpen] = useState(false);
  const [onlineSearching, setOnlineSearching] = useState(false);
  const [onlineResults, setOnlineResults] = useState<OnlineLyricResult[]>([]);
  const [onlineSearchTitle, setOnlineSearchTitle] = useState("");
  const [onlineSearchArtist, setOnlineSearchArtist] = useState("");
  const [onlineError, setOnlineError] = useState<string | null>(null);

  // Translate / Romaji helper state (single track)
  const [translateBarOpen, setTranslateBarOpen] = useState(false);
  const [translateTarget, setTranslateTarget] = useState("en");
  const [translating, setTranslating] = useState(false);

  // Batch editor fields
  const [batchArtist, setBatchArtist] = useState("");
  const [batchAlbum, setBatchAlbum] = useState("");
  const [batchGenre, setBatchGenre] = useState("");
  const [batchArtistDirty, setBatchArtistDirty] = useState(false);
  const [batchAlbumDirty, setBatchAlbumDirty] = useState(false);
  const [batchGenreDirty, setBatchGenreDirty] = useState(false);
  const [batchTranslateCode, setBatchTranslateCode] = useState<string>("en");
  const [batchIncludeRomaji, setBatchIncludeRomaji] = useState<boolean>(true);
  const [batchOverwriteLyrics, setBatchOverwriteLyrics] = useState<boolean>(false);
  const [batchFetchingLyrics, setBatchFetchingLyrics] = useState<boolean>(false);

  const [saving, setSaving] = useState(false);
  const [status, setStatus] = useState<{
    type: "success" | "error";
    message: string;
  } | null>(null);

  const batchCommon = useMemo(() => {
    if (!isBatch)
      return {
        artist: "",
        album: "",
        genre: "",
        mixedArtist: false,
        mixedAlbum: false,
        mixedGenre: false,
      };
    const artists = new Set(tracks.map((t) => t.artist));
    const albums = new Set(tracks.map((t) => t.album));
    const genres = new Set(tracks.map((t) => t.genre || ""));
    return {
      artist: artists.size === 1 ? tracks[0].artist : "",
      album: albums.size === 1 ? tracks[0].album : "",
      genre: genres.size === 1 ? tracks[0].genre || "" : "",
      mixedArtist: artists.size > 1,
      mixedAlbum: albums.size > 1,
      mixedGenre: genres.size > 1,
    };
  }, [isBatch, tracks]);

  const batchKey = useMemo(
    () => (isBatch ? tracks.map((t) => t.path).join("|") : ""),
    [isBatch, tracks]
  );

  // Sync single track form when opened or refreshed after save
  useEffect(() => {
    if (activeTrack) {
      setTitle(activeTrack.title);
      setArtist(activeTrack.artist);
      setAlbum(activeTrack.album);
      setGenre(activeTrack.genre || "");
      setOnlineSearchTitle(activeTrack.title);
      setOnlineSearchArtist(
        activeTrack.artist === "Unknown Artist" ? "" : activeTrack.artist
      );
      const entries = activeTrack.lyricEntries.map((e) => ({ ...e }));
      setLyricEntries(entries);
      setActiveLang((prev) =>
        entries.some((e) => e.language === prev)
          ? prev
          : entries[0]?.language ?? ""
      );
      setAddingLang(false);
      setNewLangInput("");
      setConfirmDeleteLang(null);
      setLyricsDirty(false);
      setPendingCoverPath(null);
      setPastedCover(null);
      setOnlinePanelOpen(false);
      setOnlineResults([]);
      setOnlineError(null);
      setTranslateBarOpen(false);
      setStatus(null);
    }
  }, [
    activeTrack?.path,
    activeTrack?.modifiedMs,
    activeTrack?.title,
    activeTrack?.artist,
    activeTrack?.album,
    activeTrack?.genre,
    activeTrack?.lyrics,
    activeTrack?.coverHash,
  ]);

  // Focus title field on open
  useEffect(() => {
    if (!isBatch && activeTrack) {
      const id = window.setTimeout(() => {
        titleInputRef.current?.focus();
      }, 40);
      return () => window.clearTimeout(id);
    }
  }, [isBatch, activeTrack?.path]);

  // Sync batch form
  useEffect(() => {
    if (isBatch) {
      setBatchArtist(batchCommon.artist);
      setBatchAlbum(batchCommon.album);
      setBatchGenre(batchCommon.genre);
      setBatchArtistDirty(false);
      setBatchAlbumDirty(false);
      setBatchGenreDirty(false);
      setStatus(null);
    }
  }, [batchKey, isBatch, batchCommon.artist, batchCommon.album, batchCommon.genre]);

  // Ctrl+V clipboard image paste support inside the modal
  useEffect(() => {
    if (isBatch || !activeTrack) return;
    const onPaste = async (e: ClipboardEvent) => {
      const img = await extractImageFromClipboardData(e.clipboardData);
      if (img) {
        e.preventDefault();
        setCropCandidate(img);
        setStatus(null);
      }
    };
    window.addEventListener("paste", onPaste);
    return () => window.removeEventListener("paste", onPaste);
  }, [isBatch, activeTrack?.path]);

  // Escape closes modal
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        if (confirmDeleteLang) {
          setConfirmDeleteLang(null);
        } else {
          onClose();
        }
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [confirmDeleteLang, onClose]);

  const singleDirty =
    activeTrack !== null &&
    (title !== activeTrack.title ||
      artist !== activeTrack.artist ||
      album !== activeTrack.album ||
      genre !== (activeTrack.genre || "") ||
      lyricsDirty ||
      pendingCoverPath !== null ||
      pastedCover !== null);

  const upsertLanguageContent = (language: string, content: string) => {
    setLyricEntries((prev) => {
      const idx = prev.findIndex(
        (e) => e.language.toLowerCase() === language.toLowerCase()
      );
      if (idx >= 0) {
        const copy = [...prev];
        copy[idx] = { ...copy[idx], content };
        return copy;
      }
      return [...prev, { language, content }];
    });
    setActiveLang(language);
    setLyricsDirty(true);
  };

  const handleAddLanguage = (langName: string) => {
    const trimmed = langName.trim();
    if (!trimmed) return;
    const existing = lyricEntries.find(
      (e) => e.language.toLowerCase() === trimmed.toLowerCase()
    );
    if (existing) {
      setActiveLang(existing.language);
      setAddingLang(false);
      setNewLangInput("");
      return;
    }
    setLyricEntries((prev) => [...prev, { language: trimmed, content: "" }]);
    setActiveLang(trimmed);
    setLyricsDirty(true);
    setAddingLang(false);
    setNewLangInput("");
    setStatus(null);
  };

  const confirmRemoveLanguage = () => {
    if (!confirmDeleteLang) return;
    const target = confirmDeleteLang;
    const next = lyricEntries.filter((e) => e.language !== target);
    setLyricEntries(next);
    if (activeLang === target) {
      setActiveLang(next[0]?.language ?? "");
    }
    setLyricsDirty(true);
    setConfirmDeleteLang(null);
    setStatus(null);
  };

  const handleLyricTextChange = (value: string) => {
    if (lyricEntries.length === 0) {
      setLyricEntries([{ language: "English", content: value }]);
      setActiveLang("English");
    } else {
      const targetLang = activeLang || lyricEntries[0].language;
      setLyricEntries((prev) =>
        prev.map((e) => (e.language === targetLang ? { ...e, content: value } : e))
      );
    }
    setLyricsDirty(true);
    setStatus(null);
  };

  const runOnlineSearch = async (searchTitle: string, searchArtist: string) => {
    if (!activeTrack) return;
    setOnlinePanelOpen(true);
    setOnlineSearching(true);
    setOnlineError(null);
    try {
      const results = await api.searchOnlineLyrics(
        searchTitle.trim() || activeTrack.title,
        searchArtist.trim(),
        album.trim(),
        activeTrack.durationMs
      );
      setOnlineResults(results);
      if (results.length === 0) {
        setOnlineError("No lyrics found on LRCLIB. Try adjusting the title or artist above.");
      }
    } catch (err) {
      setOnlineError(err instanceof Error ? err.message : String(err));
    } finally {
      setOnlineSearching(false);
    }
  };

  const handleApplyOnlineResult = (res: OnlineLyricResult) => {
    upsertLanguageContent(res.detectedLanguage, res.lyrics);
    setOnlinePanelOpen(false);
    setStatus({
      type: "success",
      message: `Loaded ${res.detectedLanguage} lyrics from LRCLIB — click Save Tags to embed`,
    });
  };

  const handleGenerateTranslation = async () => {
    const sourceEntry =
      lyricEntries.find((e) => e.language === activeLang) ?? lyricEntries[0];
    if (!sourceEntry || !sourceEntry.content.trim()) {
      setStatus({ type: "error", message: "Current language tab has no lyrics to translate." });
      return;
    }

    setTranslating(true);
    setStatus(null);
    try {
      const targetMeta =
        TRANSLATE_TARGETS.find((t) => t.code === translateTarget) ??
        TRANSLATE_TARGETS[0];
      const apiLangCode = translateTarget === "romaji" ? "en" : translateTarget;
      const result = await api.translateLyrics(sourceEntry.content, apiLangCode);

      if (translateTarget === "romaji") {
        if (!result.romanizedText || !result.romanizedText.trim()) {
          setStatus({
            type: "error",
            message: "No romanization returned for this script.",
          });
          return;
        }
        upsertLanguageContent("Romaji", result.romanizedText);
        setStatus({
          type: "success",
          message: "Generated Romaji tab — click Save Tags to embed",
        });
      } else {
        upsertLanguageContent(targetMeta.label, result.translatedText);
        setStatus({
          type: "success",
          message: `Generated ${targetMeta.label} translation — click Save Tags to embed`,
        });
      }
      setTranslateBarOpen(false);
    } catch (err) {
      setStatus({
        type: "error",
        message: err instanceof Error ? err.message : String(err),
      });
    } finally {
      setTranslating(false);
    }
  };

  const handlePickCover = async () => {
    const picked = await pickCoverImage();
    if (!picked) return;
    setStatus(null);
    try {
      const loaded = await readCoverImageFile(picked);
      setCropCandidate(loaded);
    } catch {
      setPendingCoverPath(picked);
      setPastedCover(null);
    }
  };

  const handlePasteCoverButton = async () => {
    setStatus(null);
    try {
      const img = await readImageFromClipboard();
      if (!img) {
        setStatus({
          type: "error",
          message: "No image found in clipboard. Copy an image first, then paste.",
        });
        return;
      }
      setCropCandidate(img);
    } catch (err) {
      setStatus({
        type: "error",
        message: err instanceof Error ? err.message : String(err),
      });
    }
  };

  const handleSingleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeTrack || !singleDirty) return;
    setSaving(true);
    setStatus(null);
    try {
      await onSaveTrackTags({
        path: activeTrack.path,
        title,
        artist,
        album,
        genre,
        lyricEntries,
        coverImagePath: pendingCoverPath ?? undefined,
        coverImageBytes: pastedCover?.bytes,
        coverImageMime: pastedCover?.mime,
      });
      setPendingCoverPath(null);
      setPastedCover(null);
      setLyricsDirty(false);
      setStatus({ type: "success", message: "Tags & lyrics saved to audio file" });
    } catch (err) {
      setStatus({
        type: "error",
        message: err instanceof Error ? err.message : String(err),
      });
    } finally {
      setSaving(false);
    }
  };

  const handleBatchSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!isBatch || (!batchArtistDirty && !batchAlbumDirty && !batchGenreDirty)) return;
    setSaving(true);
    setStatus(null);
    try {
      await onBatchSaveTags({
        paths: tracks.map((t) => t.path),
        artist: batchArtistDirty ? batchArtist : undefined,
        album: batchAlbumDirty ? batchAlbum : undefined,
        genre: batchGenreDirty ? batchGenre : undefined,
      });
      setBatchArtistDirty(false);
      setBatchAlbumDirty(false);
      setBatchGenreDirty(false);
      setStatus({
        type: "success",
        message: `Updated ${tracks.length} audio files`,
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

  const handleBatchFetchOnline = async () => {
    setBatchFetchingLyrics(true);
    setStatus(null);
    try {
      const targetMeta = TRANSLATE_TARGETS.find(
        (t) => t.code === batchTranslateCode && t.code !== "romaji"
      );
      const summary = await onBatchFetchLyrics({
        paths: tracks.map((t) => t.path),
        overwriteExisting: batchOverwriteLyrics,
        translateToCode: batchTranslateCode || undefined,
        translateToLabel: targetMeta?.label,
        includeRomaji: batchIncludeRomaji,
      });
      setStatus({
        type: "success",
        message: `Online lyrics complete: ${summary.fetchedCount} fetched, ${summary.skippedCount} skipped, ${summary.notFoundCount} not found.`,
      });
    } catch (err) {
      setStatus({
        type: "error",
        message: err instanceof Error ? err.message : String(err),
      });
    } finally {
      setBatchFetchingLyrics(false);
    }
  };

  if (!isBatch && !activeTrack) return null;

  const currentLyricEntry =
    lyricEntries.find((e) => e.language === activeLang) ?? lyricEntries[0] ?? null;

  const existingLangSet = new Set(lyricEntries.map((e) => e.language.toLowerCase()));
  const quickPresets = LANGUAGE_PRESETS.filter(
    (p) => !existingLangSet.has(p.toLowerCase())
  ).slice(0, 6);

  return (
    <div
      className="fixed inset-0 z-40 bg-slate-950/85 backdrop-blur-sm flex items-center justify-center p-5"
      onClick={onClose}
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className={`w-full ${
          isBatch ? "max-w-xl" : "max-w-3xl"
        } max-h-[88vh] bg-slate-900 border border-slate-800 rounded-xl shadow-2xl shadow-black/75 flex flex-col overflow-hidden`}
      >
        {/* Header */}
        <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between shrink-0">
          <div className="flex items-center gap-2.5 min-w-0">
            {isBatch ? (
              <Layers className="w-4 h-4 text-teal-400 shrink-0" />
            ) : (
              <Disc3 className="w-4 h-4 text-teal-400 shrink-0" />
            )}
            <h2 className="text-sm font-semibold text-slate-100 truncate">
              {isBatch
                ? `Batch Edit (${tracks.length} Tracks)`
                : "Edit Music Details"}
            </h2>
          </div>

          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-md text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors cursor-pointer"
            title="Close"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Body */}
        {isBatch ? (
          <form onSubmit={handleBatchSave} className="flex flex-col flex-1 min-h-0">
            <div className="p-5 space-y-4 overflow-y-auto flex-1">
              <div className="space-y-3">
                <div>
                  <label className="block text-[11px] font-medium uppercase tracking-wider text-slate-400 mb-1">
                    Artist
                  </label>
                  <input
                    type="text"
                    value={batchArtist}
                    onChange={(e) => {
                      setBatchArtist(e.target.value);
                      setBatchArtistDirty(true);
                      setStatus(null);
                    }}
                    placeholder={
                      batchCommon.mixedArtist
                        ? "Multiple values (leave unchanged)"
                        : "Artist name"
                    }
                    className="w-full px-3 py-1.5 text-xs bg-slate-950 border border-slate-800 rounded-md text-slate-100 placeholder-slate-500 focus:outline-none focus:border-teal-500/60"
                  />
                </div>

                <div>
                  <label className="block text-[11px] font-medium uppercase tracking-wider text-slate-400 mb-1">
                    Album
                  </label>
                  <input
                    type="text"
                    value={batchAlbum}
                    onChange={(e) => {
                      setBatchAlbum(e.target.value);
                      setBatchAlbumDirty(true);
                      setStatus(null);
                    }}
                    placeholder={
                      batchCommon.mixedAlbum
                        ? "Multiple values (leave unchanged)"
                        : "Album name"
                    }
                    className="w-full px-3 py-1.5 text-xs bg-slate-950 border border-slate-800 rounded-md text-slate-100 placeholder-slate-500 focus:outline-none focus:border-teal-500/60"
                  />
                </div>

                <div>
                  <label className="block text-[11px] font-medium uppercase tracking-wider text-slate-400 mb-1">
                    Genre
                  </label>
                  <input
                    type="text"
                    value={batchGenre}
                    onChange={(e) => {
                      setBatchGenre(e.target.value);
                      setBatchGenreDirty(true);
                      setStatus(null);
                    }}
                    placeholder={
                      batchCommon.mixedGenre
                        ? "Multiple values (leave unchanged)"
                        : "e.g. Malay Pop, J-Pop, Rock"
                    }
                    className="w-full px-3 py-1.5 text-xs bg-slate-950 border border-slate-800 rounded-md text-slate-100 placeholder-slate-500 focus:outline-none focus:border-teal-500/60"
                  />
                </div>
              </div>

              {/* Batch Auto-Fetch Online Lyrics Card */}
              <div className="p-3.5 rounded-lg bg-slate-950/80 border border-slate-800 space-y-3">
                <div className="flex items-center gap-2">
                  <Globe className="w-4 h-4 text-teal-400" />
                  <span className="text-xs font-semibold text-slate-100">
                    Auto-Fetch Lyrics Online (LRCLIB)
                  </span>
                </div>

                <div className="flex flex-wrap items-center gap-3 text-xs">
                  <label className="flex items-center gap-2 text-slate-300">
                    <span>Also translate to:</span>
                    <select
                      value={batchTranslateCode}
                      onChange={(e) => setBatchTranslateCode(e.target.value)}
                      className="px-2 py-1 rounded bg-slate-900 border border-slate-800 text-xs text-teal-300 focus:outline-none"
                    >
                      <option value="">None (Original only)</option>
                      {TRANSLATE_TARGETS.filter((t) => t.code !== "romaji").map((t) => (
                        <option key={t.code} value={t.code}>
                          {t.label}
                        </option>
                      ))}
                    </select>
                  </label>

                  <label className="inline-flex items-center gap-1.5 text-slate-300 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={batchIncludeRomaji}
                      onChange={(e) => setBatchIncludeRomaji(e.target.checked)}
                      className="accent-teal-500"
                    />
                    <span>Include Romaji</span>
                  </label>

                  <label className="inline-flex items-center gap-1.5 text-slate-400 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={batchOverwriteLyrics}
                      onChange={(e) => setBatchOverwriteLyrics(e.target.checked)}
                      className="accent-teal-500"
                    />
                    <span>Overwrite existing</span>
                  </label>
                </div>

                <button
                  type="button"
                  onClick={handleBatchFetchOnline}
                  disabled={batchFetchingLyrics}
                  className="w-full inline-flex items-center justify-center gap-2 px-3 py-2 rounded-md text-xs font-medium bg-teal-500/15 hover:bg-teal-500/25 text-teal-300 border border-teal-500/40 disabled:opacity-50 transition-colors cursor-pointer"
                >
                  {batchFetchingLyrics ? (
                    <Loader2 className="w-3.5 h-3.5 animate-spin" />
                  ) : (
                    <Sparkles className="w-3.5 h-3.5" />
                  )}
                  <span>
                    {batchFetchingLyrics
                      ? `Fetching lyrics for ${tracks.length} tracks...`
                      : `Auto-Fetch & Save Lyrics (${tracks.length} tracks)`}
                  </span>
                </button>
              </div>

              <div>
                <span className="block text-[11px] font-medium uppercase tracking-wider text-slate-500 mb-1.5">
                  Selected Tracks
                </span>
                <div className="rounded-md bg-slate-950/70 border border-slate-800/80 divide-y divide-slate-800/50 max-h-36 overflow-y-auto">
                  {tracks.map((t) => (
                    <div key={t.path} className="px-3 py-1.5 text-xs truncate">
                      <span className="text-slate-200">{t.title}</span>
                      <span className="text-slate-500"> · {t.artist}</span>
                    </div>
                  ))}
                </div>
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

            <div className="px-5 py-3 bg-slate-950/60 border-t border-slate-800 flex items-center justify-end gap-2 shrink-0">
              <button
                type="button"
                onClick={onClose}
                className="px-3 py-1.5 rounded-md text-xs text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors cursor-pointer"
              >
                Close
              </button>
              <button
                type="submit"
                disabled={saving || (!batchArtistDirty && !batchAlbumDirty && !batchGenreDirty)}
                className="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-md text-xs font-medium bg-teal-500 hover:bg-teal-400 text-slate-950 disabled:bg-slate-800 disabled:text-slate-500 transition-colors cursor-pointer"
              >
                {saving ? (
                  <Loader2 className="w-3.5 h-3.5 animate-spin" />
                ) : (
                  <Save className="w-3.5 h-3.5" />
                )}
                <span>
                  {saving ? "Saving..." : `Save Tags (${tracks.length} tracks)`}
                </span>
              </button>
            </div>
          </form>
        ) : (
          activeTrack && (
            <form
              onSubmit={handleSingleSave}
              className="flex flex-col flex-1 min-h-0"
            >
              <div className="p-5 overflow-y-auto flex-1 grid grid-cols-1 md:grid-cols-[240px_1fr] gap-5">
                {/* Left Column: Cover Art + Basic Tags */}
                <div className="space-y-3">
                  <div className="relative w-full aspect-square rounded-xl bg-slate-950 border border-slate-800 overflow-hidden flex items-center justify-center group">
                    {pastedCover?.previewUrl ? (
                      <img
                        src={pastedCover.previewUrl}
                        alt="Pasted cover preview"
                        className="w-full h-full object-cover"
                      />
                    ) : getCoverUrl(activeTrack.coverHash) ? (
                      <img
                        src={getCoverUrl(activeTrack.coverHash)!}
                        alt={activeTrack.album}
                        className="w-full h-full object-cover"
                      />
                    ) : (
                      <Music2 className="w-12 h-12 text-slate-700" />
                    )}

                    <div
                      className={`absolute inset-0 bg-slate-950/70 ${
                        pastedCover || activeTrack.coverHash
                          ? "opacity-0 group-hover:opacity-100"
                          : "opacity-80 group-hover:opacity-100"
                      } flex items-center justify-center gap-2 transition-opacity p-3`}
                    >
                      <button
                        type="button"
                        onClick={handlePickCover}
                        className="flex flex-col items-center justify-center gap-1 px-3 py-2 rounded-md bg-slate-900/95 hover:bg-slate-800 border border-slate-700 text-[11px] font-medium text-teal-300 transition-colors cursor-pointer"
                        title="Choose cover image from file"
                      >
                        <ImagePlus className="w-4 h-4" />
                        <span>File</span>
                      </button>
                      <button
                        type="button"
                        onClick={handlePasteCoverButton}
                        className="flex flex-col items-center justify-center gap-1 px-3 py-2 rounded-md bg-slate-900/95 hover:bg-slate-800 border border-slate-700 text-[11px] font-medium text-teal-300 transition-colors cursor-pointer"
                        title="Paste cover image from clipboard (Ctrl+V)"
                      >
                        <ClipboardPaste className="w-4 h-4" />
                        <span>Paste</span>
                      </button>
                    </div>

                    {(pendingCoverPath || pastedCover) && (
                      <div className="absolute bottom-2 left-2 right-2 px-2 py-1 rounded bg-teal-500/90 text-slate-950 text-[10px] font-semibold truncate text-center">
                        {pastedCover ? "Pasted image ready" : "New cover staged"}
                      </div>
                    )}
                  </div>

                  <div className="space-y-2">
                    <div>
                      <label className="block text-[11px] font-medium uppercase tracking-wider text-slate-400 mb-1">
                        Title
                      </label>
                      <input
                        ref={titleInputRef}
                        type="text"
                        value={title}
                        onChange={(e) => {
                          setTitle(e.target.value);
                          setStatus(null);
                        }}
                        className="w-full px-2.5 py-1.5 text-xs bg-slate-950 border border-slate-800 rounded-md text-slate-100 focus:outline-none focus:border-teal-500/60"
                      />
                    </div>

                    <div>
                      <label className="block text-[11px] font-medium uppercase tracking-wider text-slate-400 mb-1">
                        Artist
                      </label>
                      <input
                        type="text"
                        value={artist}
                        onChange={(e) => {
                          setArtist(e.target.value);
                          setStatus(null);
                        }}
                        className="w-full px-2.5 py-1.5 text-xs bg-slate-950 border border-slate-800 rounded-md text-slate-100 focus:outline-none focus:border-teal-500/60"
                      />
                    </div>

                    <div>
                      <label className="block text-[11px] font-medium uppercase tracking-wider text-slate-400 mb-1">
                        Album
                      </label>
                      <input
                        type="text"
                        value={album}
                        onChange={(e) => {
                          setAlbum(e.target.value);
                          setStatus(null);
                        }}
                        className="w-full px-2.5 py-1.5 text-xs bg-slate-950 border border-slate-800 rounded-md text-slate-100 focus:outline-none focus:border-teal-500/60"
                      />
                    </div>

                    <div>
                      <label className="block text-[11px] font-medium uppercase tracking-wider text-slate-400 mb-1">
                        Genre
                      </label>
                      <input
                        type="text"
                        value={genre}
                        onChange={(e) => {
                          setGenre(e.target.value);
                          setStatus(null);
                        }}
                        placeholder="e.g. Malay Pop, J-Pop, Rock"
                        className="w-full px-2.5 py-1.5 text-xs bg-slate-950 border border-slate-800 rounded-md text-slate-100 placeholder-slate-600 focus:outline-none focus:border-teal-500/60"
                      />
                    </div>
                  </div>

                  <div className="pt-2 border-t border-slate-800/70 space-y-1 text-[11px] text-slate-500">
                    <div className="flex items-center justify-between">
                      <span className="px-1.5 py-0.5 rounded bg-slate-800/90 text-slate-300 font-medium text-[10px]">
                        {activeTrack.format || "AUDIO"}
                      </span>
                      <span className="tabular-nums">
                        {formatDuration(activeTrack.durationMs)} ·{" "}
                        {formatFileSize(activeTrack.fileSize)}
                      </span>
                    </div>
                    <p
                      className="truncate text-[10px] text-slate-600"
                      title={activeTrack.path}
                    >
                      {activeTrack.path}
                    </p>
                  </div>
                </div>

                {/* Right Column: Multi-Language Lyrics Editor + Online Finder */}
                <div className="flex flex-col min-h-[360px] gap-2">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <label className="text-[11px] font-medium uppercase tracking-wider text-slate-400">
                      Multi-Language Lyrics ({lyricEntries.length})
                    </label>
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => runOnlineSearch(title, artist)}
                        disabled={onlineSearching}
                        className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded text-[11px] font-medium bg-teal-500 hover:bg-teal-400 text-slate-950 disabled:opacity-60 transition-colors cursor-pointer"
                        title="Search free online lyrics database (LRCLIB)"
                      >
                        {onlineSearching ? (
                          <Loader2 className="w-3.5 h-3.5 animate-spin" />
                        ) : (
                          <Globe className="w-3.5 h-3.5" />
                        )}
                        <span>{onlineSearching ? "Searching..." : "Find Online"}</span>
                      </button>

                      <button
                        type="button"
                        onClick={() => {
                          onClose();
                          onOpenLyricsStudio(
                            activeTrack,
                            lyricEntries.length >= 2 ? "side-by-side" : "single"
                          );
                        }}
                        className="inline-flex items-center gap-1 px-2 py-1 rounded text-[11px] font-medium bg-slate-800 text-slate-300 hover:text-teal-300 border border-slate-700 transition-colors cursor-pointer"
                      >
                        <Columns2 className="w-3.5 h-3.5" />
                        <span>Side by Side</span>
                      </button>
                    </div>
                  </div>

                  {/* Online Search Results Drawer */}
                  {onlinePanelOpen && (
                    <div className="rounded-lg bg-slate-950 border border-teal-500/35 p-3 space-y-2.5">
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-[11px] font-semibold text-teal-300">
                          Online Lyrics Search (LRCLIB)
                        </span>
                        <button
                          type="button"
                          onClick={() => setOnlinePanelOpen(false)}
                          className="text-slate-500 hover:text-slate-200 cursor-pointer"
                        >
                          <X className="w-3.5 h-3.5" />
                        </button>
                      </div>

                      <div className="flex items-center gap-1.5">
                        <input
                          type="text"
                          value={onlineSearchTitle}
                          onChange={(e) => setOnlineSearchTitle(e.target.value)}
                          placeholder="Title"
                          className="flex-1 min-w-0 px-2 py-1 rounded bg-slate-900 border border-slate-800 text-xs text-slate-100 focus:outline-none focus:border-teal-500/60"
                        />
                        <input
                          type="text"
                          value={onlineSearchArtist}
                          onChange={(e) => setOnlineSearchArtist(e.target.value)}
                          placeholder="Artist"
                          className="w-32 px-2 py-1 rounded bg-slate-900 border border-slate-800 text-xs text-slate-100 focus:outline-none focus:border-teal-500/60"
                        />
                        <button
                          type="button"
                          disabled={onlineSearching}
                          onClick={() =>
                            runOnlineSearch(onlineSearchTitle, onlineSearchArtist)
                          }
                          className="px-2.5 py-1 rounded bg-slate-800 hover:bg-slate-700 text-xs text-teal-300 border border-slate-700 cursor-pointer shrink-0"
                        >
                          <Search className="w-3.5 h-3.5" />
                        </button>
                      </div>

                      {onlineSearching ? (
                        <div className="py-3 flex items-center justify-center gap-2 text-xs text-slate-400">
                          <Loader2 className="w-4 h-4 animate-spin text-teal-400" />
                          <span>Searching LRCLIB...</span>
                        </div>
                      ) : onlineError ? (
                        <p className="text-xs text-amber-300">{onlineError}</p>
                      ) : (
                        <div className="max-h-36 overflow-y-auto divide-y divide-slate-800/80 rounded border border-slate-800">
                          {onlineResults.map((res) => (
                            <div
                              key={res.id}
                              className="px-2.5 py-2 flex items-center justify-between gap-2 hover:bg-slate-900/90"
                            >
                              <div className="min-w-0 flex-1">
                                <p className="text-xs font-medium text-slate-100 truncate">
                                  {res.trackName}{" "}
                                  <span className="text-slate-400 font-normal">
                                    · {res.artistName}
                                  </span>
                                </p>
                                <p className="text-[10px] text-slate-500 truncate">
                                  {res.albumName || "Single"} ·{" "}
                                  {formatDuration(res.durationSecs * 1000)} ·{" "}
                                  <span className="text-teal-400">
                                    {res.detectedLanguage}
                                  </span>
                                </p>
                              </div>
                              <button
                                type="button"
                                onClick={() => handleApplyOnlineResult(res)}
                                className="px-2.5 py-1 rounded text-[11px] font-medium bg-teal-500/20 hover:bg-teal-500 text-teal-300 hover:text-slate-950 border border-teal-500/40 transition-colors cursor-pointer shrink-0"
                              >
                                Use
                              </button>
                            </div>
                          ))}
                        </div>
                      )}
                    </div>
                  )}

                  {/* Language Tabs + Add Language + Translate/Romaji */}
                  <div className="flex flex-wrap items-center gap-1.5">
                    {lyricEntries.map((entry) => {
                      const isSelected =
                        currentLyricEntry?.language === entry.language;
                      return (
                        <div
                          key={entry.language}
                          className={`inline-flex items-center rounded-md text-xs border transition-colors ${
                            isSelected
                              ? "bg-teal-500/15 border-teal-500/40 text-teal-300 font-medium"
                              : "bg-slate-950 border-slate-800 text-slate-400 hover:text-slate-200"
                          }`}
                        >
                          <button
                            type="button"
                            onClick={() => setActiveLang(entry.language)}
                            className="px-2.5 py-1 cursor-pointer"
                          >
                            {entry.language}
                          </button>
                          <button
                            type="button"
                            onClick={() => setConfirmDeleteLang(entry.language)}
                            className="pr-1.5 text-slate-500 hover:text-rose-400 cursor-pointer"
                            title={`Delete ${entry.language} lyrics`}
                          >
                            <X className="w-3 h-3" />
                          </button>
                        </div>
                      );
                    })}

                    {addingLang ? (
                      <div className="inline-flex items-center gap-1 bg-slate-950 border border-teal-500/50 rounded-md px-2 py-0.5">
                        <input
                          type="text"
                          autoFocus
                          value={newLangInput}
                          onChange={(e) => setNewLangInput(e.target.value)}
                          onKeyDown={(e) => {
                            if (e.key === "Enter") {
                              e.preventDefault();
                              handleAddLanguage(newLangInput);
                            } else if (e.key === "Escape") {
                              setAddingLang(false);
                              setNewLangInput("");
                            }
                          }}
                          placeholder="e.g. Japanese"
                          className="w-28 bg-transparent text-xs text-slate-100 placeholder-slate-500 focus:outline-none"
                        />
                        <button
                          type="button"
                          onClick={() => handleAddLanguage(newLangInput)}
                          className="text-teal-400 hover:text-teal-300 cursor-pointer"
                        >
                          <Check className="w-3.5 h-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setAddingLang(false);
                            setNewLangInput("");
                          }}
                          className="text-slate-500 hover:text-slate-300 cursor-pointer"
                        >
                          <X className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    ) : (
                      <button
                        type="button"
                        onClick={() => setAddingLang(true)}
                        className="inline-flex items-center gap-1 px-2 py-1 rounded-md text-xs border border-dashed border-slate-700 text-teal-400 hover:border-teal-500/60 hover:bg-slate-800/70 transition-colors cursor-pointer"
                      >
                        <Plus className="w-3 h-3" />
                        <span>Add Language</span>
                      </button>
                    )}

                    {currentLyricEntry && currentLyricEntry.content.trim().length > 0 && (
                      <button
                        type="button"
                        onClick={() => setTranslateBarOpen((v) => !v)}
                        className={`inline-flex items-center gap-1 px-2 py-1 rounded-md text-xs border transition-colors cursor-pointer ${
                          translateBarOpen
                            ? "bg-teal-500/20 border-teal-500/50 text-teal-300"
                            : "bg-slate-950 border-slate-800 text-slate-300 hover:text-teal-300 hover:border-teal-500/40"
                        }`}
                        title="Translate or generate Romaji from current lyrics"
                      >
                        <Languages className="w-3 h-3 text-teal-400" />
                        <span>Translate / Romaji</span>
                      </button>
                    )}
                  </div>

                  {/* Translate / Romaji Bar */}
                  {translateBarOpen && currentLyricEntry && (
                    <div className="flex flex-wrap items-center justify-between gap-2 px-3 py-2 rounded-md bg-slate-950 border border-teal-500/35 text-xs">
                      <div className="flex items-center gap-2">
                        <span className="text-slate-400">
                          From <strong className="text-slate-200">{currentLyricEntry.language}</strong> to:
                        </span>
                        <select
                          value={translateTarget}
                          onChange={(e) => setTranslateTarget(e.target.value)}
                          className="px-2 py-0.5 rounded bg-slate-900 border border-slate-800 text-xs text-teal-300 focus:outline-none"
                        >
                          {TRANSLATE_TARGETS.map((t) => (
                            <option key={t.code} value={t.code}>
                              {t.label}
                            </option>
                          ))}
                        </select>
                      </div>
                      <button
                        type="button"
                        disabled={translating}
                        onClick={handleGenerateTranslation}
                        className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded bg-teal-500 hover:bg-teal-400 text-slate-950 font-medium text-[11px] disabled:opacity-60 cursor-pointer"
                      >
                        {translating ? (
                          <Loader2 className="w-3 h-3 animate-spin" />
                        ) : (
                          <Sparkles className="w-3 h-3" />
                        )}
                        <span>{translating ? "Generating..." : "Generate Tab"}</span>
                      </button>
                    </div>
                  )}

                  {/* Confirmation Banner Before Deleting a Lyric Language */}
                  {confirmDeleteLang && (
                    <div className="flex items-center justify-between gap-2 px-3 py-2 rounded-md bg-rose-500/15 border border-rose-500/40 text-xs">
                      <div className="flex items-center gap-2 text-rose-200 min-w-0">
                        <Trash2 className="w-3.5 h-3.5 text-rose-400 shrink-0" />
                        <span className="truncate">
                          Delete <strong>{confirmDeleteLang}</strong> lyrics?
                        </span>
                      </div>
                      <div className="flex items-center gap-1.5 shrink-0">
                        <button
                          type="button"
                          onClick={() => setConfirmDeleteLang(null)}
                          className="px-2 py-0.5 rounded bg-slate-800 hover:bg-slate-700 text-slate-300 text-[11px] cursor-pointer"
                        >
                          Cancel
                        </button>
                        <button
                          type="button"
                          onClick={confirmRemoveLanguage}
                          className="px-2 py-0.5 rounded bg-rose-500 hover:bg-rose-400 text-slate-950 font-semibold text-[11px] cursor-pointer"
                        >
                          Confirm Delete
                        </button>
                      </div>
                    </div>
                  )}

                  {/* Quick Language Presets */}
                  {(addingLang || lyricEntries.length === 0) &&
                    quickPresets.length > 0 && (
                      <div className="flex flex-wrap gap-1">
                        {quickPresets.map((preset) => (
                          <button
                            key={preset}
                            type="button"
                            onClick={() => handleAddLanguage(preset)}
                            className="px-2 py-0.5 rounded text-[11px] bg-slate-800/80 hover:bg-teal-500/20 text-slate-300 hover:text-teal-300 border border-slate-700/70 transition-colors cursor-pointer"
                          >
                            + {preset}
                          </button>
                        ))}
                      </div>
                    )}

                  <textarea
                    value={currentLyricEntry?.content ?? ""}
                    onChange={(e) => handleLyricTextChange(e.target.value)}
                    placeholder={
                      currentLyricEntry
                        ? `Paste or edit ${currentLyricEntry.language} lyrics...`
                        : "Click 'Find Online' above to fetch lyrics automatically, or pick a language..."
                    }
                    className="flex-1 min-h-[220px] w-full p-3 text-xs leading-relaxed bg-slate-950 border border-slate-800 rounded-md text-slate-200 placeholder-slate-600 focus:outline-none focus:border-teal-500/60 resize-none"
                  />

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

              {/* Footer */}
              <div className="px-5 py-3 bg-slate-950/60 border-t border-slate-800 flex items-center justify-between gap-2 shrink-0">
                <span className="text-[11px] text-slate-500">
                  Tip: Click <strong className="text-slate-300">Find Online</strong> to fetch
                  lyrics, then <strong className="text-slate-300">Translate / Romaji</strong>.
                </span>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={onClose}
                    className="px-3 py-1.5 rounded-md text-xs text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors cursor-pointer"
                  >
                    Close
                  </button>
                  <button
                    type="submit"
                    disabled={saving || !singleDirty}
                    className="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-md text-xs font-medium bg-teal-500 hover:bg-teal-400 text-slate-950 disabled:bg-slate-800 disabled:text-slate-500 transition-colors cursor-pointer"
                  >
                    {saving ? (
                      <Loader2 className="w-3.5 h-3.5 animate-spin" />
                    ) : (
                      <Save className="w-3.5 h-3.5" />
                    )}
                    <span>{saving ? "Saving..." : "Save Tags"}</span>
                  </button>
                </div>
              </div>
            </form>
          )
        )}
      </div>

      {cropCandidate && (
        <ImageCropModal
          image={cropCandidate}
          title="Crop Song Cover"
          onConfirm={(cropped) => {
            setPastedCover(cropped);
            setPendingCoverPath(null);
            setCropCandidate(null);
            setStatus({
              type: "success",
              message: "Cover image cropped — click Save Tags to embed",
            });
          }}
          onCancel={() => setCropCandidate(null)}
        />
      )}
    </div>
  );
};
