import React, { useEffect, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { AnimatePresence, motion } from "motion/react";
import {
  AlertCircle,
  Check,
  ClipboardPaste,
  ImagePlus,
  ListMusic,
  Loader2,
  MoreHorizontal,
  Music2,
  Pause,
  Pencil,
  Play,
  Plus,
  Save,
  Search,
  Shuffle,
  Trash2,
  X,
} from "lucide-react";

import { MOTION_BOUNCY, MOTION_LEAVE, MOTION_PRESS } from "../lib/motion";

import type { ClipboardImage, Playlist, PlaylistUpdate, Track } from "../types/music";
import {
  extractImageFromClipboardData,
  getCoverUrl,
  pickCoverImage,
  readCoverImageFile,
  readImageFromClipboard,
} from "../lib/api";
import { formatDuration, formatTotalDuration } from "../lib/format";
import { ImageCropModal } from "./ImageCropModal";

interface PlaylistHeaderProps {
  playlist: Playlist;
  allTracks: Track[];
  trackCount: number;
  totalDurationMs: number;
  isPlayingPlaylist?: boolean;
  shuffleEnabled?: boolean;
  onPlayAll: () => void;
  onToggleShuffle?: () => void;
  onAddTracks: (playlistId: number, paths: string[]) => Promise<void>;
  onUpdatePlaylist: (update: PlaylistUpdate) => Promise<void>;
  onDeletePlaylist: (id: number) => Promise<void>;
}

export const PlaylistHeader: React.FC<PlaylistHeaderProps> = ({
  playlist,
  allTracks,
  trackCount,
  totalDurationMs,
  isPlayingPlaylist = false,
  shuffleEnabled = false,
  onPlayAll,
  onToggleShuffle,
  onAddTracks,
  onUpdatePlaylist,
  onDeletePlaylist,
}) => {
  const [editing, setEditing] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [moreMenuOpen, setMoreMenuOpen] = useState(false);
  const [moreTooltipOpen, setMoreTooltipOpen] = useState(false);
  const [menuPos, setMenuPos] = useState<{ top: number; left: number }>({ top: 0, left: 0 });
  const [tooltipPos, setTooltipPos] = useState<{ top: number; left: number }>({ top: 0, left: 0 });
  const moreBtnRef = useRef<HTMLButtonElement>(null);
  const morePopoverRef = useRef<HTMLDivElement>(null);

  const computeMenuPosition = () => {
    const rect = moreBtnRef.current?.getBoundingClientRect();
    if (!rect) return;
    const menuWidth = 208;
    const approxHeight = 148;
    const left = Math.max(10, Math.min(rect.left, window.innerWidth - menuWidth - 12));
    const spaceBelow = window.innerHeight - rect.bottom;
    const top =
      spaceBelow >= approxHeight + 16
        ? rect.bottom + 8
        : Math.max(10, rect.top - approxHeight - 8);
    setMenuPos({ top, left });
  };

  const computeTooltipPosition = () => {
    const rect = moreBtnRef.current?.getBoundingClientRect();
    if (!rect) return;
    setTooltipPos({
      top: Math.max(10, rect.top - 8),
      left: rect.left + rect.width / 2,
    });
  };

  useEffect(() => {
    if (!moreMenuOpen) return;
    const onPointerDown = (e: MouseEvent) => {
      const target = e.target as Node;
      if (
        morePopoverRef.current?.contains(target) ||
        moreBtnRef.current?.contains(target)
      ) {
        return;
      }
      setMoreMenuOpen(false);
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setMoreMenuOpen(false);
    };
    const onCloseOnViewportChange = () => setMoreMenuOpen(false);

    window.addEventListener("mousedown", onPointerDown);
    window.addEventListener("keydown", onKeyDown);
    window.addEventListener("scroll", onCloseOnViewportChange, true);
    window.addEventListener("resize", onCloseOnViewportChange);
    return () => {
      window.removeEventListener("mousedown", onPointerDown);
      window.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("scroll", onCloseOnViewportChange, true);
      window.removeEventListener("resize", onCloseOnViewportChange);
    };
  }, [moreMenuOpen]);

  // Add Music to Playlist modal state
  const [addingMusic, setAddingMusic] = useState(false);
  const [pickerSearch, setPickerSearch] = useState("");
  const [pickedTrackPaths, setPickedTrackPaths] = useState<Set<string>>(new Set());
  const [addingTracksBusy, setAddingTracksBusy] = useState(false);

  const existingInPlaylist = useMemo(
    () => new Set(playlist.trackPaths),
    [playlist.trackPaths]
  );

  const filteredLibraryTracks = useMemo(() => {
    const q = pickerSearch.trim().toLowerCase();
    if (!q) return allTracks;
    return allTracks.filter(
      (t) =>
        t.title.toLowerCase().includes(q) ||
        t.artist.toLowerCase().includes(q) ||
        t.album.toLowerCase().includes(q)
    );
  }, [allTracks, pickerSearch]);

  const openAddMusicModal = () => {
    setPickerSearch("");
    setPickedTrackPaths(new Set());
    setAddingMusic(true);
  };

  const togglePickTrack = (path: string) => {
    if (existingInPlaylist.has(path)) return;
    setPickedTrackPaths((prev) => {
      const next = new Set(prev);
      if (next.has(path)) next.delete(path);
      else next.add(path);
      return next;
    });
  };

  const handleConfirmAddTracks = async () => {
    if (pickedTrackPaths.size === 0) return;
    setAddingTracksBusy(true);
    try {
      await onAddTracks(playlist.id, Array.from(pickedTrackPaths));
      setAddingMusic(false);
      setPickedTrackPaths(new Set());
    } finally {
      setAddingTracksBusy(false);
    }
  };
  const [name, setName] = useState(playlist.name);
  const [description, setDescription] = useState(playlist.description);
  const [pickedPath, setPickedPath] = useState<string | null>(null);
  const [pastedImage, setPastedImage] = useState<ClipboardImage | null>(null);
  const [cropCandidate, setCropCandidate] = useState<ClipboardImage | null>(null);
  const [removeCover, setRemoveCover] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const openEditor = () => {
    setName(playlist.name);
    setDescription(playlist.description);
    setPickedPath(null);
    setPastedImage(null);
    setRemoveCover(false);
    setError(null);
    setEditing(true);
  };

  // Support Ctrl+V image paste directly while the Edit Playlist modal is open
  useEffect(() => {
    if (!editing) return;
    const onPaste = async (e: ClipboardEvent) => {
      const img = await extractImageFromClipboardData(e.clipboardData);
      if (img) {
        e.preventDefault();
        setCropCandidate(img);
        setError(null);
      }
    };
    window.addEventListener("paste", onPaste);
    return () => window.removeEventListener("paste", onPaste);
  }, [editing]);

  const handleChooseImage = async () => {
    const picked = await pickCoverImage();
    if (!picked) return;
    setError(null);
    try {
      const loaded = await readCoverImageFile(picked);
      setCropCandidate(loaded);
    } catch {
      setPickedPath(picked);
      setPastedImage(null);
      setRemoveCover(false);
    }
  };

  const handlePasteButton = async () => {
    setError(null);
    try {
      const img = await readImageFromClipboard();
      if (!img) {
        setError("No image found in clipboard. Copy an image first, then click Paste.");
        return;
      }
      setCropCandidate(img);
    } catch (err) {
      setError(err instanceof Error ? err.message : String(err));
    }
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim()) {
      setError("Playlist name cannot be empty.");
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await onUpdatePlaylist({
        id: playlist.id,
        name: name.trim(),
        description,
        coverImagePath: pickedPath ?? undefined,
        coverImageBytes: pastedImage?.bytes,
        coverImageMime: pastedImage?.mime,
        removeCover,
      });
      setEditing(false);
    } catch (err) {
      setError(err instanceof Error ? err.message : String(err));
    } finally {
      setSaving(false);
    }
  };

  const currentCoverUrl = getCoverUrl(playlist.coverHash);
  const modalPreviewUrl = removeCover
    ? null
    : pastedImage?.previewUrl ?? currentCoverUrl;

  return (
    <>
      <div className="relative px-6 pt-16 pb-5 overflow-hidden shrink-0">
        {/* Soft Cover-Tinted Ambient Gradient */}
        {currentCoverUrl ? (
          <div className="pointer-events-none absolute inset-0 overflow-hidden">
            <img
              src={currentCoverUrl}
              alt=""
              aria-hidden="true"
              className="w-full h-full object-cover scale-125 opacity-25 blur-2xl"
            />
            <div className="absolute inset-0 bg-gradient-to-b from-black/25 via-[var(--app-bg)]/65 to-[var(--app-bg)]" />
          </div>
        ) : (
          <div
            className="pointer-events-none absolute inset-0"
            style={{
              background:
                "linear-gradient(180deg, rgba(var(--glass-tint-rgb), 0.14) 0%, transparent 100%)",
            }}
          />
        )}

        <div className="relative z-10 flex flex-col sm:flex-row sm:items-end gap-5">
          {/* Large Rounded-Square Playlist Cover */}
          <motion.button
            whileHover={{ scale: 1.02 }}
            whileTap={{ scale: 0.98 }}
            type="button"
            onClick={openEditor}
            className="relative w-32 h-32 sm:w-36 sm:h-36 rounded-2xl bg-white/[0.06] border border-white/15 overflow-hidden shrink-0 flex items-center justify-center group cursor-pointer shadow-2xl shadow-black/50"
            title="Edit playlist picture & details"
          >
            {currentCoverUrl ? (
              <img
                src={currentCoverUrl}
                alt={playlist.name}
                className="w-full h-full object-cover"
              />
            ) : (
              <ListMusic className="w-12 h-12 text-slate-500" />
            )}
            <div className="absolute inset-0 bg-black/60 opacity-0 group-hover:opacity-100 flex flex-col items-center justify-center gap-1 text-xs font-medium text-white transition-opacity">
              <Pencil className="w-4 h-4" />
              <span>Edit Cover</span>
            </div>
          </motion.button>

          {/* Playlist Hero Info */}
          <div className="min-w-0 flex-1 space-y-2">
            <span className="text-[11px] font-semibold uppercase tracking-[0.16em] text-slate-300/80">
              Playlist
            </span>
            <h3 className="font-editorial text-2xl sm:text-3xl font-extrabold text-white truncate leading-tight">
              {playlist.name}
            </h3>
            {playlist.description ? (
              <p className="text-xs text-slate-300/85 line-clamp-2 max-w-2xl leading-relaxed">
                {playlist.description}
              </p>
            ) : (
              <button
                type="button"
                onClick={openEditor}
                className="text-xs text-slate-400 hover:text-slate-200 transition-colors cursor-pointer"
              >
                + Add description or cover picture
              </button>
            )}

            <p className="text-xs text-slate-300/80 tabular-nums">
              {trackCount} {trackCount === 1 ? "song" : "songs"}
              {trackCount > 0 ? `, ${formatTotalDuration(totalDurationMs)}` : ""}
            </p>

            {/* Hero Action Controls: strictly Play / Pause -> Shuffle -> More options (...) */}
            <div className="flex items-center gap-2.5 pt-1">
              <motion.button
                whileHover={{ scale: 1.05 }}
                whileTap={{ scale: 0.94 }}
                transition={MOTION_PRESS}
                type="button"
                onClick={onPlayAll}
                disabled={trackCount === 0}
                className="w-11 h-11 rounded-full flex items-center justify-center bg-white text-black shadow-lg shadow-black/40 disabled:bg-white/15 disabled:text-white/35 transition-colors cursor-pointer"
                title={isPlayingPlaylist ? "Pause" : "Play playlist"}
              >
                {isPlayingPlaylist ? (
                  <Pause className="w-5 h-5 fill-current" />
                ) : (
                  <Play className="w-5 h-5 fill-current ml-0.5" />
                )}
              </motion.button>

              <motion.button
                whileHover={{ scale: 1.05 }}
                whileTap={{ scale: 0.94 }}
                transition={MOTION_PRESS}
                type="button"
                onClick={onToggleShuffle}
                className={`w-10 h-10 rounded-full flex items-center justify-center glass-pill transition-colors cursor-pointer ${
                  shuffleEnabled
                    ? "bg-white/[0.18] text-white border-white/30"
                    : "text-slate-300 hover:text-white"
                }`}
                title={shuffleEnabled ? "Shuffle: On" : "Shuffle: Off"}
              >
                <Shuffle className="w-4 h-4" />
              </motion.button>

              {/* More options (...) with portaled frosted hover tooltip + frosted glass popover */}
              <div className="relative">
                <motion.button
                  ref={moreBtnRef}
                  whileHover={{ scale: 1.05 }}
                  whileTap={{ scale: 0.94 }}
                  transition={MOTION_PRESS}
                  type="button"
                  onMouseEnter={() => {
                    computeTooltipPosition();
                    setMoreTooltipOpen(true);
                  }}
                  onMouseLeave={() => setMoreTooltipOpen(false)}
                  onClick={() => {
                    setMoreTooltipOpen(false);
                    if (!moreMenuOpen) {
                      computeMenuPosition();
                      setMoreMenuOpen(true);
                    } else {
                      setMoreMenuOpen(false);
                    }
                  }}
                  className={`w-10 h-10 rounded-full flex items-center justify-center glass-pill transition-colors cursor-pointer ${
                    moreMenuOpen
                      ? "bg-white/[0.18] text-white border-white/30"
                      : "text-slate-300 hover:text-white"
                  }`}
                  aria-label="More options"
                >
                  <MoreHorizontal className="w-4 h-4" />
                </motion.button>

                {/* Portaled Frosted Glass Hover Tooltip */}
                {createPortal(
                  <AnimatePresence>
                    {moreTooltipOpen && !moreMenuOpen && (
                      <motion.div
                        initial={{ opacity: 0, y: 4, scale: 0.95 }}
                        animate={{ opacity: 1, y: 0, scale: 1 }}
                        exit={{ opacity: 0, y: 2, scale: 0.96, transition: MOTION_LEAVE }}
                        transition={MOTION_BOUNCY}
                        style={{
                          top: tooltipPos.top,
                          left: tooltipPos.left,
                          transform: "translate(-50%, -100%)",
                        }}
                        className="pointer-events-none fixed z-[9999] px-2.5 py-1 rounded-full glass-popover text-[11px] font-medium text-white whitespace-nowrap select-none"
                      >
                        More options
                      </motion.div>
                    )}
                  </AnimatePresence>,
                  document.body
                )}

                {/* Portaled Frosted Glass More Options Popover */}
                {createPortal(
                  <AnimatePresence>
                    {moreMenuOpen && (
                      <motion.div
                        ref={morePopoverRef}
                        initial={{ opacity: 0, scale: 0.96, y: -4 }}
                        animate={{ opacity: 1, scale: 1, y: 0 }}
                        exit={{ opacity: 0, scale: 0.96, y: -4, transition: MOTION_LEAVE }}
                        transition={MOTION_BOUNCY}
                        style={{ top: menuPos.top, left: menuPos.left }}
                        onClick={(e) => e.stopPropagation()}
                        className="fixed z-[9999] liquid-glass-popover rounded-2xl w-52 p-1.5 text-slate-100 select-none"
                      >
                        <button
                          type="button"
                          onClick={() => {
                            setMoreMenuOpen(false);
                            openAddMusicModal();
                          }}
                          className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-left text-[12.5px] font-medium text-slate-200 hover:bg-white/[0.1] hover:text-white transition-colors cursor-pointer"
                        >
                          <Plus className="w-3.5 h-3.5 text-slate-300 shrink-0" />
                          <span>Add music</span>
                        </button>

                        <button
                          type="button"
                          onClick={() => {
                            setMoreMenuOpen(false);
                            openEditor();
                          }}
                          className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-left text-[12.5px] font-medium text-slate-200 hover:bg-white/[0.1] hover:text-white transition-colors cursor-pointer"
                        >
                          <Pencil className="w-3.5 h-3.5 text-slate-300 shrink-0" />
                          <span>Edit</span>
                        </button>

                        <div className="my-1.5 border-t border-white/[0.08]" />

                        <button
                          type="button"
                          onClick={() => {
                            setMoreMenuOpen(false);
                            setConfirmDelete(true);
                          }}
                          className="w-full flex items-center gap-2.5 px-2.5 py-2 rounded-xl text-left text-[12.5px] font-medium text-[#FF6B8A] hover:bg-[#FF3B48]/15 hover:text-[#FF83AC] transition-colors cursor-pointer"
                        >
                          <Trash2 className="w-3.5 h-3.5 shrink-0" />
                          <span>Remove from library</span>
                        </button>
                      </motion.div>
                    )}
                  </AnimatePresence>,
                  document.body
                )}
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Edit Playlist Details Modal */}
      {editing && (
        <div
          data-playlist-modal="true"
          className="fixed inset-0 z-50 bg-slate-950/85 backdrop-blur-sm flex items-center justify-center p-4"
          onClick={() => setEditing(false)}
        >
          <form
            onSubmit={handleSave}
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-lg rounded-xl bg-slate-900 border border-slate-800 shadow-2xl shadow-black/70 overflow-hidden"
          >
            <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between">
              <h3 className="text-sm font-semibold text-slate-100">Edit Playlist Details</h3>
              <button
                type="button"
                onClick={() => setEditing(false)}
                className="p-1 rounded text-slate-400 hover:text-slate-100 hover:bg-slate-800 cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="p-5 space-y-4">
              <div className="flex gap-4">
                {/* Cover Art Picker + Paste */}
                <div className="w-36 shrink-0 space-y-2">
                  <div className="relative w-36 h-36 rounded-lg bg-slate-950 border border-slate-800 overflow-hidden flex items-center justify-center">
                    {modalPreviewUrl ? (
                      <img
                        src={modalPreviewUrl}
                        alt=""
                        className="w-full h-full object-cover"
                      />
                    ) : (
                      <ListMusic className="w-10 h-10 text-slate-700" />
                    )}
                    {pickedPath && !pastedImage && (
                      <div className="absolute bottom-1.5 left-1.5 right-1.5 px-1.5 py-0.5 rounded bg-teal-500/90 text-slate-950 text-[10px] font-semibold text-center truncate">
                        New file selected
                      </div>
                    )}
                    {pastedImage && (
                      <div className="absolute bottom-1.5 left-1.5 right-1.5 px-1.5 py-0.5 rounded bg-teal-500/90 text-slate-950 text-[10px] font-semibold text-center truncate">
                        Pasted from clipboard
                      </div>
                    )}
                  </div>

                  <div className="grid grid-cols-2 gap-1.5">
                    <button
                      type="button"
                      onClick={handleChooseImage}
                      className="flex items-center justify-center gap-1 px-2 py-1 rounded text-[11px] bg-slate-800 hover:bg-slate-700 text-slate-200 border border-slate-700/80 transition-colors cursor-pointer"
                      title="Choose image file"
                    >
                      <ImagePlus className="w-3 h-3 text-teal-400" />
                      <span>File</span>
                    </button>
                    <button
                      type="button"
                      onClick={handlePasteButton}
                      className="flex items-center justify-center gap-1 px-2 py-1 rounded text-[11px] bg-slate-800 hover:bg-slate-700 text-slate-200 border border-slate-700/80 transition-colors cursor-pointer"
                      title="Paste image from clipboard (or press Ctrl+V)"
                    >
                      <ClipboardPaste className="w-3 h-3 text-teal-400" />
                      <span>Paste</span>
                    </button>
                  </div>

                  {(modalPreviewUrl || pickedPath) && (
                    <button
                      type="button"
                      onClick={() => {
                        setRemoveCover(true);
                        setPickedPath(null);
                        setPastedImage(null);
                      }}
                      className="w-full flex items-center justify-center gap-1 px-2 py-1 rounded text-[11px] text-rose-400 hover:bg-rose-500/10 transition-colors cursor-pointer"
                    >
                      <Trash2 className="w-3 h-3" />
                      <span>Remove picture</span>
                    </button>
                  )}
                </div>

                {/* Name & Description */}
                <div className="flex-1 space-y-3 min-w-0">
                  <div>
                    <label className="block text-[11px] font-medium uppercase tracking-wider text-slate-400 mb-1">
                      Name
                    </label>
                    <input
                      type="text"
                      value={name}
                      onChange={(e) => setName(e.target.value)}
                      className="w-full px-3 py-1.5 text-xs bg-slate-950 border border-slate-800 rounded-md text-slate-100 focus:outline-none focus:border-teal-500/60"
                    />
                  </div>

                  <div>
                    <label className="block text-[11px] font-medium uppercase tracking-wider text-slate-400 mb-1">
                      Description
                    </label>
                    <textarea
                      value={description}
                      onChange={(e) => setDescription(e.target.value)}
                      rows={4}
                      placeholder="Add an optional description for this playlist..."
                      className="w-full px-3 py-2 text-xs bg-slate-950 border border-slate-800 rounded-md text-slate-100 placeholder-slate-600 focus:outline-none focus:border-teal-500/60 resize-none"
                    />
                  </div>

                  <p className="text-[11px] text-slate-500">
                    Tip: You can press <kbd className="px-1 py-0.5 rounded bg-slate-800 text-slate-300">Ctrl+V</kbd> anywhere here to paste a cover picture from your clipboard.
                  </p>
                </div>
              </div>

              {error && (
                <div className="flex items-start gap-2 px-3 py-2 rounded-md text-xs bg-rose-500/15 text-rose-300 border border-rose-500/30">
                  <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{error}</span>
                </div>
              )}
            </div>

            <div className="px-5 py-3 bg-slate-950/60 border-t border-slate-800 flex items-center justify-end gap-2">
              <button
                type="button"
                onClick={() => setEditing(false)}
                className="px-3 py-1.5 rounded-md text-xs text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={saving}
                className="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-md text-xs font-medium bg-teal-500 hover:bg-teal-400 text-slate-950 disabled:opacity-50 transition-colors cursor-pointer"
              >
                {saving ? (
                  <Loader2 className="w-3.5 h-3.5 animate-spin" />
                ) : (
                  <Save className="w-3.5 h-3.5" />
                )}
                <span>{saving ? "Saving..." : "Save Changes"}</span>
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Add Music to Playlist Modal */}
      {addingMusic && (
        <div
          className="fixed inset-0 z-50 bg-slate-950/85 backdrop-blur-sm flex items-center justify-center p-4"
          onClick={() => !addingTracksBusy && setAddingMusic(false)}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-2xl max-h-[82vh] rounded-xl bg-slate-900 border border-slate-800 shadow-2xl shadow-black/75 flex flex-col overflow-hidden"
          >
            <div className="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between gap-3 shrink-0">
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-slate-100 truncate">
                  Add Music to &ldquo;{playlist.name}&rdquo;
                </h3>
                <p className="text-[11px] text-slate-500">
                  Select tracks from your library to add to this playlist.
                </p>
              </div>
              <button
                type="button"
                onClick={() => setAddingMusic(false)}
                className="p-1.5 rounded-md text-slate-400 hover:text-slate-100 hover:bg-slate-800 cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {/* Search bar */}
            <div className="px-5 py-3 border-b border-slate-800/80 bg-slate-950/50 flex items-center gap-2 shrink-0">
              <div className="relative flex-1">
                <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
                <input
                  type="text"
                  autoFocus
                  value={pickerSearch}
                  onChange={(e) => setPickerSearch(e.target.value)}
                  placeholder="Search library by title, artist, or album..."
                  className="w-full pl-8 pr-7 py-1.5 text-xs bg-slate-900 border border-slate-800 rounded-md text-slate-100 placeholder-slate-500 focus:outline-none focus:border-teal-500/60"
                />
                {pickerSearch && (
                  <button
                    type="button"
                    onClick={() => setPickerSearch("")}
                    className="absolute right-2 top-1/2 -translate-y-1/2 text-slate-500 hover:text-slate-200 cursor-pointer"
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                )}
              </div>

              <button
                type="button"
                onClick={() => {
                  const addable = filteredLibraryTracks
                    .filter((t) => !existingInPlaylist.has(t.path))
                    .map((t) => t.path);
                  setPickedTrackPaths(new Set(addable));
                }}
                className="px-2.5 py-1.5 rounded-md text-xs bg-slate-800 hover:bg-slate-700 text-slate-300 border border-slate-700/80 transition-colors cursor-pointer shrink-0"
              >
                Select All
              </button>
            </div>

            {/* Track list */}
            <div className="flex-1 overflow-y-auto divide-y divide-slate-800/60">
              {filteredLibraryTracks.length === 0 ? (
                <div className="p-8 text-center">
                  <Music2 className="w-8 h-8 text-slate-700 mx-auto mb-2" />
                  <p className="text-xs text-slate-400">
                    {allTracks.length === 0
                      ? "Your library has no tracks yet. Add a music folder first."
                      : "No tracks match your search."}
                  </p>
                </div>
              ) : (
                filteredLibraryTracks.map((track) => {
                  const alreadyIn = existingInPlaylist.has(track.path);
                  const isPicked = pickedTrackPaths.has(track.path);
                  const coverUrl = getCoverUrl(track.coverHash);

                  return (
                    <div
                      key={track.path}
                      onClick={() => togglePickTrack(track.path)}
                      className={`px-4 py-2.5 flex items-center gap-3 transition-colors ${
                        alreadyIn
                          ? "opacity-55 cursor-default bg-slate-950/30"
                          : isPicked
                          ? "bg-teal-500/15 cursor-pointer"
                          : "hover:bg-slate-800/60 cursor-pointer"
                      }`}
                    >
                      <div
                        className={`w-4 h-4 rounded border flex items-center justify-center shrink-0 ${
                          alreadyIn
                            ? "border-slate-700 bg-slate-800 text-slate-400"
                            : isPicked
                            ? "border-teal-400 bg-teal-500 text-slate-950"
                            : "border-slate-600"
                        }`}
                      >
                        {(alreadyIn || isPicked) && (
                          <Check className="w-3 h-3 stroke-[3]" />
                        )}
                      </div>

                      <div className="w-9 h-9 rounded bg-slate-800 border border-slate-700/60 overflow-hidden shrink-0 flex items-center justify-center">
                        {coverUrl ? (
                          <img
                            src={coverUrl}
                            alt=""
                            loading="lazy"
                            className="w-full h-full object-cover"
                          />
                        ) : (
                          <Music2 className="w-4 h-4 text-slate-600" />
                        )}
                      </div>

                      <div className="min-w-0 flex-1">
                        <p className="text-xs font-medium text-slate-100 truncate">
                          {track.title}
                        </p>
                        <p className="text-[11px] text-slate-400 truncate">
                          {track.artist} · {track.album}
                        </p>
                      </div>

                      <div className="flex items-center gap-2 shrink-0">
                        <span className="text-[11px] text-slate-500 tabular-nums">
                          {formatDuration(track.durationMs)}
                        </span>
                        {alreadyIn && (
                          <span className="px-1.5 py-0.5 rounded bg-slate-800 text-slate-400 text-[10px]">
                            Added
                          </span>
                        )}
                      </div>
                    </div>
                  );
                })
              )}
            </div>

            <div className="px-5 py-3 bg-slate-950/60 border-t border-slate-800 flex items-center justify-between gap-2 shrink-0">
              <span className="text-xs text-slate-400 tabular-nums">
                {pickedTrackPaths.size}{" "}
                {pickedTrackPaths.size === 1 ? "track" : "tracks"} selected
              </span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={addingTracksBusy}
                  onClick={() => setAddingMusic(false)}
                  className="px-3 py-1.5 rounded-md text-xs text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors cursor-pointer"
                >
                  Cancel
                </button>
                <button
                  type="button"
                  disabled={addingTracksBusy || pickedTrackPaths.size === 0}
                  onClick={handleConfirmAddTracks}
                  className="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-md text-xs font-medium bg-teal-500 hover:bg-teal-400 text-slate-950 disabled:bg-slate-800 disabled:text-slate-500 transition-colors cursor-pointer"
                >
                  {addingTracksBusy ? (
                    <Loader2 className="w-3.5 h-3.5 animate-spin" />
                  ) : (
                    <Plus className="w-3.5 h-3.5" />
                  )}
                  <span>
                    Add {pickedTrackPaths.size > 0 ? pickedTrackPaths.size : ""}{" "}
                    {pickedTrackPaths.size === 1 ? "Track" : "Tracks"}
                  </span>
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Confirm Delete Playlist Modal */}
      {confirmDelete && (
        <div
          className="fixed inset-0 z-50 bg-slate-950/85 backdrop-blur-sm flex items-center justify-center p-4"
          onClick={() => !deleting && setConfirmDelete(false)}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-sm rounded-xl bg-slate-900 border border-slate-800 shadow-2xl shadow-black/75 overflow-hidden"
          >
            <div className="p-5 space-y-2">
              <div className="flex items-center gap-2 text-rose-400">
                <Trash2 className="w-4 h-4 shrink-0" />
                <h3 className="text-sm font-semibold text-slate-100">Delete Playlist</h3>
              </div>
              <p className="text-xs text-slate-400 leading-relaxed">
                Are you sure you want to delete{" "}
                <strong className="text-slate-200">{playlist.name}</strong>? Your audio
                files on disk will not be deleted.
              </p>
            </div>
            <div className="px-5 py-3 bg-slate-950/60 border-t border-slate-800 flex items-center justify-end gap-2">
              <button
                type="button"
                disabled={deleting}
                onClick={() => setConfirmDelete(false)}
                className="px-3 py-1.5 rounded-md text-xs text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={deleting}
                onClick={async () => {
                  setDeleting(true);
                  try {
                    await onDeletePlaylist(playlist.id);
                    setConfirmDelete(false);
                  } finally {
                    setDeleting(false);
                  }
                }}
                className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-md text-xs font-medium bg-rose-500 hover:bg-rose-400 text-slate-950 disabled:opacity-50 transition-colors cursor-pointer"
              >
                {deleting ? (
                  <Loader2 className="w-3.5 h-3.5 animate-spin" />
                ) : (
                  <Trash2 className="w-3.5 h-3.5" />
                )}
                <span>{deleting ? "Deleting..." : "Delete Playlist"}</span>
              </button>
            </div>
          </div>
        </div>
      )}

      {cropCandidate && (
        <ImageCropModal
          image={cropCandidate}
          title="Crop Playlist Cover"
          onConfirm={(cropped) => {
            setPastedImage(cropped);
            setPickedPath(null);
            setRemoveCover(false);
            setCropCandidate(null);
          }}
          onCancel={() => setCropCandidate(null)}
        />
      )}
    </>
  );
};
