import React, { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { AnimatePresence, motion } from "motion/react";
import {
  Check,
  Download,
  ExternalLink,
  Folder,
  FolderMinus,
  FolderOpen,
  FolderPlus,
  GripVertical,
  Heart,
  Home,
  Library,
  ListMusic,
  Music2,
  Plus,
  Settings,
  X,
} from "lucide-react";

import type { FolderTreeNode, LibraryView, Playlist } from "../types/music";
import { api, getCoverUrl } from "../lib/api";
import { normalizePath } from "../lib/format";
import {
  MOTION_BOUNCY,
  MOTION_LEAVE,
  MOTION_PRESS,
  MOTION_SMOOTH,
} from "../lib/motion";
import {
  reorderByInsertion,
  startPointerReorder,
  type DragIndicatorState,
} from "../lib/reorder";

interface SidebarProps {
  collapsed: boolean;
  onToggleCollapse: () => void;
  activeView: LibraryView;
  onSelectView: (view: LibraryView) => void;
  downloadedCount: number;
  activeDownloadsCount: number;
  downloadFolder: string | null;
  folderTree: FolderTreeNode[];
  playlists: Playlist[];
  isScanning: boolean;
  hasUpdateAvailable?: boolean;
  onAddMusicFolder: () => void;
  onRemoveMusicFolder: (path: string) => Promise<void>;
  onOpenSettings: () => void;
  onCreatePlaylist: (name: string) => Promise<void>;
  onReorderPlaylists: (orderedIds: number[]) => void;
}

export const Sidebar: React.FC<SidebarProps> = ({
  collapsed,
  onToggleCollapse,
  activeView,
  onSelectView,
  downloadedCount,
  activeDownloadsCount,
  downloadFolder,
  folderTree,
  playlists,
  isScanning,
  hasUpdateAvailable = false,
  onAddMusicFolder,
  onRemoveMusicFolder,
  onOpenSettings,
  onCreatePlaylist,
  onReorderPlaylists,
}) => {
  const asideRef = useRef<HTMLElement>(null);
  const scrollNavRef = useRef<HTMLDivElement>(null);
  const folderPopoverRef = useRef<HTMLDivElement>(null);
  const portalFolderPopoverRef = useRef<HTMLDivElement>(null);
  const collapsedFolderBtnRef = useRef<HTMLButtonElement>(null);
  const [dragState, setDragState] = useState<DragIndicatorState | null>(null);
  const [creatingPlaylist, setCreatingPlaylist] = useState(false);
  const [newPlaylistName, setNewPlaylistName] = useState("");
  const [folderDrawerOpen, setFolderDrawerOpen] = useState(false);
  const [collapsedPopoverPos, setCollapsedPopoverPos] = useState<{
    left: number;
    bottom: number;
  } | null>(null);
  const [confirmRemoveFolder, setConfirmRemoveFolder] =
    useState<FolderTreeNode | null>(null);
  const [removingFolder, setRemovingFolder] = useState(false);

  const [hoveredTip, setHoveredTip] = useState<{
    label: string;
    top: number;
    left: number;
  } | null>(null);

  const showRightTooltip = (el: HTMLElement | null, label: string) => {
    if (!el) return;
    const rect = el.getBoundingClientRect();
    setHoveredTip({
      label,
      top: rect.top + rect.height / 2,
      left: rect.right + 10,
    });
  };

  useEffect(() => {
    setHoveredTip(null);
    setFolderDrawerOpen(false);
  }, [collapsed]);

  useEffect(() => {
    if (!folderDrawerOpen) return;
    const onMouseDown = (e: MouseEvent) => {
      const target = e.target as Node;
      const inAnchor = folderPopoverRef.current?.contains(target) ?? false;
      const inPortal = portalFolderPopoverRef.current?.contains(target) ?? false;
      if (!inAnchor && !inPortal) {
        setFolderDrawerOpen(false);
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setFolderDrawerOpen(false);
    };
    const onResize = () => setFolderDrawerOpen(false);
    window.addEventListener("mousedown", onMouseDown);
    window.addEventListener("keydown", onKeyDown);
    window.addEventListener("resize", onResize);
    return () => {
      window.removeEventListener("mousedown", onMouseDown);
      window.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("resize", onResize);
    };
  }, [folderDrawerOpen]);

  const toggleCollapsedFolderDrawer = () => {
    setFolderDrawerOpen((open) => {
      const next = !open;
      if (next && collapsedFolderBtnRef.current) {
        const btnRect = collapsedFolderBtnRef.current.getBoundingClientRect();
        const railRight = asideRef.current?.getBoundingClientRect().right ?? btnRect.right;
        const estimatedHeight = 290;
        const rawBottom = window.innerHeight - btnRect.bottom;
        const clampedBottom = Math.max(
          16,
          Math.min(rawBottom, window.innerHeight - estimatedHeight - 16)
        );
        setCollapsedPopoverPos({
          left: Math.round(railRight + 12),
          bottom: Math.round(clampedBottom),
        });
      }
      return next;
    });
  };

  const handleCreateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = newPlaylistName.trim();
    if (!trimmed) return;
    await onCreatePlaylist(trimmed);
    setNewPlaylistName("");
    setCreatingPlaylist(false);
  };

  const navItemClass = (active: boolean) =>
    `w-full flex items-center gap-2.5 px-3 py-2 rounded-xl text-[13px] transition-colors duration-150 cursor-pointer ${
      active
        ? "bg-white/[0.13] text-white font-semibold shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
        : "text-slate-300/90 hover:bg-white/[0.07] hover:text-white font-medium"
    }`;

  const railIconBtnClass = (active: boolean) =>
    `w-11 h-11 rounded-2xl flex items-center justify-center transition-colors cursor-pointer ${
      active
        ? "bg-white/[0.15] text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
        : "text-slate-400 hover:bg-white/[0.08] hover:text-white"
    }`;

  const folderPopoverBody = (
    <>
      <div className="px-2 py-1.5 flex items-center justify-between border-b border-white/10 mb-1.5">
        <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
          Folders
        </span>
        <button
          type="button"
          onClick={() => setFolderDrawerOpen(false)}
          className="p-0.5 rounded text-slate-500 hover:text-white cursor-pointer"
        >
          <X className="w-3.5 h-3.5" />
        </button>
      </div>

      {downloadFolder && (
        <div className="flex items-center gap-1 mb-1">
          <button
            type="button"
            onClick={() => {
              onSelectView({ type: "folder", path: downloadFolder });
              setFolderDrawerOpen(false);
            }}
            className={`flex-1 min-w-0 flex items-center gap-2 px-2 py-1.5 rounded-lg text-left transition-colors cursor-pointer ${
              activeView.type === "folder" &&
              normalizePath(activeView.path) === normalizePath(downloadFolder)
                ? "bg-white/[0.14] text-white font-medium"
                : "hover:bg-white/[0.07] text-slate-200"
            }`}
            title={downloadFolder}
          >
            <FolderOpen className="w-3.5 h-3.5 text-white shrink-0" />
            <span className="truncate flex-1">Download Folder</span>
            <span className="text-[11px] text-slate-400 tabular-nums">
              {downloadedCount}
            </span>
          </button>
          <button
            type="button"
            onClick={() => {
              api.openFolderInExplorer(downloadFolder).catch(console.error);
            }}
            className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer shrink-0"
            title="Open Download Folder in Explorer"
          >
            <ExternalLink className="w-3.5 h-3.5" />
          </button>
        </div>
      )}

      {folderTree.length > 0 && (
        <div className="max-h-40 overflow-y-auto space-y-0.5 py-1 border-t border-white/10">
          {folderTree.map((node) => {
            const isActive =
              activeView.type === "folder" &&
              normalizePath(activeView.path) === normalizePath(node.fullPath);
            return (
              <div key={node.fullPath} className="group flex items-center gap-1">
                <button
                  type="button"
                  onClick={() => {
                    onSelectView({ type: "folder", path: node.fullPath });
                    setFolderDrawerOpen(false);
                  }}
                  className={`flex-1 min-w-0 flex items-center gap-2 px-2 py-1.5 rounded-lg text-left transition-colors cursor-pointer ${
                    isActive
                      ? "bg-white/[0.14] text-white font-medium"
                      : "hover:bg-white/[0.07] text-slate-300"
                  }`}
                  title={node.fullPath}
                >
                  <Folder className="w-3.5 h-3.5 text-slate-400 shrink-0" />
                  <span className="truncate flex-1">{node.name}</span>
                  <span className="text-[11px] text-slate-500 tabular-nums">
                    {node.trackCount}
                  </span>
                </button>
                {node.isRoot && (
                  <button
                    type="button"
                    onClick={() => {
                      setFolderDrawerOpen(false);
                      setConfirmRemoveFolder(node);
                    }}
                    className="p-1 rounded text-slate-500 hover:text-rose-400 hover:bg-rose-500/10 opacity-0 group-hover:opacity-100 transition-opacity cursor-pointer shrink-0"
                    title={`Remove "${node.name}"`}
                  >
                    <X className="w-3 h-3" />
                  </button>
                )}
              </div>
            );
          })}
        </div>
      )}

      <div className="pt-1.5 mt-1 border-t border-white/10">
        <button
          type="button"
          disabled={isScanning}
          onClick={() => {
            setFolderDrawerOpen(false);
            onAddMusicFolder();
          }}
          className="w-full flex items-center justify-center gap-1.5 px-2.5 py-1.5 rounded-full text-xs font-semibold bg-white text-black hover:bg-white/90 transition-colors disabled:opacity-50 cursor-pointer"
        >
          <FolderPlus className="w-3.5 h-3.5" />
          <span>{isScanning ? "Scanning..." : "Add Music Folder"}</span>
        </button>
      </div>
    </>
  );

  const renderInlineFolderPopover = () => (
    <AnimatePresence>
      {!collapsed && folderDrawerOpen && (
        <motion.div
          initial={{ opacity: 0, y: 8, scale: 0.96 }}
          animate={{ opacity: 1, y: 0, scale: 1 }}
          exit={{ opacity: 0, y: 6, scale: 0.96 }}
          transition={MOTION_BOUNCY}
          className="glass-popover absolute z-50 p-2 text-xs text-slate-200 left-2.5 right-2.5 bottom-full mb-2 w-auto"
        >
          {folderPopoverBody}
        </motion.div>
      )}
    </AnimatePresence>
  );

  const renderPortaledCollapsedFolderPopover = () =>
    createPortal(
      <AnimatePresence>
        {collapsed && folderDrawerOpen && collapsedPopoverPos && (
          <motion.div
            ref={portalFolderPopoverRef}
            initial={{ opacity: 0, x: -6, scale: 0.97 }}
            animate={{ opacity: 1, x: 0, scale: 1 }}
            exit={{ opacity: 0, x: -6, scale: 0.97 }}
            transition={{ duration: 0.18, ease: [0.22, 1, 0.36, 1] }}
            style={{
              left: collapsedPopoverPos.left,
              bottom: collapsedPopoverPos.bottom,
              maxHeight: "calc(100vh - 32px)",
            }}
            className="glass-popover fixed z-[120] w-64 p-2 text-xs text-slate-200 overflow-y-auto sidebar-scroll"
          >
            {folderPopoverBody}
          </motion.div>
        )}
      </AnimatePresence>,
      document.body
    );

  const toggleTooltipText = collapsed ? "Open library" : "Show covers only";

  return (
    <motion.aside
      ref={asideRef}
      initial={false}
      animate={{ width: collapsed ? 74 : 256 }}
      transition={MOTION_SMOOTH}
      className="relative shrink-0 h-[calc(100%-108px)] glass-island flex flex-col select-none overflow-visible"
    >
      {/* Subtle Interactive Vertical Handle Along Right Edge */}
      <button
        type="button"
        onClick={onToggleCollapse}
        onMouseEnter={(e) => showRightTooltip(e.currentTarget, toggleTooltipText)}
        onMouseLeave={() => setHoveredTip(null)}
        aria-label={toggleTooltipText}
        className="group absolute -right-1.5 top-1/2 -translate-y-1/2 z-30 w-3 h-16 flex items-center justify-center cursor-pointer"
      >
        <span className="w-1 h-9 rounded-full bg-white/15 group-hover:bg-white/45 group-hover:h-12 transition-all duration-150" />
      </button>

      {/* Top Row: Library Toggle Button (Show covers only <-> Open library) */}
      <div
        data-tauri-drag-region
        onDoubleClick={() => getCurrentWindow().toggleMaximize().catch(() => {})}
        className={`h-14 flex items-center shrink-0 ${
          collapsed ? "justify-center px-2" : "justify-between px-3.5"
        }`}
      >
        <motion.button
          whileHover={{ scale: 1.04 }}
          whileTap={{ scale: 0.94 }}
          transition={MOTION_PRESS}
          type="button"
          onClick={onToggleCollapse}
          onMouseEnter={(e) => showRightTooltip(e.currentTarget, toggleTooltipText)}
          onMouseLeave={() => setHoveredTip(null)}
          className={`inline-flex items-center gap-2.5 rounded-xl transition-colors cursor-pointer ${
            collapsed
              ? "w-11 h-11 justify-center text-slate-200 hover:bg-white/[0.1] hover:text-white"
              : "px-2.5 py-2 text-slate-200 hover:bg-white/[0.08] hover:text-white"
          }`}
          aria-label={toggleTooltipText}
        >
          <Library className="w-4 h-4 shrink-0" />
          {!collapsed && (
            <span className="text-[13px] font-semibold tracking-tight whitespace-nowrap">
              Library
            </span>
          )}
        </motion.button>
      </div>

      {/* Scrollable Primary Nav: Home -> All Songs -> Favourite -> Playlists */}
      <div
        ref={scrollNavRef}
        className={`flex-1 overflow-y-auto overflow-x-hidden sidebar-scroll pb-3 ${
          collapsed ? "px-2 flex flex-col items-center gap-1.5" : "px-2.5 space-y-5"
        }`}
      >
        {collapsed ? (
          <>
            <motion.button
              whileTap={{ scale: 0.94 }}
              transition={MOTION_PRESS}
              type="button"
              onClick={() => onSelectView({ type: "home" })}
              onMouseEnter={(e) => showRightTooltip(e.currentTarget, "Home")}
              onMouseLeave={() => setHoveredTip(null)}
              className={railIconBtnClass(activeView.type === "home")}
              aria-label="Home"
            >
              <Home className="w-4 h-4" />
            </motion.button>

            <motion.button
              whileTap={{ scale: 0.94 }}
              transition={MOTION_PRESS}
              type="button"
              onClick={() => onSelectView({ type: "all" })}
              onMouseEnter={(e) => showRightTooltip(e.currentTarget, "All Songs")}
              onMouseLeave={() => setHoveredTip(null)}
              className={railIconBtnClass(activeView.type === "all")}
              aria-label="All Songs"
            >
              <Music2 className="w-4 h-4" />
            </motion.button>

            <motion.button
              whileTap={{ scale: 0.94 }}
              transition={MOTION_PRESS}
              type="button"
              onClick={() => onSelectView({ type: "favourites" })}
              onMouseEnter={(e) => showRightTooltip(e.currentTarget, "Favourite")}
              onMouseLeave={() => setHoveredTip(null)}
              className={`w-11 h-11 rounded-2xl flex items-center justify-center transition-colors cursor-pointer ${
                activeView.type === "favourites"
                  ? "bg-white/[0.15] text-[#FF83AC] shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
                  : "text-slate-400 hover:bg-white/[0.08] hover:text-white"
              }`}
              aria-label="Favourite"
            >
              <Heart
                className={`w-4 h-4 ${
                  activeView.type === "favourites" ? "fill-[#FF83AC]" : ""
                }`}
              />
            </motion.button>

            {playlists.length > 0 && (
              <>
                <div className="w-8 border-t border-white/10 my-1.5 shrink-0" />
                <div className="flex flex-col items-center gap-2">
                  {playlists.map((pl) => {
                    const isActive =
                      activeView.type === "playlist" && activeView.id === pl.id;
                    const coverUrl = getCoverUrl(pl.coverHash);
                    return (
                      <motion.button
                        key={pl.id}
                        whileHover={{ scale: 1.05 }}
                        whileTap={{ scale: 0.94 }}
                        transition={MOTION_PRESS}
                        type="button"
                        onClick={() =>
                          onSelectView({ type: "playlist", id: pl.id })
                        }
                        onMouseEnter={(e) =>
                          showRightTooltip(
                            e.currentTarget,
                            `${pl.name} · ${pl.trackPaths.length} ${
                              pl.trackPaths.length === 1 ? "song" : "songs"
                            }`
                          )
                        }
                        onMouseLeave={() => setHoveredTip(null)}
                        className={`w-[46px] h-[46px] rounded-xl overflow-hidden flex items-center justify-center bg-white/[0.06] border transition-all cursor-pointer shrink-0 ${
                          isActive
                            ? "border-white/50 ring-2 ring-white/25"
                            : "border-white/10 hover:border-white/30"
                        }`}
                        aria-label={pl.name}
                      >
                        {coverUrl ? (
                          <img
                            src={coverUrl}
                            alt={pl.name}
                            className="w-full h-full object-cover"
                          />
                        ) : (
                          <ListMusic className="w-5 h-5 text-slate-300" />
                        )}
                      </motion.button>
                    );
                  })}
                </div>
              </>
            )}
          </>
        ) : (
          <>
            <nav className="space-y-1">
              <motion.button
                whileTap={{ scale: 0.985 }}
                transition={MOTION_PRESS}
                type="button"
                onClick={() => onSelectView({ type: "home" })}
                className={navItemClass(activeView.type === "home")}
              >
                <Home
                  className={`w-4 h-4 shrink-0 ${
                    activeView.type === "home" ? "text-white" : "text-slate-400"
                  }`}
                />
                <span className="flex-1 text-left truncate">Home</span>
              </motion.button>

              <motion.button
                whileTap={{ scale: 0.985 }}
                transition={MOTION_PRESS}
                type="button"
                onClick={() => onSelectView({ type: "all" })}
                className={navItemClass(activeView.type === "all")}
              >
                <Music2
                  className={`w-4 h-4 shrink-0 ${
                    activeView.type === "all" ? "text-white" : "text-slate-400"
                  }`}
                />
                <span className="flex-1 text-left truncate">All Songs</span>
              </motion.button>

              <motion.button
                whileTap={{ scale: 0.985 }}
                transition={MOTION_PRESS}
                type="button"
                onClick={() => onSelectView({ type: "favourites" })}
                className={navItemClass(activeView.type === "favourites")}
              >
                <Heart
                  className={`w-4 h-4 shrink-0 ${
                    activeView.type === "favourites"
                      ? "text-[#FF83AC] fill-[#FF83AC]"
                      : "text-slate-400"
                  }`}
                />
                <span className="flex-1 text-left truncate">Favourite</span>
              </motion.button>
            </nav>

            {/* Playlists Section with larger 48x48 covers and comfortable row height */}
            <section className="pt-3 border-t border-white/[0.08]">
              <div className="px-2.5 mb-2 flex items-center justify-between">
                <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400/80">
                  Playlists
                </span>
                <button
                  type="button"
                  onClick={() => {
                    setCreatingPlaylist(true);
                    setNewPlaylistName("");
                  }}
                  className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-medium text-slate-300 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer"
                  title="Create new playlist"
                >
                  <Plus className="w-3 h-3" />
                  <span>New</span>
                </button>
              </div>

              {creatingPlaylist && (
                <form onSubmit={handleCreateSubmit} className="px-1 mb-2">
                  <div className="flex items-center gap-1 bg-white/[0.08] border border-white/25 rounded-xl px-2.5 py-1.5">
                    <input
                      type="text"
                      autoFocus
                      value={newPlaylistName}
                      onChange={(e) => setNewPlaylistName(e.target.value)}
                      onKeyDown={(e) => {
                        if (e.key === "Escape") {
                          setCreatingPlaylist(false);
                          setNewPlaylistName("");
                        }
                      }}
                      placeholder="Playlist name..."
                      className="w-full bg-transparent text-xs text-white placeholder-slate-400 focus:outline-none"
                    />
                    <button
                      type="submit"
                      className="text-white hover:opacity-80 p-0.5 cursor-pointer"
                      title="Create"
                    >
                      <Check className="w-3.5 h-3.5" />
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setCreatingPlaylist(false);
                        setNewPlaylistName("");
                      }}
                      className="text-slate-400 hover:text-white p-0.5 cursor-pointer"
                      title="Cancel"
                    >
                      <X className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </form>
              )}

              <div className="space-y-1">
                {playlists.length === 0 && !creatingPlaylist ? (
                  <p className="px-3 py-1.5 text-xs text-slate-500">
                    No playlists yet
                  </p>
                ) : (
                  playlists.map((pl, idx) => {
                    const isActive =
                      activeView.type === "playlist" && activeView.id === pl.id;
                    const coverUrl = getCoverUrl(pl.coverHash);
                    const isDraggingThis =
                      dragState?.group === "sidebar-playlists" &&
                      dragState.fromIndex === idx;
                    const showLineBefore =
                      dragState?.group === "sidebar-playlists" &&
                      dragState.insertIndex === idx &&
                      dragState.fromIndex !== idx &&
                      dragState.fromIndex + 1 !== idx;
                    const showLineAfter =
                      idx === playlists.length - 1 &&
                      dragState?.group === "sidebar-playlists" &&
                      dragState.insertIndex === playlists.length &&
                      dragState.fromIndex !== playlists.length - 1;

                    return (
                      <div
                        key={pl.id}
                        data-drag-group="sidebar-playlists"
                        data-drag-index={idx}
                        className="relative"
                      >
                        {showLineBefore && (
                          <div className="absolute -top-0.5 left-2 right-2 h-0.5 rounded-full bg-white pointer-events-none z-10" />
                        )}
                        <div
                          role="button"
                          tabIndex={0}
                          onClick={() =>
                            onSelectView({ type: "playlist", id: pl.id })
                          }
                          onKeyDown={(e) => {
                            if (e.key === "Enter" || e.key === " ") {
                              e.preventDefault();
                              onSelectView({ type: "playlist", id: pl.id });
                            }
                          }}
                          onPointerDown={
                            playlists.length > 1
                              ? (e) =>
                                  startPointerReorder({
                                    event: e,
                                    group: "sidebar-playlists",
                                    fromIndex: idx,
                                    itemCount: playlists.length,
                                    label: pl.name,
                                    scrollContainer: scrollNavRef.current,
                                    onUpdate: setDragState,
                                    onCommit: (from, insert) => {
                                      const next = reorderByInsertion(
                                        playlists,
                                        from,
                                        insert
                                      );
                                      onReorderPlaylists(next.map((p) => p.id));
                                    },
                                  })
                              : undefined
                          }
                          title={
                            playlists.length > 1
                              ? `${pl.name} (drag to reorder)`
                              : pl.name
                          }
                          className={`group w-full min-h-[60px] flex items-center gap-3 px-2.5 py-1.5 rounded-2xl cursor-pointer transition-colors ${
                            isDraggingThis
                              ? "opacity-40 bg-white/[0.06]"
                              : isActive
                              ? "bg-white/[0.13] text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.2)]"
                              : "text-slate-200 hover:bg-white/[0.07] hover:text-white"
                          }`}
                        >
                          <div className="w-12 h-12 rounded-xl bg-white/[0.06] border border-white/10 overflow-hidden shrink-0 flex items-center justify-center shadow-sm">
                            {coverUrl ? (
                              <img
                                src={coverUrl}
                                alt=""
                                className="w-full h-full object-cover"
                              />
                            ) : (
                              <ListMusic className="w-5 h-5 text-slate-400" />
                            )}
                          </div>
                          <div className="min-w-0 flex-1 text-left">
                            <div className="text-[14px] font-semibold text-white truncate leading-snug">
                              {pl.name}
                            </div>
                            <div className="text-[12px] text-slate-400 truncate leading-snug mt-0.5 tabular-nums">
                              {pl.trackPaths.length}{" "}
                              {pl.trackPaths.length === 1 ? "song" : "songs"}
                            </div>
                          </div>
                          {playlists.length > 1 && (
                            <GripVertical className="w-3.5 h-3.5 text-slate-500 opacity-0 group-hover:opacity-100 shrink-0 transition-opacity" />
                          )}
                        </div>
                        {showLineAfter && (
                          <div className="absolute -bottom-0.5 left-2 right-2 h-0.5 rounded-full bg-white pointer-events-none z-10" />
                        )}
                      </div>
                    );
                  })
                )}
              </div>
            </section>
          </>
        )}
      </div>

      {/* Bottom Utility Stack (Strict Order): Download Folder -> Song Downloader -> Settings */}
      <div
        ref={folderPopoverRef}
        className={`relative border-t border-white/[0.08] shrink-0 ${
          collapsed
            ? "p-2 flex flex-col items-center gap-1.5"
            : "p-2.5 space-y-1"
        }`}
      >
        {renderInlineFolderPopover()}
        {renderPortaledCollapsedFolderPopover()}

        {collapsed ? (
          <>
            <button
              ref={collapsedFolderBtnRef}
              type="button"
              onClick={toggleCollapsedFolderDrawer}
              onMouseEnter={(e) =>
                showRightTooltip(e.currentTarget, "Download Folder")
              }
              onMouseLeave={() => setHoveredTip(null)}
              className={railIconBtnClass(
                folderDrawerOpen || activeView.type === "folder"
              )}
              aria-label="Download Folder"
            >
              <FolderOpen className="w-4 h-4" />
            </button>

            <button
              type="button"
              onClick={() => onSelectView({ type: "downloads" })}
              onMouseEnter={(e) =>
                showRightTooltip(e.currentTarget, "Song Downloader")
              }
              onMouseLeave={() => setHoveredTip(null)}
              className={`relative ${railIconBtnClass(
                activeView.type === "downloads"
              )}`}
              aria-label="Song Downloader"
            >
              <Download className="w-4 h-4" />
              {activeDownloadsCount > 0 && (
                <span className="absolute top-2 right-2 w-2 h-2 rounded-full bg-white animate-pulse" />
              )}
            </button>

            <button
              type="button"
              onClick={onOpenSettings}
              onMouseEnter={(e) =>
                showRightTooltip(
                  e.currentTarget,
                  hasUpdateAvailable ? "Settings (Update available)" : "Settings"
                )
              }
              onMouseLeave={() => setHoveredTip(null)}
              className={`relative ${railIconBtnClass(false)}`}
              aria-label="Settings"
            >
              <Settings className="w-4 h-4" />
              {hasUpdateAvailable && (
                <span className="absolute top-2 right-2 w-2 h-2 rounded-full bg-rose-400 shadow-[0_0_6px_rgba(251,113,133,0.75)]" />
              )}
            </button>
          </>
        ) : (
          <>
            <motion.button
              whileTap={{ scale: 0.985 }}
              transition={MOTION_PRESS}
              type="button"
              onClick={() => setFolderDrawerOpen((v) => !v)}
              className={navItemClass(
                folderDrawerOpen || activeView.type === "folder"
              )}
              title="Browse Download Folder & Music Folders"
            >
              <FolderOpen
                className={`w-4 h-4 shrink-0 ${
                  folderDrawerOpen || activeView.type === "folder"
                    ? "text-white"
                    : "text-slate-400"
                }`}
              />
              <span className="flex-1 text-left truncate">Download Folder</span>
            </motion.button>

            <motion.button
              whileTap={{ scale: 0.985 }}
              transition={MOTION_PRESS}
              type="button"
              onClick={() => onSelectView({ type: "downloads" })}
              className={navItemClass(activeView.type === "downloads")}
            >
              <Download
                className={`w-4 h-4 shrink-0 ${
                  activeView.type === "downloads"
                    ? "text-white"
                    : "text-slate-400"
                }`}
              />
              <span className="flex-1 text-left truncate">Song Downloader</span>
              {activeDownloadsCount > 0 && (
                <span className="w-2 h-2 rounded-full bg-white animate-pulse shrink-0" />
              )}
            </motion.button>

            <motion.button
              whileTap={{ scale: 0.985 }}
              transition={MOTION_PRESS}
              type="button"
              onClick={onOpenSettings}
              className="w-full flex items-center gap-2.5 px-3 py-2 rounded-xl text-[13px] font-medium text-slate-300/90 hover:bg-white/[0.07] hover:text-white transition-colors cursor-pointer"
            >
              <Settings className="w-4 h-4 shrink-0 text-slate-400" />
              <span className="flex-1 text-left truncate">Settings</span>
              {hasUpdateAvailable && (
                <span className="w-2 h-2 rounded-full bg-rose-400 shadow-[0_0_6px_rgba(251,113,133,0.75)] shrink-0" />
              )}
            </motion.button>
          </>
        )}
      </div>

      {/* Portaled Frosted Glass Hover Tooltip (Show covers only / Open library / Rail items) */}
      {createPortal(
        <AnimatePresence>
          {hoveredTip && (
            <motion.div
              key={hoveredTip.label}
              initial={{ opacity: 0, x: -4, scale: 0.95 }}
              animate={{ opacity: 1, x: 0, scale: 1 }}
              exit={{ opacity: 0, x: -2, scale: 0.96, transition: MOTION_LEAVE }}
              transition={MOTION_BOUNCY}
              style={{
                top: hoveredTip.top,
                left: hoveredTip.left,
                transform: "translateY(-50%)",
              }}
              className="pointer-events-none fixed z-[9999] px-2.5 py-1 rounded-full glass-popover text-[11px] font-medium text-white whitespace-nowrap select-none"
            >
              {hoveredTip.label}
            </motion.div>
          )}
        </AnimatePresence>,
        document.body
      )}

      {/* Floating Drag Preview Pill */}
      {dragState && (
        <div
          style={{ left: dragState.x + 14, top: dragState.y + 10 }}
          className="fixed z-50 pointer-events-none px-2.5 py-1 rounded-lg glass-popover text-xs font-medium text-white max-w-[200px] truncate"
        >
          {dragState.label}
        </div>
      )}

      {/* Confirm Remove Folder Modal */}
      {confirmRemoveFolder && (
        <div
          className="fixed inset-0 z-50 bg-black/65 flex items-center justify-center p-4"
          onClick={() => !removingFolder && setConfirmRemoveFolder(null)}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="glass-popover w-full max-w-sm overflow-hidden"
          >
            <div className="p-5 space-y-2">
              <div className="flex items-center gap-2 text-rose-400">
                <FolderMinus className="w-4 h-4 shrink-0" />
                <h3 className="text-sm font-semibold text-white">
                  Remove Displayed Folder
                </h3>
              </div>
              <p className="text-xs text-slate-300 leading-relaxed">
                Remove{" "}
                <strong className="text-white">
                  {confirmRemoveFolder.name}
                </strong>{" "}
                from the library? Your music files on your computer will{" "}
                <strong className="text-white">not</strong> be deleted.
              </p>
            </div>
            <div className="px-5 py-3 bg-white/[0.03] border-t border-white/10 flex items-center justify-end gap-2">
              <button
                type="button"
                disabled={removingFolder}
                onClick={() => setConfirmRemoveFolder(null)}
                className="px-3 py-1.5 rounded-full text-xs text-slate-300 hover:text-white hover:bg-white/[0.08] transition-colors cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={removingFolder}
                onClick={async () => {
                  setRemovingFolder(true);
                  try {
                    await onRemoveMusicFolder(confirmRemoveFolder.fullPath);
                    setConfirmRemoveFolder(null);
                  } finally {
                    setRemovingFolder(false);
                  }
                }}
                className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-full text-xs font-semibold bg-rose-500 hover:bg-rose-400 text-white disabled:opacity-50 transition-colors cursor-pointer"
              >
                <FolderMinus className="w-3.5 h-3.5" />
                <span>{removingFolder ? "Removing..." : "Remove Folder"}</span>
              </button>
            </div>
          </div>
        </div>
      )}
    </motion.aside>
  );
};
