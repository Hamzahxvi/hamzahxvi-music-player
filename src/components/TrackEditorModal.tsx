import React, { useEffect, useMemo, useRef, useState } from "react";
import { motion } from "motion/react";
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
import { MOTION_APPEAR } from "../lib/motion";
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

  const activeCoverUrl =
    pastedCover?.previewUrl ||
    (activeTrack ? getCoverUrl(activeTrack.coverHash) : null);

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
        onClick={(e) => e.stopPropagation()}
        className={`relative w-full ${
          isBatch ? "max-w-xl" : "max-w-3xl"
        } max-h-[88vh] rounded-[28px] glass-popover border border-white/15 backdrop-blur-2xl flex flex-col overflow-hidden`}
      >
        {/* Subtle ambient cover-art tint */}
        {!isBatch && activeCoverUrl && (
          <div className="absolute inset-0 pointer-events-none overflow-hidden">
            <img
              src={activeCoverUrl}
              alt=""
              aria-hidden="true"
              className="w-full h-full object-cover scale-125 blur-3xl opacity-[0.16] saturate-150"
            />
            <div className="absolute inset-0 bg-gradient-to-br from-[#0c0e14]/78 via-[#0c0e14]/86 to-[#08090c]/95" />
          </div>
        )}

        {/* Header */}
        <div className="relative z-10 px-6 pt-5 pb-3 flex items-center justify-between shrink-0">
          <div className="flex items-center gap-2.5 min-w-0">
            {isBatch ? (
              <Layers className="w-4 h-4 text-white/75 shrink-0" />
            ) : (
              <Disc3 className="w-4 h-4 text-white/75 shrink-0" />
            )}
            <h2 className="text-[15px] font-semibold text-white truncate">
              {isBatch
                ? `Batch Edit (${tracks.length} Tracks)`
                : "Edit Music Details"}
            </h2>
          </div>

          <button
            type="button"
            onClick={onClose}
            className="w-8 h-8 rounded-full bg-white/[0.06] hover:bg-white/[0.14] border border-white/10 text-white/70 hover:text-white flex items-center justify-center transition-colors cursor-pointer"
            title="Close"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Body */}
        {isBatch ? (
          <form onSubmit={handleBatchSave} className="relative z-10 flex flex-col flex-1 min-h-0">
            <div className="px-6 py-3 space-y-4 overflow-y-auto flex-1">
              <div className="space-y-3">
                <div>
                  <label className="block text-[11px] font-semibold uppercase tracking-wider text-white/50 mb-1.5">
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
                    className="w-full px-3.5 py-2 text-xs bg-white/[0.06] border border-white/10 rounded-xl text-white placeholder-white/35 focus:outline-none focus:border-white/30 transition-colors"
                  />
                </div>

                <div>
                  <label className="block text-[11px] font-semibold uppercase tracking-wider text-white/50 mb-1.5">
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
                    className="w-full px-3.5 py-2 text-xs bg-white/[0.06] border border-white/10 rounded-xl text-white placeholder-white/35 focus:outline-none focus:border-white/30 transition-colors"
                  />
                </div>

                <div>
                  <label className="block text-[11px] font-semibold uppercase tracking-wider text-white/50 mb-1.5">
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
                    className="w-full px-3.5 py-2 text-xs bg-white/[0.06] border border-white/10 rounded-xl text-white placeholder-white/35 focus:outline-none focus:border-white/30 transition-colors"
                  />
                </div>
              </div>

              {/* Batch Auto-Fetch Online Lyrics Card */}
              <div className="p-4 rounded-2xl bg-white/[0.04] border border-white/10 space-y-3">
                <div className="flex items-center gap-2">
                  <Globe className="w-4 h-4 text-white/75" />
                  <span className="text-xs font-semibold text-white">
                    Auto-Fetch Lyrics Online (LRCLIB)
                  </span>
                </div>

                <div className="flex flex-wrap items-center gap-3 text-xs">
                  <label className="flex items-center gap-2 text-white/75">
                    <span>Also translate to:</span>
                    <select
                      value={batchTranslateCode}
                      onChange={(e) => setBatchTranslateCode(e.target.value)}
                      className="px-3 py-1 rounded-full bg-white/[0.08] border border-white/14 text-xs text-white focus:outline-none focus:border-white/30"
                    >
                      <option value="" className="bg-[#14171f] text-white">
                        None (Original only)
                      </option>
                      {TRANSLATE_TARGETS.filter((t) => t.code !== "romaji").map((t) => (
                        <option
                          key={t.code}
                          value={t.code}
                          className="bg-[#14171f] text-white"
                        >
                          {t.label}
                        </option>
                      ))}
                    </select>
                  </label>

                  <label className="inline-flex items-center gap-1.5 text-white/75 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={batchIncludeRomaji}
                      onChange={(e) => setBatchIncludeRomaji(e.target.checked)}
                      className="accent-white"
                    />
                    <span>Include Romaji</span>
                  </label>

                  <label className="inline-flex items-center gap-1.5 text-white/55 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={batchOverwriteLyrics}
                      onChange={(e) => setBatchOverwriteLyrics(e.target.checked)}
                      className="accent-white"
                    />
                    <span>Overwrite existing</span>
                  </label>
                </div>

                <button
                  type="button"
                  onClick={handleBatchFetchOnline}
                  disabled={batchFetchingLyrics}
                  className="w-full inline-flex items-center justify-center gap-2 px-4 py-2 rounded-full text-xs font-semibold bg-white/[0.14] hover:bg-white/[0.22] text-white border border-white/18 disabled:opacity-50 transition-colors cursor-pointer"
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
                <span className="block text-[11px] font-semibold uppercase tracking-wider text-white/45 mb-1.5">
                  Selected Tracks
                </span>
                <div className="rounded-2xl bg-white/[0.04] border border-white/10 divide-y divide-white/[0.06] max-h-36 overflow-y-auto">
                  {tracks.map((t) => (
                    <div key={t.path} className="px-3.5 py-2 text-xs truncate">
                      <span className="text-white/90">{t.title}</span>
                      <span className="text-white/45"> · {t.artist}</span>
                    </div>
                  ))}
                </div>
              </div>

              {status && (
                <div
                  className={`flex items-start gap-2 px-3.5 py-2.5 rounded-2xl text-xs border ${
                    status.type === "success"
                      ? "bg-white/[0.1] text-white border-white/20"
                      : "bg-rose-500/15 text-rose-200 border-rose-500/35"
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

            <div className="px-6 py-4 flex items-center justify-end gap-2 shrink-0">
              <button
                type="button"
                onClick={onClose}
                className="px-4 py-1.5 rounded-full text-xs font-medium bg-white/[0.06] hover:bg-white/[0.12] border border-white/10 text-white/75 hover:text-white transition-colors cursor-pointer"
              >
                Close
              </button>
              <button
                type="submit"
                disabled={saving || (!batchArtistDirty && !batchAlbumDirty && !batchGenreDirty)}
                className="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-full text-xs font-semibold bg-white/[0.24] hover:bg-white/[0.32] border border-white/30 text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.28)] disabled:bg-white/[0.05] disabled:border-white/10 disabled:text-white/35 disabled:shadow-none transition-colors cursor-pointer"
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
              className="relative z-10 flex flex-col flex-1 min-h-0"
            >
              <div className="px-6 py-3 overflow-y-auto flex-1 grid grid-cols-1 md:grid-cols-[236px_1fr] gap-6">
                {/* Left Column: Cover Art + Basic Tags */}
                <div className="space-y-3.5">
                  <div className="relative w-full aspect-square rounded-2xl bg-white/[0.05] border border-white/12 overflow-hidden flex items-center justify-center group shadow-[0_14px_34px_rgba(0,0,0,0.4)]">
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
                      <Music2 className="w-12 h-12 text-white/20" />
                    )}

                    <div
                      className={`absolute inset-0 bg-black/55 backdrop-blur-sm ${
                        pastedCover || activeTrack.coverHash
                          ? "opacity-0 group-hover:opacity-100"
                          : "opacity-85 group-hover:opacity-100"
                      } flex items-center justify-center gap-2 transition-opacity p-3`}
                    >
                      <button
                        type="button"
                        onClick={handlePickCover}
                        className="inline-flex items-center justify-center gap-1.5 px-3.5 py-2 rounded-full bg-white/[0.16] hover:bg-white/[0.26] border border-white/22 text-[11px] font-semibold text-white transition-colors cursor-pointer"
                        title="Choose cover image from file"
                      >
                        <ImagePlus className="w-3.5 h-3.5" />
                        <span>File</span>
                      </button>
                      <button
                        type="button"
                        onClick={handlePasteCoverButton}
                        className="inline-flex items-center justify-center gap-1.5 px-3.5 py-2 rounded-full bg-white/[0.16] hover:bg-white/[0.26] border border-white/22 text-[11px] font-semibold text-white transition-colors cursor-pointer"
                        title="Paste cover image from clipboard (Ctrl+V)"
                      >
                        <ClipboardPaste className="w-3.5 h-3.5" />
                        <span>Paste</span>
                      </button>
                    </div>

                    {(pendingCoverPath || pastedCover) && (
                      <div className="absolute bottom-2.5 left-2.5 right-2.5 px-2.5 py-1 rounded-full bg-white/90 text-[#0A0B0E] text-[10px] font-semibold truncate text-center shadow-md">
                        {pastedCover ? "Pasted image ready" : "New cover staged"}
                      </div>
                    )}
                  </div>

                  <div className="space-y-2.5">
                    <div>
                      <label className="block text-[10px] font-semibold uppercase tracking-wider text-white/50 mb-1">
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
                        className="w-full px-3 py-1.5 text-xs bg-white/[0.06] border border-white/10 rounded-xl text-white placeholder-white/35 focus:outline-none focus:border-white/30 transition-colors"
                      />
                    </div>

                    <div>
                      <label className="block text-[10px] font-semibold uppercase tracking-wider text-white/50 mb-1">
                        Artist
                      </label>
                      <input
                        type="text"
                        value={artist}
                        onChange={(e) => {
                          setArtist(e.target.value);
                          setStatus(null);
                        }}
                        className="w-full px-3 py-1.5 text-xs bg-white/[0.06] border border-white/10 rounded-xl text-white placeholder-white/35 focus:outline-none focus:border-white/30 transition-colors"
                      />
                    </div>

                    <div>
                      <label className="block text-[10px] font-semibold uppercase tracking-wider text-white/50 mb-1">
                        Album
                      </label>
                      <input
                        type="text"
                        value={album}
                        onChange={(e) => {
                          setAlbum(e.target.value);
                          setStatus(null);
                        }}
                        className="w-full px-3 py-1.5 text-xs bg-white/[0.06] border border-white/10 rounded-xl text-white placeholder-white/35 focus:outline-none focus:border-white/30 transition-colors"
                      />
                    </div>

                    <div>
                      <label className="block text-[10px] font-semibold uppercase tracking-wider text-white/50 mb-1">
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
                        className="w-full px-3 py-1.5 text-xs bg-white/[0.06] border border-white/10 rounded-xl text-white placeholder-white/35 focus:outline-none focus:border-white/30 transition-colors"
                      />
                    </div>
                  </div>

                  <div className="pt-1 space-y-1 text-[11px] text-white/45">
                    <div className="flex items-center justify-between">
                      <span className="px-2 py-0.5 rounded-full bg-white/[0.08] border border-white/10 text-white/75 font-medium text-[10px]">
                        {activeTrack.format || "AUDIO"}
                      </span>
                      <span className="tabular-nums">
                        {formatDuration(activeTrack.durationMs)} ·{" "}
                        {formatFileSize(activeTrack.fileSize)}
                      </span>
                    </div>
                    <p
                      className="truncate text-[10px] text-white/35"
                      title={activeTrack.path}
                    >
                      {activeTrack.path}
                    </p>
                  </div>
                </div>

                {/* Right Column: Multi-Language Lyrics Editor + Online Finder */}
                <div className="flex flex-col min-h-[360px] gap-2.5">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <label className="text-[11px] font-semibold uppercase tracking-wider text-white/50">
                      Multi-Language Lyrics ({lyricEntries.length})
                    </label>
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => runOnlineSearch(title, artist)}
                        disabled={onlineSearching}
                        className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-[11px] font-semibold bg-white/[0.18] hover:bg-white/[0.26] border border-white/22 text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.2)] disabled:opacity-50 transition-colors cursor-pointer"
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
                        className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-[11px] font-medium bg-white/[0.07] hover:bg-white/[0.14] border border-white/12 text-white/80 hover:text-white transition-colors cursor-pointer"
                      >
                        <Columns2 className="w-3.5 h-3.5" />
                        <span>Side by Side</span>
                      </button>
                    </div>
                  </div>

                  {/* Online Search Results Drawer */}
                  {onlinePanelOpen && (
                    <div className="rounded-2xl bg-white/[0.05] border border-white/14 p-3 space-y-2.5">
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-[11px] font-semibold text-white/85">
                          Online Lyrics Search (LRCLIB)
                        </span>
                        <button
                          type="button"
                          onClick={() => setOnlinePanelOpen(false)}
                          className="w-6 h-6 rounded-full hover:bg-white/[0.1] text-white/50 hover:text-white flex items-center justify-center cursor-pointer"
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
                          className="flex-1 min-w-0 px-3 py-1.5 rounded-xl bg-white/[0.06] border border-white/10 text-xs text-white placeholder-white/35 focus:outline-none focus:border-white/30"
                        />
                        <input
                          type="text"
                          value={onlineSearchArtist}
                          onChange={(e) => setOnlineSearchArtist(e.target.value)}
                          placeholder="Artist"
                          className="w-32 px-3 py-1.5 rounded-xl bg-white/[0.06] border border-white/10 text-xs text-white placeholder-white/35 focus:outline-none focus:border-white/30"
                        />
                        <button
                          type="button"
                          disabled={onlineSearching}
                          onClick={() =>
                            runOnlineSearch(onlineSearchTitle, onlineSearchArtist)
                          }
                          className="w-8 h-8 rounded-full bg-white/[0.12] hover:bg-white/[0.2] text-white border border-white/15 flex items-center justify-center cursor-pointer shrink-0 transition-colors"
                        >
                          <Search className="w-3.5 h-3.5" />
                        </button>
                      </div>

                      {onlineSearching ? (
                        <div className="py-3 flex items-center justify-center gap-2 text-xs text-white/60">
                          <Loader2 className="w-4 h-4 animate-spin text-white/80" />
                          <span>Searching LRCLIB...</span>
                        </div>
                      ) : onlineError ? (
                        <p className="text-xs text-amber-200/90">{onlineError}</p>
                      ) : (
                        <div className="max-h-36 overflow-y-auto divide-y divide-white/[0.06] rounded-xl border border-white/10 bg-black/20">
                          {onlineResults.map((res) => (
                            <div
                              key={res.id}
                              className="px-3 py-2 flex items-center justify-between gap-2 hover:bg-white/[0.06] transition-colors"
                            >
                              <div className="min-w-0 flex-1">
                                <p className="text-xs font-medium text-white truncate">
                                  {res.trackName}{" "}
                                  <span className="text-white/55 font-normal">
                                    · {res.artistName}
                                  </span>
                                </p>
                                <p className="text-[10px] text-white/45 truncate">
                                  {res.albumName || "Single"} ·{" "}
                                  {formatDuration(res.durationSecs * 1000)} ·{" "}
                                  <span className="text-white/80">
                                    {res.detectedLanguage}
                                  </span>
                                </p>
                              </div>
                              <button
                                type="button"
                                onClick={() => handleApplyOnlineResult(res)}
                                className="px-3 py-1 rounded-full text-[11px] font-semibold bg-white/[0.16] hover:bg-white/[0.26] text-white border border-white/20 transition-colors cursor-pointer shrink-0"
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
                          className={`inline-flex items-center rounded-full text-xs border transition-colors ${
                            isSelected
                              ? "bg-white/[0.18] border-white/22 text-white font-semibold shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
                              : "bg-white/[0.05] border-white/10 text-white/65 hover:text-white hover:bg-white/[0.1]"
                          }`}
                        >
                          <button
                            type="button"
                            onClick={() => setActiveLang(entry.language)}
                            className="pl-3 pr-1.5 py-1 cursor-pointer"
                          >
                            {entry.language}
                          </button>
                          <button
                            type="button"
                            onClick={() => setConfirmDeleteLang(entry.language)}
                            className="pr-2 text-white/45 hover:text-[#FF83AC] cursor-pointer"
                            title={`Delete ${entry.language} lyrics`}
                          >
                            <X className="w-3 h-3" />
                          </button>
                        </div>
                      );
                    })}

                    {addingLang ? (
                      <div className="inline-flex items-center gap-1 bg-white/[0.08] border border-white/25 rounded-full px-3 py-0.5">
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
                          className="w-28 bg-transparent text-xs text-white placeholder-white/40 focus:outline-none"
                        />
                        <button
                          type="button"
                          onClick={() => handleAddLanguage(newLangInput)}
                          className="text-white/80 hover:text-white cursor-pointer"
                        >
                          <Check className="w-3.5 h-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setAddingLang(false);
                            setNewLangInput("");
                          }}
                          className="text-white/45 hover:text-white cursor-pointer"
                        >
                          <X className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    ) : (
                      <button
                        type="button"
                        onClick={() => setAddingLang(true)}
                        className="inline-flex items-center gap-1 px-3 py-1 rounded-full text-xs border border-dashed border-white/20 bg-white/[0.04] text-white/75 hover:text-white hover:border-white/35 hover:bg-white/[0.1] transition-colors cursor-pointer"
                      >
                        <Plus className="w-3 h-3" />
                        <span>Add Language</span>
                      </button>
                    )}

                    {currentLyricEntry && currentLyricEntry.content.trim().length > 0 && (
                      <button
                        type="button"
                        onClick={() => setTranslateBarOpen((v) => !v)}
                        className={`inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs border transition-colors cursor-pointer ${
                          translateBarOpen
                            ? "bg-white/[0.18] border-white/22 text-white font-semibold"
                            : "bg-white/[0.06] border-white/12 text-white/75 hover:text-white hover:bg-white/[0.12]"
                        }`}
                        title="Translate or generate Romaji from current lyrics"
                      >
                        <Languages className="w-3 h-3" />
                        <span>Translate / Romaji</span>
                      </button>
                    )}
                  </div>

                  {/* Translate / Romaji Bar */}
                  {translateBarOpen && currentLyricEntry && (
                    <div className="flex flex-wrap items-center justify-between gap-2 px-3.5 py-2 rounded-2xl bg-white/[0.05] border border-white/14 text-xs">
                      <div className="flex items-center gap-2">
                        <span className="text-white/60">
                          From <strong className="text-white">{currentLyricEntry.language}</strong> to:
                        </span>
                        <select
                          value={translateTarget}
                          onChange={(e) => setTranslateTarget(e.target.value)}
                          className="px-3 py-1 rounded-full bg-white/[0.08] border border-white/14 text-xs text-white focus:outline-none focus:border-white/30"
                        >
                          {TRANSLATE_TARGETS.map((t) => (
                            <option
                              key={t.code}
                              value={t.code}
                              className="bg-[#14171f] text-white"
                            >
                              {t.label}
                            </option>
                          ))}
                        </select>
                      </div>
                      <button
                        type="button"
                        disabled={translating}
                        onClick={handleGenerateTranslation}
                        className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/[0.18] hover:bg-white/[0.26] border border-white/22 text-white font-semibold text-[11px] disabled:opacity-50 transition-colors cursor-pointer"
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
                    <div className="flex items-center justify-between gap-2 px-3.5 py-2 rounded-2xl bg-[#FF83AC]/12 border border-[#FF83AC]/30 text-xs">
                      <div className="flex items-center gap-2 text-rose-100 min-w-0">
                        <Trash2 className="w-3.5 h-3.5 text-[#FF83AC] shrink-0" />
                        <span className="truncate">
                          Delete <strong>{confirmDeleteLang}</strong> lyrics?
                        </span>
                      </div>
                      <div className="flex items-center gap-1.5 shrink-0">
                        <button
                          type="button"
                          onClick={() => setConfirmDeleteLang(null)}
                          className="px-2.5 py-1 rounded-full bg-white/[0.08] hover:bg-white/[0.14] text-white/80 text-[11px] cursor-pointer"
                        >
                          Cancel
                        </button>
                        <button
                          type="button"
                          onClick={confirmRemoveLanguage}
                          className="px-2.5 py-1 rounded-full bg-[#FF4757] hover:bg-[#ff5f6d] text-white font-semibold text-[11px] cursor-pointer"
                        >
                          Confirm Delete
                        </button>
                      </div>
                    </div>
                  )}

                  {/* Quick Language Presets */}
                  {(addingLang || lyricEntries.length === 0) &&
                    quickPresets.length > 0 && (
                      <div className="flex flex-wrap gap-1.5">
                        {quickPresets.map((preset) => (
                          <button
                            key={preset}
                            type="button"
                            onClick={() => handleAddLanguage(preset)}
                            className="px-2.5 py-1 rounded-full text-[11px] bg-white/[0.06] hover:bg-white/[0.14] text-white/75 hover:text-white border border-white/12 transition-colors cursor-pointer"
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
                    className="flex-1 min-h-[220px] w-full p-3.5 text-xs leading-relaxed bg-white/[0.06] border border-white/10 rounded-xl text-white placeholder-white/35 focus:outline-none focus:border-white/30 resize-none transition-colors"
                  />

                  {status && (
                    <div
                      className={`flex items-start gap-2 px-3.5 py-2.5 rounded-2xl text-xs border ${
                        status.type === "success"
                          ? "bg-white/[0.1] text-white border-white/20"
                          : "bg-rose-500/15 text-rose-200 border-rose-500/35"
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
              <div className="px-6 py-4 flex items-center justify-end gap-2 shrink-0">
                <button
                  type="button"
                  onClick={onClose}
                  className="px-4 py-1.5 rounded-full text-xs font-medium bg-white/[0.06] hover:bg-white/[0.12] border border-white/10 text-white/75 hover:text-white transition-colors cursor-pointer"
                >
                  Close
                </button>
                <button
                  type="submit"
                  disabled={saving || !singleDirty}
                  className="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-full text-xs font-semibold bg-white/[0.24] hover:bg-white/[0.32] border border-white/30 text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.28)] disabled:bg-white/[0.05] disabled:border-white/10 disabled:text-white/35 disabled:shadow-none transition-colors cursor-pointer"
                >
                  {saving ? (
                    <Loader2 className="w-3.5 h-3.5 animate-spin" />
                  ) : (
                    <Save className="w-3.5 h-3.5" />
                  )}
                  <span>{saving ? "Saving..." : "Save Tags"}</span>
                </button>
              </div>
            </form>
          )
        )}
      </motion.div>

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
