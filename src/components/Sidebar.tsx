import React, { useEffect, useRef, useState } from "react";
import { motion } from "motion/react";
import {
  Check,
  ChevronLeft,
  ChevronRight,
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
  PanelLeftClose,
  PanelLeftOpen,
  Plus,
  Settings,
  X,
} from "lucide-react";

import type { FolderTreeNode, LibraryView, Playlist } from "../types/music";
import { api, getCoverUrl } from "../lib/api";
import { normalizePath } from "../lib/format";
import {
  reorderByInsertion,
  startPointerReorder,
  type DragIndicatorState,
} from "../lib/reorder";

interface SidebarProps {
  collapsed: boolean;
  onToggleCollapse: () => void;
  canGoBack: boolean;
  canGoForward: boolean;
  onGoBack: () => void;
  onGoForward: () => void;
  activeView: LibraryView;
  onSelectView: (view: LibraryView) => void;
  totalTrackCount: number;
  favouritesCount: number;
  downloadedCount: number;
  activeDownloadsCount: number;
  downloadFolder: string | null;
  folderTree: FolderTreeNode[];
  playlists: Playlist[];
  isScanning: boolean;
  onAddMusicFolder: () => void;
  onRemoveMusicFolder: (path: string) => Promise<void>;
  onOpenSettings: () => void;
  onCreatePlaylist: (name: string) => Promise<void>;
  onReorderPlaylists: (orderedIds: number[]) => void;
}

export const Sidebar: React.FC<SidebarProps> = ({
  collapsed,
  onToggleCollapse,
  canGoBack,
  canGoForward,
  onGoBack,
  onGoForward,
  activeView,
  onSelectView,
  totalTrackCount,
  favouritesCount,
  downloadedCount,
  activeDownloadsCount,
  downloadFolder,
  folderTree,
  playlists,
  isScanning,
  onAddMusicFolder,
  onRemoveMusicFolder,
  onOpenSettings,
  onCreatePlaylist,
  onReorderPlaylists,
}) => {
  const scrollNavRef = useRef<HTMLDivElement>(null);
  const folderPopoverRef = useRef<HTMLDivElement>(null);
  const [dragState, setDragState] = useState<DragIndicatorState | null>(null);
  const [creatingPlaylist, setCreatingPlaylist] = useState(false);
  const [newPlaylistName, setNewPlaylistName] = useState("");
  const [folderDrawerOpen, setFolderDrawerOpen] = useState(false);
  const [confirmRemoveFolder, setConfirmRemoveFolder] =
    useState<FolderTreeNode | null>(null);
  const [removingFolder, setRemovingFolder] = useState(false);

  useEffect(() => {
    if (!folderDrawerOpen) return;
    const onMouseDown = (e: MouseEvent) => {
      if (
        folderPopoverRef.current &&
        !folderPopoverRef.current.contains(e.target as Node)
      ) {
        setFolderDrawerOpen(false);
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setFolderDrawerOpen(false);
    };
    window.addEventListener("mousedown", onMouseDown);
    window.addEventListener("keydown", onKeyDown);
    return () => {
      window.removeEventListener("mousedown", onMouseDown);
      window.removeEventListener("keydown", onKeyDown);
    };
  }, [folderDrawerOpen]);

  const handleCreateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = newPlaylistName.trim();
    if (!trimmed) return;
    await onCreatePlaylist(trimmed);
    setNewPlaylistName("");
    setCreatingPlaylist(false);
  };

  const navItemClass = (active: boolean) =>
    `w-full flex items-center gap-2.5 px-3 py-2 rounded-xl text-[13px] transition-all duration-150 cursor-pointer ${
      active
        ? "bg-[var(--app-accent-soft)] text-[var(--app-accent)] font-semibold shadow-[inset_0_1px_0_rgba(255,255,255,0.14)]"
        : "text-slate-300 hover:bg-white/[0.07] hover:text-slate-100 font-medium"
    }`;

  const renderFolderPopover = () => {
    if (!folderDrawerOpen) return null;
    return (
      <motion.div
        initial={{ opacity: 0, y: 8, scale: 0.96 }}
        animate={{ opacity: 1, y: 0, scale: 1 }}
        transition={{ type: "spring", stiffness: 420, damping: 32 }}
        className={`liquid-glass-popover absolute z-50 w-64 p-2 text-xs text-slate-200 ${
          collapsed ? "left-14 bottom-2" : "left-2.5 right-2.5 bottom-full mb-2 w-auto"
        }`}
      >
        <div className="px-2 py-1.5 flex items-center justify-between border-b border-white/10 mb-1.5">
          <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            Folders
          </span>
          <button
            type="button"
            onClick={() => setFolderDrawerOpen(false)}
            className="p-0.5 rounded text-slate-500 hover:text-slate-200 cursor-pointer"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>

        {/* Download Folder Quick Action */}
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
                  ? "bg-[var(--app-accent-soft)] text-[var(--app-accent)] font-medium"
                  : "hover:bg-white/[0.07] text-slate-200"
              }`}
              title={downloadFolder}
            >
              <FolderOpen className="w-3.5 h-3.5 text-[var(--app-accent)] shrink-0" />
              <span className="truncate flex-1">Download Folder</span>
              <span className="text-[11px] text-slate-500 tabular-nums">
                {downloadedCount}
              </span>
            </button>
            <button
              type="button"
              onClick={() => {
                api.openFolderInExplorer(downloadFolder).catch(console.error);
              }}
              className="p-1.5 rounded-lg text-slate-400 hover:text-slate-100 hover:bg-white/[0.08] transition-colors cursor-pointer shrink-0"
              title="Open Download Folder in Explorer"
            >
              <ExternalLink className="w-3.5 h-3.5" />
            </button>
          </div>
        )}

        {/* Added Library Folders */}
        {folderTree.length > 0 && (
          <div className="max-h-40 overflow-y-auto space-y-0.5 py-1 border-t border-white/10">
            {folderTree.map((node) => {
              const isActive =
                activeView.type === "folder" &&
                normalizePath(activeView.path) === normalizePath(node.fullPath);
              return (
                <div
                  key={node.fullPath}
                  className="group flex items-center gap-1"
                >
                  <button
                    type="button"
                    onClick={() => {
                      onSelectView({ type: "folder", path: node.fullPath });
                      setFolderDrawerOpen(false);
                    }}
                    className={`flex-1 min-w-0 flex items-center gap-2 px-2 py-1.5 rounded-lg text-left transition-colors cursor-pointer ${
                      isActive
                        ? "bg-[var(--app-accent-soft)] text-[var(--app-accent)] font-medium"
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
            className="w-full flex items-center justify-center gap-1.5 px-2.5 py-1.5 rounded-full text-xs font-medium bg-white/[0.07] hover:bg-white/[0.12] text-slate-100 border border-white/10 transition-colors disabled:opacity-50 cursor-pointer"
          >
            <FolderPlus className="w-3.5 h-3.5 text-[var(--app-accent)]" />
            <span>{isScanning ? "Scanning..." : "Add Music Folder"}</span>
          </button>
        </div>
      </motion.div>
    );
  };

  /* Minimized Slim Icon Rail */
  if (collapsed) {
    return (
      <aside className="relative w-14 shrink-0 h-full liquid-glass-panel border-r flex flex-col items-center select-none transition-all duration-200">
        {/* Top Expand Toggle */}
        <div className="h-14 w-full flex items-center justify-center border-b border-white/10 shrink-0">
          <motion.button
            whileHover={{ scale: 1.06 }}
            whileTap={{ scale: 0.94 }}
            type="button"
            onClick={onToggleCollapse}
            className="p-2 rounded-full liquid-glass-pill text-slate-300 hover:text-white transition-colors cursor-pointer"
            title="Expand sidebar"
          >
            <PanelLeftOpen className="w-4 h-4" />
          </motion.button>
        </div>

        {/* Primary Icon Nav: Home -> All Songs -> Favourite -> Playlist */}
        <div className="flex-1 w-full overflow-y-auto py-3 flex flex-col items-center gap-1.5 px-1.5">
          <motion.button
            whileHover={{ scale: 1.06 }}
            whileTap={{ scale: 0.94 }}
            type="button"
            onClick={() => onSelectView({ type: "home" })}
            className={`w-10 h-10 rounded-xl flex items-center justify-center transition-colors cursor-pointer ${
              activeView.type === "home"
                ? "bg-[var(--app-accent-soft)] text-[var(--app-accent)]"
                : "text-slate-400 hover:bg-white/[0.07] hover:text-slate-100"
            }`}
            title="Home"
          >
            <Home className="w-4 h-4" />
          </motion.button>

          <motion.button
            whileHover={{ scale: 1.06 }}
            whileTap={{ scale: 0.94 }}
            type="button"
            onClick={() => onSelectView({ type: "all" })}
            className={`w-10 h-10 rounded-xl flex items-center justify-center transition-colors cursor-pointer ${
              activeView.type === "all"
                ? "bg-[var(--app-accent-soft)] text-[var(--app-accent)]"
                : "text-slate-400 hover:bg-white/[0.07] hover:text-slate-100"
            }`}
            title={`All Songs (${totalTrackCount})`}
          >
            <Library className="w-4 h-4" />
          </motion.button>

          <motion.button
            whileHover={{ scale: 1.06 }}
            whileTap={{ scale: 0.94 }}
            type="button"
            onClick={() => onSelectView({ type: "favourites" })}
            className={`w-10 h-10 rounded-xl flex items-center justify-center transition-colors cursor-pointer ${
              activeView.type === "favourites"
                ? "bg-[var(--app-accent-soft)] text-[var(--app-accent)]"
                : "text-slate-400 hover:bg-white/[0.07] hover:text-slate-100"
            }`}
            title={`Favourite (${favouritesCount})`}
          >
            <Heart
              className={`w-4 h-4 ${
                activeView.type === "favourites" ? "fill-current/25" : ""
              }`}
            />
          </motion.button>

          {playlists.length > 0 && (
            <>
              <div className="w-6 border-t border-white/10 my-1" />
              {playlists.map((pl) => {
                const isActive =
                  activeView.type === "playlist" && activeView.id === pl.id;
                const coverUrl = getCoverUrl(pl.coverHash);
                return (
                  <motion.button
                    key={pl.id}
                    whileHover={{ scale: 1.06 }}
                    whileTap={{ scale: 0.94 }}
                    type="button"
                    onClick={() => onSelectView({ type: "playlist", id: pl.id })}
                    className={`w-10 h-10 rounded-xl flex items-center justify-center transition-colors cursor-pointer ${
                      isActive
                        ? "bg-[var(--app-accent-soft)] text-[var(--app-accent)] ring-1 ring-[var(--app-accent)]/40"
                        : "text-slate-400 hover:bg-white/[0.07] hover:text-slate-100"
                    }`}
                    title={`${pl.name} (${pl.trackPaths.length})`}
                  >
                    {coverUrl ? (
                      <img
                        src={coverUrl}
                        alt={pl.name}
                        className="w-6 h-6 rounded-md object-cover"
                      />
                    ) : (
                      <ListMusic className="w-4 h-4" />
                    )}
                  </motion.button>
                );
              })}
            </>
          )}
        </div>

        {/* Bottom Utility Stack: Download Folder -> Song Downloader -> Settings */}
        <div
          ref={folderPopoverRef}
          className="relative w-full p-2 border-t border-white/10 flex flex-col items-center gap-1.5 shrink-0"
        >
          {renderFolderPopover()}

          <button
            type="button"
            onClick={() => setFolderDrawerOpen((v) => !v)}
            className={`w-10 h-10 rounded-xl flex items-center justify-center transition-colors cursor-pointer ${
              folderDrawerOpen || activeView.type === "folder"
                ? "bg-[var(--app-accent-soft)] text-[var(--app-accent)]"
                : "text-slate-400 hover:bg-white/[0.07] hover:text-slate-100"
            }`}
            title="Download Folder & Library Folders"
          >
            <FolderOpen className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={() => onSelectView({ type: "downloads" })}
            className={`relative w-10 h-10 rounded-xl flex items-center justify-center transition-colors cursor-pointer ${
              activeView.type === "downloads"
                ? "bg-[var(--app-accent-soft)] text-[var(--app-accent)]"
                : "text-slate-400 hover:bg-white/[0.07] hover:text-slate-100"
            }`}
            title={`Song Downloader (${downloadedCount})`}
          >
            <Download className="w-4 h-4" />
            {activeDownloadsCount > 0 && (
              <span className="absolute top-1.5 right-1.5 w-2 h-2 rounded-full bg-[var(--app-accent)] animate-pulse" />
            )}
          </button>

          <button
            type="button"
            onClick={onOpenSettings}
            className="w-10 h-10 rounded-xl flex items-center justify-center text-slate-400 hover:bg-white/[0.07] hover:text-slate-100 transition-colors cursor-pointer"
            title="Settings"
          >
            <Settings className="w-4 h-4" />
          </button>
        </div>
      </aside>
    );
  }

  /* Expanded Full Sidebar */
  return (
    <aside className="relative w-60 shrink-0 h-full liquid-glass-panel border-r flex flex-col select-none transition-all duration-200">
      {/* Top Bar: Frosted Back / Forward Pill (< | >) + Collapse Toggle (No Brand Header) */}
      <div className="h-14 px-3.5 flex items-center justify-between gap-2 border-b border-white/10 shrink-0">
        <div className="inline-flex items-center rounded-full liquid-glass-pill p-0.5">
          <motion.button
            whileTap={canGoBack ? { scale: 0.9 } : undefined}
            type="button"
            disabled={!canGoBack}
            onClick={onGoBack}
            className="h-7 w-8 rounded-full flex items-center justify-center text-slate-200 hover:bg-white/[0.1] disabled:text-slate-600 disabled:hover:bg-transparent transition-colors cursor-pointer disabled:cursor-default"
            title="Back"
            aria-label="Go back"
          >
            <ChevronLeft className="w-4 h-4" />
          </motion.button>
          <span className="w-px h-4 bg-white/15 shrink-0" />
          <motion.button
            whileTap={canGoForward ? { scale: 0.9 } : undefined}
            type="button"
            disabled={!canGoForward}
            onClick={onGoForward}
            className="h-7 w-8 rounded-full flex items-center justify-center text-slate-200 hover:bg-white/[0.1] disabled:text-slate-600 disabled:hover:bg-transparent transition-colors cursor-pointer disabled:cursor-default"
            title="Forward"
            aria-label="Go forward"
          >
            <ChevronRight className="w-4 h-4" />
          </motion.button>
        </div>

        <motion.button
          whileHover={{ scale: 1.06 }}
          whileTap={{ scale: 0.94 }}
          type="button"
          onClick={onToggleCollapse}
          className="p-1.5 rounded-full text-slate-400 hover:text-slate-100 hover:bg-white/[0.08] transition-colors cursor-pointer shrink-0"
          title="Minimize sidebar"
        >
          <PanelLeftClose className="w-4 h-4" />
        </motion.button>
      </div>

      {/* Scrollable Primary Nav: Home -> All Songs -> Favourite -> Playlist */}
      <div
        ref={scrollNavRef}
        className="flex-1 overflow-y-auto px-2.5 py-3 space-y-5"
      >
        <nav className="space-y-1">
          <motion.button
            whileTap={{ scale: 0.985 }}
            type="button"
            onClick={() => onSelectView({ type: "home" })}
            className={navItemClass(activeView.type === "home")}
          >
            <Home
              className={`w-4 h-4 shrink-0 ${
                activeView.type === "home"
                  ? "text-[var(--app-accent)]"
                  : "text-slate-400"
              }`}
            />
            <span className="flex-1 text-left truncate">Home</span>
          </motion.button>

          <motion.button
            whileTap={{ scale: 0.985 }}
            type="button"
            onClick={() => onSelectView({ type: "all" })}
            className={navItemClass(activeView.type === "all")}
          >
            <Library
              className={`w-4 h-4 shrink-0 ${
                activeView.type === "all"
                  ? "text-[var(--app-accent)]"
                  : "text-slate-400"
              }`}
            />
            <span className="flex-1 text-left truncate">All Songs</span>
            <span className="text-[11px] text-slate-500 tabular-nums">
              {totalTrackCount}
            </span>
          </motion.button>

          <motion.button
            whileTap={{ scale: 0.985 }}
            type="button"
            onClick={() => onSelectView({ type: "favourites" })}
            className={navItemClass(activeView.type === "favourites")}
          >
            <Heart
              className={`w-4 h-4 shrink-0 ${
                activeView.type === "favourites"
                  ? "text-[var(--app-accent)] fill-current/25"
                  : "text-slate-400"
              }`}
            />
            <span className="flex-1 text-left truncate">Favourite</span>
            <span className="text-[11px] text-slate-500 tabular-nums">
              {favouritesCount}
            </span>
          </motion.button>
        </nav>

        {/* Playlist Section (with clean playlist rows underneath) */}
        <section className="pt-2 border-t border-white/10">
          <div className="px-2.5 mb-2 flex items-center justify-between">
            <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
              Playlist
            </span>
            <button
              type="button"
              onClick={() => {
                setCreatingPlaylist(true);
                setNewPlaylistName("");
              }}
              className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-medium text-[var(--app-accent)] hover:bg-white/[0.08] transition-colors cursor-pointer"
              title="Create new playlist"
            >
              <Plus className="w-3 h-3" />
              <span>New</span>
            </button>
          </div>

          {creatingPlaylist && (
            <form onSubmit={handleCreateSubmit} className="px-1 mb-2">
              <div className="flex items-center gap-1 bg-white/[0.06] border border-[var(--app-accent)]/60 rounded-xl px-2.5 py-1.5">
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
                  className="w-full bg-transparent text-xs text-slate-100 placeholder-slate-500 focus:outline-none"
                />
                <button
                  type="submit"
                  className="text-[var(--app-accent)] hover:opacity-80 p-0.5 cursor-pointer"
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
                  className="text-slate-500 hover:text-slate-300 p-0.5 cursor-pointer"
                  title="Cancel"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </div>
            </form>
          )}

          <div className="space-y-0.5">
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
                      <div className="absolute -top-0.5 left-2 right-2 h-0.5 rounded-full bg-[var(--app-accent)] pointer-events-none z-10" />
                    )}
                    <div
                      role="button"
                      tabIndex={0}
                      onClick={() => onSelectView({ type: "playlist", id: pl.id })}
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
                      className={`group w-full flex items-center gap-2.5 px-3 py-1.5 rounded-xl text-[13px] cursor-pointer transition-colors ${
                        isDraggingThis
                          ? "opacity-40 bg-white/[0.06]"
                          : isActive
                          ? "bg-[var(--app-accent-soft)] text-[var(--app-accent)] font-semibold"
                          : "text-slate-300 hover:bg-white/[0.07] hover:text-slate-100"
                      }`}
                    >
                      {coverUrl ? (
                        <img
                          src={coverUrl}
                          alt=""
                          className="w-5 h-5 rounded-md object-cover shrink-0 border border-white/10"
                        />
                      ) : (
                        <ListMusic
                          className={`w-4 h-4 shrink-0 ${
                            isActive
                              ? "text-[var(--app-accent)]"
                              : "text-slate-400"
                          }`}
                        />
                      )}
                      <span className="truncate flex-1 text-left">{pl.name}</span>
                      {playlists.length > 1 && (
                        <GripVertical className="w-3 h-3 text-slate-600 opacity-0 group-hover:opacity-100 shrink-0 transition-opacity" />
                      )}
                      <span className="text-[11px] text-slate-500 tabular-nums">
                        {pl.trackPaths.length}
                      </span>
                    </div>
                    {showLineAfter && (
                      <div className="absolute -bottom-0.5 left-2 right-2 h-0.5 rounded-full bg-[var(--app-accent)] pointer-events-none z-10" />
                    )}
                  </div>
                );
              })
            )}
          </div>
        </section>
      </div>

      {/* Bottom Utility Stack (Strict Order): Download Folder -> Song Downloader -> Settings */}
      <div
        ref={folderPopoverRef}
        className="relative p-2.5 border-t border-white/10 space-y-1 shrink-0"
      >
        {renderFolderPopover()}

        <motion.button
          whileTap={{ scale: 0.985 }}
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
                ? "text-[var(--app-accent)]"
                : "text-slate-400"
            }`}
          />
          <span className="flex-1 text-left truncate">Download Folder</span>
          {folderTree.length > 0 && (
            <span className="text-[11px] text-slate-500 tabular-nums">
              {folderTree.length}
            </span>
          )}
        </motion.button>

        <motion.button
          whileTap={{ scale: 0.985 }}
          type="button"
          onClick={() => onSelectView({ type: "downloads" })}
          className={navItemClass(activeView.type === "downloads")}
        >
          <Download
            className={`w-4 h-4 shrink-0 ${
              activeView.type === "downloads"
                ? "text-[var(--app-accent)]"
                : "text-slate-400"
            }`}
          />
          <span className="flex-1 text-left truncate">Song Downloader</span>
          {activeDownloadsCount > 0 ? (
            <span className="px-1.5 py-0.5 rounded-full text-[10px] font-semibold bg-[var(--app-accent-soft)] text-[var(--app-accent)] animate-pulse tabular-nums">
              {activeDownloadsCount}
            </span>
          ) : (
            <span className="text-[11px] text-slate-500 tabular-nums">
              {downloadedCount}
            </span>
          )}
        </motion.button>

        <motion.button
          whileTap={{ scale: 0.985 }}
          type="button"
          onClick={onOpenSettings}
          className="w-full flex items-center gap-2.5 px-3 py-2 rounded-xl text-[13px] font-medium text-slate-300 hover:bg-white/[0.07] hover:text-slate-100 transition-colors cursor-pointer"
        >
          <Settings className="w-4 h-4 shrink-0 text-slate-400" />
          <span className="flex-1 text-left truncate">Settings</span>
        </motion.button>
      </div>

      {/* Floating Drag Preview Pill */}
      {dragState && (
        <div
          style={{ left: dragState.x + 14, top: dragState.y + 10 }}
          className="fixed z-50 pointer-events-none px-2.5 py-1 rounded-lg liquid-glass-popover text-xs font-medium text-[var(--app-accent)] max-w-[200px] truncate"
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
            className="liquid-glass-popover w-full max-w-sm overflow-hidden"
          >
            <div className="p-5 space-y-2">
              <div className="flex items-center gap-2 text-rose-400">
                <FolderMinus className="w-4 h-4 shrink-0" />
                <h3 className="text-sm font-semibold text-slate-100">
                  Remove Displayed Folder
                </h3>
              </div>
              <p className="text-xs text-slate-400 leading-relaxed">
                Remove{" "}
                <strong className="text-slate-200">
                  {confirmRemoveFolder.name}
                </strong>{" "}
                from the library? Your music files on your computer will{" "}
                <strong className="text-slate-200">not</strong> be deleted.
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
                className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-full text-xs font-semibold bg-rose-500 hover:bg-rose-400 text-slate-950 disabled:opacity-50 transition-colors cursor-pointer"
              >
                <FolderMinus className="w-3.5 h-3.5" />
                <span>{removingFolder ? "Removing..." : "Remove Folder"}</span>
              </button>
            </div>
          </div>
        </div>
      )}
    </aside>
  );
};
