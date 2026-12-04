export interface SyncedLyricLine {
  timeMs: number;
  text: string;
}

const LRC_TAG_RE = /\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]/g;

/**
 * Parses LRC time-synced lyrics (e.g. "[01:12.45] Hello world") into sorted timed lines.
 * Returns null if the lyrics do not contain LRC timestamps.
 */
export function parseSyncedLyrics(content: string): SyncedLyricLine[] | null {
  if (!content) return null;
  const lines: SyncedLyricLine[] = [];
  for (const rawLine of content.split(/\r?\n/)) {
    const trimmed = rawLine.trim();
    if (!trimmed) continue;
    LRC_TAG_RE.lastIndex = 0;
    const timestamps: number[] = [];
    let match: RegExpExecArray | null;
    while ((match = LRC_TAG_RE.exec(trimmed)) !== null) {
      const mins = parseInt(match[1], 10);
      const secs = parseInt(match[2], 10);
      const fracRaw = match[3] ?? "0";
      const fracMs =
        fracRaw.length === 1
          ? parseInt(fracRaw, 10) * 100
          : fracRaw.length === 2
          ? parseInt(fracRaw, 10) * 10
          : parseInt(fracRaw.slice(0, 3), 10);
      timestamps.push(mins * 60_000 + secs * 1000 + fracMs);
    }
    if (timestamps.length === 0) continue;
    const text = trimmed.replace(LRC_TAG_RE, "").trim();
    for (const timeMs of timestamps) {
      lines.push({ timeMs, text: text || "♪" });
    }
  }
  if (lines.length < 2) return null;
  lines.sort((a, b) => a.timeMs - b.timeMs);
  return lines;
}

/**
 * Finds the index of the currently active synced lyric line for `positionMs`.
 */
export function findActiveLyricIndex(
  lines: SyncedLyricLine[],
  positionMs: number
): number {
  if (lines.length === 0) return -1;
  let active = -1;
  for (let i = 0; i < lines.length; i++) {
    if (lines[i].timeMs <= positionMs + 120) {
      active = i;
    } else {
      break;
    }
  }
  return active;
}

export function stripLrcTimestamps(content: string): string {
  return content
    .split(/\r?\n/)
    .map((line) => line.replace(LRC_TAG_RE, "").trim())
    .join("\n")
    .trim();
}
