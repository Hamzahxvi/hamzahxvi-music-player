import React, { useEffect, useRef, useState } from "react";
import {
  Check,
  ChevronDown,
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
  RefreshCw,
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
  activeView: LibraryView;
  onSelectView: (view: LibraryView) => void;
  totalTrackCount: number;
  favouritesCount: number;
  downloadedCount: number;
  activeDownloadsCount: number;
  folderTree: FolderTreeNode[];
  playlists: Playlist[];
  isScanning: boolean;
  onAddMusicFolder: () => void;
  onRemoveMusicFolder: (path: string) => Promise<void>;
  onOpenSync: () => void;
  onCreatePlaylist: (name: string) => Promise<void>;
  onReorderFolders: (orderedPaths: string[]) => void;
  onReorderPlaylists: (orderedIds: number[]) => void;
}

export const Sidebar: React.FC<SidebarProps> = ({
  collapsed,
  onToggleCollapse,
  activeView,
  onSelectView,
  totalTrackCount,
  favouritesCount,
  downloadedCount,
  activeDownloadsCount,
  folderTree,
  playlists,
  isScanning,
  onAddMusicFolder,
  onRemoveMusicFolder,
  onOpenSync,
  onCreatePlaylist,
  onReorderFolders,
  onReorderPlaylists,
}) => {
  const scrollNavRef = useRef<HTMLDivElement>(null);
  const [foldersSectionOpen, setFoldersSectionOpen] = useState(true);
  const [expandedFolders, setExpandedFolders] = useState<Set<string>>(new Set());
  const [dragState, setDragState] = useState<DragIndicatorState | null>(null);

  const [creatingPlaylist, setCreatingPlaylist] = useState(false);
  const [newPlaylistName, setNewPlaylistName] = useState("");
  const [folderMenu, setFolderMenu] = useState<{
    x: number;
    y: number;
    node: FolderTreeNode;
  } | null>(null);
  const [confirmRemoveFolder, setConfirmRemoveFolder] = useState<FolderTreeNode | null>(null);
  const [removingFolder, setRemovingFolder] = useState(false);

  useEffect(() => {
    if (!folderMenu) return;
    const close = () => setFolderMenu(null);
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") setFolderMenu(null);
    };
    window.addEventListener("mousedown", close);
    window.addEventListener("keydown", onKey);
    return () => {
      window.removeEventListener("mousedown", close);
      window.removeEventListener("keydown", onKey);
    };
  }, [folderMenu]);

  const toggleExpandFolder = (fullPath: string) => {
    const key = normalizePath(fullPath);
    setExpandedFolders((prev) => {
      const next = new Set(prev);
      if (next.has(key)) next.delete(key);
      else next.add(key);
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

  const renderFolderNode = (node: FolderTreeNode, depth: number, rootIndex?: number) => {
    const normKey = normalizePath(node.fullPath);
    const isExpanded = expandedFolders.has(normKey);
    const isActive =
      activeView.type === "folder" && normalizePath(activeView.path) === normKey;
    const hasChildren = node.children.length > 0;

    const isDraggingThis =
      node.isRoot &&
      dragState?.group === "sidebar-folders" &&
      dragState.fromIndex === rootIndex;
    const showLineBefore =
      node.isRoot &&
      dragState?.group === "sidebar-folders" &&
      dragState.insertIndex === rootIndex &&
      dragState.fromIndex !== rootIndex &&
      dragState.fromIndex + 1 !== rootIndex;
    const showLineAfter =
      node.isRoot &&
      rootIndex === folderTree.length - 1 &&
      dragState?.group === "sidebar-folders" &&
      dragState.insertIndex === folderTree.length &&
      dragState.fromIndex !== folderTree.length - 1;

    return (
      <div
        key={node.fullPath}
        data-drag-group={node.isRoot ? "sidebar-folders" : undefined}
        data-drag-index={node.isRoot ? rootIndex : undefined}
        className="relative"
      >
        {showLineBefore && (
          <div className="absolute -top-0.5 left-2 right-2 h-0.5 rounded-full bg-teal-400 pointer-events-none z-10" />
        )}

        <div
          onPointerDown={
            node.isRoot && rootIndex !== undefined && folderTree.length > 1
              ? (e) =>
                  startPointerReorder({
                    event: e,
                    group: "sidebar-folders",
                    fromIndex: rootIndex,
                    itemCount: folderTree.length,
                    label: node.name,
                    scrollContainer: scrollNavRef.current,
                    onUpdate: setDragState,
                    onCommit: (from, insert) => {
                      const next = reorderByInsertion(folderTree, from, insert);
                      onReorderFolders(next.map((f) => f.fullPath));
                    },
                  })
              : undefined
          }
          className={`group flex items-center gap-1.5 pr-2 py-1.5 rounded-md text-xs transition-colors cursor-pointer ${
            isDraggingThis
              ? "opacity-40 bg-slate-800/70"
              : isActive
              ? "bg-teal-500/15 text-teal-300 font-medium"
              : "text-slate-300 hover:bg-slate-800/70 hover:text-slate-100"
          }`}
          style={{ paddingLeft: `${8 + depth * 14}px` }}
          onClick={() => onSelectView({ type: "folder", path: node.fullPath })}
          onContextMenu={(e) => {
            e.preventDefault();
            e.stopPropagation();
            setFolderMenu({ x: e.clientX, y: e.clientY, node });
          }}
          title={node.isRoot ? `${node.fullPath} (right-click to remove · drag to reorder)` : node.fullPath}
        >
          <button
            type="button"
            className={`p-0.5 rounded hover:bg-slate-700/60 text-slate-500 hover:text-slate-200 ${
              hasChildren ? "visible" : "invisible"
            }`}
            onClick={(e) => {
              e.stopPropagation();
              toggleExpandFolder(node.fullPath);
            }}
            aria-label={isExpanded ? "Collapse folder" : "Expand folder"}
          >
            {isExpanded ? (
              <ChevronDown className="w-3.5 h-3.5" />
            ) : (
              <ChevronRight className="w-3.5 h-3.5" />
            )}
          </button>

          {isActive || isExpanded ? (
            <FolderOpen
              className={`w-3.5 h-3.5 shrink-0 ${
                isActive ? "text-teal-400" : "text-slate-400"
              }`}
            />
          ) : (
            <Folder className="w-3.5 h-3.5 shrink-0 text-slate-400" />
          )}

          <span className="truncate flex-1">{node.name}</span>

          {node.isRoot && (
            <button
              type="button"
              onPointerDown={(e) => e.stopPropagation()}
              onClick={(e) => {
                e.stopPropagation();
                setConfirmRemoveFolder(node);
              }}
              className="p-0.5 rounded text-slate-500 hover:text-rose-400 hover:bg-rose-500/10 opacity-0 group-hover:opacity-100 shrink-0 transition-opacity cursor-pointer"
              title={`Remove "${node.name}" from sidebar`}
            >
              <X className="w-3 h-3" />
            </button>
          )}

          {node.isRoot && folderTree.length > 1 && (
            <GripVertical className="w-3 h-3 text-slate-600 opacity-0 group-hover:opacity-100 shrink-0 transition-opacity" />
          )}

          <span className="text-[11px] text-slate-500 tabular-nums">
            {node.trackCount}
          </span>
        </div>

        {hasChildren && isExpanded && (
          <div>{node.children.map((child) => renderFolderNode(child, depth + 1))}</div>
        )}

        {showLineAfter && (
          <div className="absolute -bottom-0.5 left-2 right-2 h-0.5 rounded-full bg-teal-400 pointer-events-none z-10" />
        )}
      </div>
    );
  };

  /* Minimized Slim Icon Rail */
  if (collapsed) {
    return (
      <aside className="w-14 shrink-0 h-full bg-slate-900/75 border-r border-slate-800/80 flex flex-col items-center select-none transition-all duration-150">
        {/* Top Expand Toggle */}
        <div className="h-14 w-full flex items-center justify-center border-b border-slate-800/70 shrink-0">
          <button
            type="button"
            onClick={onToggleCollapse}
            className="p-2 rounded-md text-slate-400 hover:text-teal-300 hover:bg-slate-800/80 transition-colors cursor-pointer"
            title="Expand sidebar"
          >
            <PanelLeftOpen className="w-4 h-4" />
          </button>
        </div>

        {/* Icon Nav */}
        <div className="flex-1 w-full overflow-y-auto py-3 flex flex-col items-center gap-1.5 px-1.5">
          <button
            type="button"
            onClick={() => onSelectView({ type: "home" })}
            className={`w-10 h-10 rounded-md flex items-center justify-center transition-colors cursor-pointer ${
              activeView.type === "home"
                ? "bg-teal-500/15 text-teal-300"
                : "text-slate-400 hover:bg-slate-800/70 hover:text-slate-100"
            }`}
            title="Home"
          >
            <Home className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={() => onSelectView({ type: "all" })}
            className={`w-10 h-10 rounded-md flex items-center justify-center transition-colors cursor-pointer ${
              activeView.type === "all"
                ? "bg-teal-500/15 text-teal-300"
                : "text-slate-400 hover:bg-slate-800/70 hover:text-slate-100"
            }`}
            title={`All Tracks (${totalTrackCount})`}
          >
            <Library className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={() => onSelectView({ type: "favourites" })}
            className={`w-10 h-10 rounded-md flex items-center justify-center transition-colors cursor-pointer ${
              activeView.type === "favourites"
                ? "bg-teal-500/15 text-teal-300"
                : "text-slate-400 hover:bg-slate-800/70 hover:text-slate-100"
            }`}
            title={`Favourites (${favouritesCount})`}
          >
            <Heart
              className={`w-4 h-4 ${
                activeView.type === "favourites" ? "fill-teal-400/20" : ""
              }`}
            />
          </button>

          {folderTree.length > 0 && (
            <>
              <div className="w-6 border-t border-slate-800 my-1" />
              {folderTree.map((root) => {
                const isActive =
                  activeView.type === "folder" &&
                  normalizePath(activeView.path) === normalizePath(root.fullPath);
                return (
                  <button
                    key={root.fullPath}
                    type="button"
                    onClick={() =>
                      onSelectView({ type: "folder", path: root.fullPath })
                    }
                    className={`w-10 h-10 rounded-md flex items-center justify-center transition-colors cursor-pointer ${
                      isActive
                        ? "bg-teal-500/15 text-teal-300"
                        : "text-slate-400 hover:bg-slate-800/70 hover:text-slate-100"
                    }`}
                    title={`${root.name} (${root.trackCount})`}
                  >
                    <Folder className="w-4 h-4" />
                  </button>
                );
              })}
            </>
          )}

          {playlists.length > 0 && (
            <>
              <div className="w-6 border-t border-slate-800 my-1" />
              {playlists.map((pl) => {
                const isActive =
                  activeView.type === "playlist" && activeView.id === pl.id;
                const coverUrl = getCoverUrl(pl.coverHash);
                return (
                  <button
                    key={pl.id}
                    type="button"
                    onClick={() => onSelectView({ type: "playlist", id: pl.id })}
                    className={`w-10 h-10 rounded-md flex items-center justify-center transition-colors cursor-pointer ${
                      isActive
                        ? "bg-teal-500/15 text-teal-300 ring-1 ring-teal-500/40"
                        : "text-slate-400 hover:bg-slate-800/70 hover:text-slate-100"
                    }`}
                    title={`${pl.name} (${pl.trackPaths.length})`}
                  >
                    {coverUrl ? (
                      <img
                        src={coverUrl}
                        alt={pl.name}
                        className="w-6 h-6 rounded object-cover"
                      />
                    ) : (
                      <ListMusic className="w-4 h-4" />
                    )}
                  </button>
                );
              })}
            </>
          )}
        </div>

        {/* Bottom Actions: MP3 Downloader + Sync + Add Folder */}
        <div className="w-full p-2 border-t border-slate-800/80 flex flex-col items-center gap-1.5 shrink-0">
          <button
            type="button"
            onClick={() => onSelectView({ type: "downloads" })}
            className={`relative w-10 h-10 rounded-md flex items-center justify-center transition-colors cursor-pointer ${
              activeView.type === "downloads"
                ? "bg-teal-500/15 text-teal-300"
                : "text-slate-400 hover:bg-slate-800/70 hover:text-slate-100"
            }`}
            title={`Song Downloader (${downloadedCount})`}
          >
            <Download className="w-4 h-4" />
            {activeDownloadsCount > 0 && (
              <span className="absolute top-1.5 right-1.5 w-2 h-2 rounded-full bg-teal-400 animate-pulse" />
            )}
          </button>

          <button
            type="button"
            onClick={onOpenSync}
            className="w-10 h-10 rounded-md flex items-center justify-center text-slate-400 hover:bg-slate-800/70 hover:text-slate-100 transition-colors cursor-pointer"
            title="Sync with another device"
          >
            <RefreshCw className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={onAddMusicFolder}
            disabled={isScanning}
            className="w-10 h-10 rounded-md flex items-center justify-center bg-slate-800/90 hover:bg-slate-800 text-teal-400 border border-slate-700/80 hover:border-teal-500/50 transition-colors disabled:opacity-50 cursor-pointer"
            title="Add Music Folder"
          >
            <FolderPlus className="w-4 h-4" />
          </button>
        </div>
      </aside>
    );
  }

  /* Expanded Full Sidebar */
  return (
    <aside className="w-60 shrink-0 h-full bg-slate-900/75 border-r border-slate-800/80 flex flex-col select-none transition-all duration-150">
      {/* Brand header + Minimize Toggle */}
      <div className="h-14 px-4 flex items-center justify-between gap-2 border-b border-slate-800/70 shrink-0">
        <div className="flex items-center gap-2.5 min-w-0">
          <img
            src="/logo.png"
            alt="hamzahxvi music player"
            draggable={false}
            className="w-8 h-8 rounded-lg object-cover border border-slate-700/80 shrink-0"
          />
          <div className="leading-tight min-w-0">
            <h1 className="font-editorial text-[15px] font-semibold tracking-tight text-slate-100 truncate">
              hamzahxvi
            </h1>
            <p className="text-[10px] uppercase tracking-widest text-slate-500 font-medium">
              music player
            </p>
          </div>
        </div>

        <button
          type="button"
          onClick={onToggleCollapse}
          className="p-1.5 rounded-md text-slate-500 hover:text-slate-200 hover:bg-slate-800/80 transition-colors cursor-pointer shrink-0"
          title="Minimize sidebar"
        >
          <PanelLeftClose className="w-4 h-4" />
        </button>
      </div>

      {/* Scrollable nav content */}
      <div ref={scrollNavRef} className="flex-1 overflow-y-auto px-2.5 py-3 space-y-5">
        {/* Library Section */}
        <section>
          <div className="px-2 mb-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
            Library
          </div>
          <nav className="space-y-0.5">
            <button
              type="button"
              onClick={() => onSelectView({ type: "home" })}
              className={`w-full flex items-center gap-2.5 px-2.5 py-1.5 rounded-md text-[13px] transition-colors cursor-pointer ${
                activeView.type === "home"
                  ? "bg-teal-500/15 text-teal-300 font-medium"
                  : "text-slate-300 hover:bg-slate-800/70 hover:text-slate-100"
              }`}
            >
              <Home
                className={`w-4 h-4 shrink-0 ${
                  activeView.type === "home" ? "text-teal-400" : "text-slate-400"
                }`}
              />
              <span className="flex-1 text-left truncate">Home</span>
            </button>

            <button
              type="button"
              onClick={() => onSelectView({ type: "all" })}
              className={`w-full flex items-center gap-2.5 px-2.5 py-1.5 rounded-md text-[13px] transition-colors cursor-pointer ${
                activeView.type === "all"
                  ? "bg-teal-500/15 text-teal-300 font-medium"
                  : "text-slate-300 hover:bg-slate-800/70 hover:text-slate-100"
              }`}
            >
              <Library
                className={`w-4 h-4 shrink-0 ${
                  activeView.type === "all" ? "text-teal-400" : "text-slate-400"
                }`}
              />
              <span className="flex-1 text-left truncate">All Tracks</span>
              <span className="text-[11px] text-slate-500 tabular-nums">
                {totalTrackCount}
              </span>
            </button>

            <button
              type="button"
              onClick={() => onSelectView({ type: "favourites" })}
              className={`w-full flex items-center gap-2.5 px-2.5 py-1.5 rounded-md text-[13px] transition-colors cursor-pointer ${
                activeView.type === "favourites"
                  ? "bg-teal-500/15 text-teal-300 font-medium"
                  : "text-slate-300 hover:bg-slate-800/70 hover:text-slate-100"
              }`}
            >
              <Heart
                className={`w-4 h-4 shrink-0 ${
                  activeView.type === "favourites"
                    ? "text-teal-400 fill-teal-400/20"
                    : "text-slate-400"
                }`}
              />
              <span className="flex-1 text-left truncate">Favourites</span>
              <span className="text-[11px] text-slate-500 tabular-nums">
                {favouritesCount}
              </span>
            </button>
          </nav>
        </section>

        {/* Folders Directory Tree */}
        <section>
          <button
            type="button"
            onClick={() => setFoldersSectionOpen((v) => !v)}
            className="w-full px-2 mb-1.5 flex items-center justify-between text-[11px] font-semibold uppercase tracking-wider text-slate-500 hover:text-slate-300 transition-colors cursor-pointer"
          >
            <span>Folders</span>
            {foldersSectionOpen ? (
              <ChevronDown className="w-3.5 h-3.5" />
            ) : (
              <ChevronRight className="w-3.5 h-3.5" />
            )}
          </button>

          {foldersSectionOpen && (
            <div className="space-y-0.5">
              {folderTree.length === 0 ? (
                <p className="px-2.5 py-1.5 text-xs text-slate-500">
                  No folders added yet
                </p>
              ) : (
                folderTree.map((rootNode, idx) => renderFolderNode(rootNode, 0, idx))
              )}
            </div>
          )}
        </section>

        {/* Playlists Section (clean — click playlist to edit/delete inside playlist view) */}
        <section>
          <div className="px-2 mb-1.5 flex items-center justify-between">
            <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
              Playlists
            </span>
            <button
              type="button"
              onClick={() => {
                setCreatingPlaylist(true);
                setNewPlaylistName("");
              }}
              className="flex items-center gap-1 text-[11px] font-medium text-teal-400 hover:text-teal-300 transition-colors cursor-pointer"
              title="Create new playlist"
            >
              <Plus className="w-3.5 h-3.5" />
              <span>New Playlist</span>
            </button>
          </div>

          {creatingPlaylist && (
            <form onSubmit={handleCreateSubmit} className="px-1.5 mb-2">
              <div className="flex items-center gap-1 bg-slate-950 border border-teal-500/50 rounded-md px-2 py-1">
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
                  className="text-teal-400 hover:text-teal-300 p-0.5 cursor-pointer"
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
              <p className="px-2.5 py-1.5 text-xs text-slate-500">
                No custom playlists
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
                      <div className="absolute -top-0.5 left-2 right-2 h-0.5 rounded-full bg-teal-400 pointer-events-none z-10" />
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
                      title={playlists.length > 1 ? `${pl.name} (drag to reorder)` : pl.name}
                      className={`group w-full flex items-center gap-2 px-2.5 py-1.5 rounded-md text-[13px] cursor-pointer transition-colors ${
                        isDraggingThis
                          ? "opacity-40 bg-slate-800/70"
                          : isActive
                          ? "bg-teal-500/15 text-teal-300 font-medium"
                          : "text-slate-300 hover:bg-slate-800/70 hover:text-slate-100"
                      }`}
                    >
                      {coverUrl ? (
                        <img
                          src={coverUrl}
                          alt=""
                          className="w-4 h-4 rounded-sm object-cover shrink-0 border border-slate-700/60"
                        />
                      ) : (
                        <ListMusic
                          className={`w-4 h-4 shrink-0 ${
                            isActive ? "text-teal-400" : "text-slate-400"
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
                      <div className="absolute -bottom-0.5 left-2 right-2 h-0.5 rounded-full bg-teal-400 pointer-events-none z-10" />
                    )}
                  </div>
                );
              })
            )}
          </div>
        </section>
      </div>

      {/* Bottom Footer Actions: MP3 Downloader + Sync with another device + Add Music Folder */}
      <div className="p-2.5 border-t border-slate-800/80 space-y-1.5 shrink-0">
        <button
          type="button"
          onClick={() => onSelectView({ type: "downloads" })}
          className={`w-full flex items-center gap-2.5 px-2.5 py-1.5 rounded-md text-[13px] transition-colors cursor-pointer ${
            activeView.type === "downloads"
              ? "bg-teal-500/15 text-teal-300 font-medium border border-teal-500/30"
              : "text-slate-300 hover:bg-slate-800/70 hover:text-slate-100 border border-transparent"
          }`}
        >
          <Download
            className={`w-4 h-4 shrink-0 ${
              activeView.type === "downloads" ? "text-teal-400" : "text-slate-400"
            }`}
          />
          <span className="flex-1 text-left truncate">Song Downloader</span>
          {activeDownloadsCount > 0 ? (
            <span className="px-1.5 py-0.5 rounded-full text-[10px] font-semibold bg-teal-500/20 text-teal-300 animate-pulse tabular-nums">
              {activeDownloadsCount}
            </span>
          ) : (
            <span className="text-[11px] text-slate-500 tabular-nums">
              {downloadedCount}
            </span>
          )}
        </button>

        <button
          type="button"
          onClick={onOpenSync}
          className="w-full flex items-center gap-2.5 px-2.5 py-1.5 rounded-md text-[13px] text-slate-300 hover:bg-slate-800/70 hover:text-slate-100 border border-transparent transition-colors cursor-pointer"
          title="Sync songs, playlists, favourites & lyrics with Android / iOS"
        >
          <RefreshCw className="w-4 h-4 shrink-0 text-slate-400" />
          <span className="flex-1 text-left truncate">Sync with another device</span>
        </button>

        <button
          type="button"
          onClick={onAddMusicFolder}
          disabled={isScanning}
          className="w-full flex items-center justify-center gap-2 px-3 py-2 rounded-md text-xs font-medium bg-slate-800/90 hover:bg-slate-800 text-slate-100 border border-slate-700/80 hover:border-teal-500/50 transition-colors disabled:opacity-50 cursor-pointer"
        >
          <FolderPlus className="w-4 h-4 text-teal-400" />
          <span>{isScanning ? "Scanning..." : "Add Music Folder"}</span>
        </button>
      </div>

      {/* Floating Drag Preview Pill */}
      {dragState && (
        <div
          style={{ left: dragState.x + 14, top: dragState.y + 10 }}
          className="fixed z-50 pointer-events-none px-2.5 py-1 rounded-md bg-slate-900/95 border border-teal-500/50 text-xs font-medium text-teal-300 shadow-xl shadow-black/60 max-w-[200px] truncate"
        >
          {dragState.label}
        </div>
      )}

      {/* Right-Click Context Menu for Folders */}
      {folderMenu && (
        <div
          style={{
            left: Math.min(folderMenu.x, window.innerWidth - 210),
            top: Math.min(folderMenu.y, window.innerHeight - 110),
          }}
          onMouseDown={(e) => e.stopPropagation()}
          className="fixed z-50 w-48 rounded-lg bg-slate-900 border border-slate-700/90 shadow-2xl shadow-black/75 p-1 text-xs"
        >
          <button
            type="button"
            onClick={() => {
              const targetPath = folderMenu.node.fullPath;
              setFolderMenu(null);
              api.openFolderInExplorer(targetPath).catch(console.error);
            }}
            className="w-full flex items-center gap-2 px-2.5 py-1.5 rounded-md text-slate-200 hover:bg-slate-800 transition-colors cursor-pointer"
          >
            <ExternalLink className="w-3.5 h-3.5 text-slate-400" />
            <span>Open in File Explorer</span>
          </button>

          {folderMenu.node.isRoot && (
            <button
              type="button"
              onClick={() => {
                const targetNode = folderMenu.node;
                setFolderMenu(null);
                setConfirmRemoveFolder(targetNode);
              }}
              className="w-full flex items-center gap-2 px-2.5 py-1.5 rounded-md text-rose-400 hover:bg-rose-500/15 transition-colors cursor-pointer"
            >
              <FolderMinus className="w-3.5 h-3.5" />
              <span>Remove Folder</span>
            </button>
          )}
        </div>
      )}

      {/* Confirm Remove Folder Modal */}
      {confirmRemoveFolder && (
        <div
          className="fixed inset-0 z-50 bg-slate-950/85 backdrop-blur-sm flex items-center justify-center p-4"
          onClick={() => !removingFolder && setConfirmRemoveFolder(null)}
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-sm rounded-xl bg-slate-900 border border-slate-800 shadow-2xl shadow-black/75 overflow-hidden"
          >
            <div className="p-5 space-y-2">
              <div className="flex items-center gap-2 text-rose-400">
                <FolderMinus className="w-4 h-4 shrink-0" />
                <h3 className="text-sm font-semibold text-slate-100">
                  Remove Displayed Folder
                </h3>
              </div>
              <p className="text-xs text-slate-400 leading-relaxed">
                Remove <strong className="text-slate-200">{confirmRemoveFolder.name}</strong>{" "}
                from the sidebar? Your music files on your computer will{" "}
                <strong className="text-slate-200">not</strong> be deleted.
              </p>
            </div>
            <div className="px-5 py-3 bg-slate-950/60 border-t border-slate-800 flex items-center justify-end gap-2">
              <button
                type="button"
                disabled={removingFolder}
                onClick={() => setConfirmRemoveFolder(null)}
                className="px-3 py-1.5 rounded-md text-xs text-slate-400 hover:text-slate-100 hover:bg-slate-800 transition-colors cursor-pointer"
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
                className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-md text-xs font-medium bg-rose-500 hover:bg-rose-400 text-slate-950 disabled:opacity-50 transition-colors cursor-pointer"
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
