import type { FolderTreeNode, Track } from "../types/music";

export function formatDuration(ms: number): string {
  if (!Number.isFinite(ms) || ms <= 0) return "0:00";
  const totalSeconds = Math.floor(ms / 1000);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  const paddedSec = seconds.toString().padStart(2, "0");
  if (hours > 0) {
    return `${hours}:${minutes.toString().padStart(2, "0")}:${paddedSec}`;
  }
  return `${minutes}:${paddedSec}`;
}

export function formatTotalDuration(totalMs: number): string {
  if (!Number.isFinite(totalMs) || totalMs <= 0) return "0 min";
  const totalMinutes = Math.floor(totalMs / 60000);
  const hours = Math.floor(totalMinutes / 60);
  const minutes = totalMinutes % 60;
  if (hours > 0) {
    return `${hours} hr ${minutes} min`;
  }
  if (totalMinutes > 0) {
    return `${totalMinutes} min`;
  }
  return `${Math.max(1, Math.floor(totalMs / 1000))} sec`;
}

export function formatFileSize(bytes: number): string {
  if (bytes <= 0) return "0 B";
  const units = ["B", "KB", "MB", "GB"];
  let idx = 0;
  let size = bytes;
  while (size >= 1024 && idx < units.length - 1) {
    size /= 1024;
    idx++;
  }
  return `${size.toFixed(idx === 0 ? 0 : 1)} ${units[idx]}`;
}

export function normalizePath(path: string): string {
  return path.replace(/\//g, "\\").replace(/\\+$/, "").toLowerCase();
}

export function isPathInsideFolder(trackPath: string, folderPath: string): boolean {
  const normTrack = normalizePath(trackPath);
  const normFolder = normalizePath(folderPath);
  if (!normFolder) return false;
  return normTrack === normFolder || normTrack.startsWith(`${normFolder}\\`);
}

export function getFolderDisplayName(path: string): string {
  const cleaned = path.replace(/[\\/]+$/, "");
  const parts = cleaned.split(/[\\/]/);
  return parts[parts.length - 1] || cleaned;
}

export function buildFolderTree(rootFolders: string[], tracks: Track[]): FolderTreeNode[] {
  return rootFolders.map((root) => {
    const cleanRoot = root.replace(/[\\/]+$/, "");
    const normRoot = normalizePath(cleanRoot);

    const rootNode: FolderTreeNode = {
      name: getFolderDisplayName(cleanRoot),
      fullPath: cleanRoot,
      isRoot: true,
      trackCount: 0,
      children: [],
    };

    const nodeMap = new Map<string, FolderTreeNode>();
    nodeMap.set(normRoot, rootNode);

    for (const track of tracks) {
      if (!isPathInsideFolder(track.path, cleanRoot)) continue;
      rootNode.trackCount++;

      // Get relative directory segments between root and file
      const rel = track.path.slice(cleanRoot.length).replace(/^[\\/]+/, "");
      const segments = rel.split(/[\\/]/);
      // Drop filename
      segments.pop();

      let currentPath = cleanRoot;
      let parentNode = rootNode;

      for (const seg of segments) {
        if (!seg) continue;
        currentPath = `${currentPath}\\${seg}`;
        const normCurr = normalizePath(currentPath);
        let child = nodeMap.get(normCurr);
        if (!child) {
          child = {
            name: seg,
            fullPath: currentPath,
            isRoot: false,
            trackCount: 0,
            children: [],
          };
          nodeMap.set(normCurr, child);
          parentNode.children.push(child);
        }
        child.trackCount++;
        parentNode = child;
      }
    }

    const sortTree = (node: FolderTreeNode) => {
      node.children.sort((a, b) => a.name.localeCompare(b.name, undefined, { sensitivity: "base" }));
      node.children.forEach(sortTree);
    };
    sortTree(rootNode);

    return rootNode;
  });
}
