import type { Track } from "../types/music";

export interface ListeningLogEntry {
  dayKey: string; // YYYY-MM-DD
  trackPath: string;
  seconds: number;
  plays: number;
}

export type AnalyticsPeriod = "week" | "month";

export interface ChartBucket {
  label: string;
  minutes: number;
}

export interface RankedTrackStat {
  track: Track;
  minutes: number;
  seconds: number;
  plays: number;
}

export interface RankedArtistStat {
  artist: string;
  minutes: number;
  seconds: number;
  plays: number;
  coverHash: string | null;
}

export interface ListeningSummary {
  totalMinutes: number;
  percentDelta: number;
  buckets: ChartBucket[];
  peakIndex: number;
  topTracks: RankedTrackStat[];
  topArtists: RankedArtistStat[];
  topGenre: string;
}

export const RECAP_SHARE_CAPTION =
  "My Listening Recap in Hamzahxvi Music Player. Download https://github.com/Hamzahxvi/hamzahxvi-music-player";

export function formatListeningTime(totalMinutes: number): string {
  const safe = Math.max(0, Math.round(totalMinutes));
  if (safe < 60) return `${safe} min`;
  const hrs = Math.floor(safe / 60);
  const mins = safe % 60;
  return mins > 0 ? `${hrs} hr ${mins} min` : `${hrs} hr`;
}

export function formatListensCount(plays: number): string {
  const count = Math.max(1, Math.round(plays));
  return count === 1 ? "1 listen" : `${count} listens`;
}

/**
 * Computes total listen count per track path across the full listening log.
 */
export function computeTrackListenCounts(
  log: ListeningLogEntry[],
  tracks: Track[]
): Map<string, number> {
  const trackMap = new Map<string, Track>();
  for (const t of tracks) {
    trackMap.set(t.path, t);
  }
  const agg = new Map<string, { seconds: number; plays: number }>();
  for (const entry of log) {
    const cur = agg.get(entry.trackPath) ?? { seconds: 0, plays: 0 };
    agg.set(entry.trackPath, {
      seconds: cur.seconds + entry.seconds,
      plays: cur.plays + Math.max(entry.plays, 0),
    });
  }
  const counts = new Map<string, number>();
  for (const [path, stat] of agg.entries()) {
    const track = trackMap.get(path);
    const durSec = track && track.durationMs > 15000 ? track.durationMs / 1000 : 180;
    const est = stat.seconds > 0 ? Math.max(1, Math.round(stat.seconds / durSec)) : 0;
    counts.set(path, Math.max(stat.plays, est));
  }
  return counts;
}

const STORAGE_KEY = "hamzahxvi_listening_log_v1";

function toDayKey(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, "0");
  const d = String(date.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function loadListeningLog(): ListeningLogEntry[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function recordListeningProgress(
  trackPath: string,
  addedSeconds: number,
  incrementPlay: boolean
): ListeningLogEntry[] {
  if (!trackPath || addedSeconds <= 0) return loadListeningLog();
  const today = toDayKey(new Date());
  const log = loadListeningLog();
  const idx = log.findIndex((e) => e.dayKey === today && e.trackPath === trackPath);
  if (idx >= 0) {
    log[idx] = {
      ...log[idx],
      seconds: log[idx].seconds + addedSeconds,
      plays: log[idx].plays + (incrementPlay ? 1 : 0),
    };
  } else {
    log.push({
      dayKey: today,
      trackPath,
      seconds: addedSeconds,
      plays: incrementPlay ? 1 : 0,
    });
  }

  // Keep last 90 days only
  const cutoff = new Date();
  cutoff.setDate(cutoff.getDate() - 90);
  const cutoffKey = toDayKey(cutoff);
  const pruned = log.filter((e) => e.dayKey >= cutoffKey);

  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(pruned));
  } catch {
    // Ignore storage quota issues
  }
  return pruned;
}

export function computeListeningSummary(
  log: ListeningLogEntry[],
  tracks: Track[],
  period: AnalyticsPeriod
): ListeningSummary {
  const now = new Date();
  const trackMap = new Map<string, Track>();
  for (const t of tracks) {
    trackMap.set(t.path, t);
  }

  const buckets: ChartBucket[] = [];
  let currentTotalSec = 0;
  let prevTotalSec = 0;
  const trackSecs = new Map<string, { seconds: number; plays: number }>();

  if (period === "week") {
    // Monday..Sunday of current week (or last 7 days ending today labeled M..S)
    const dayLabels = ["S", "M", "T", "W", "T", "F", "S"];
    const startOfCurrent = new Date(now);
    const dayOfWeek = now.getDay(); // 0 = Sun
    const mondayOffset = dayOfWeek === 0 ? -6 : 1 - dayOfWeek;
    startOfCurrent.setDate(now.getDate() + mondayOffset);
    startOfCurrent.setHours(0, 0, 0, 0);

    const prevStart = new Date(startOfCurrent);
    prevStart.setDate(startOfCurrent.getDate() - 7);
    const prevEnd = new Date(startOfCurrent);
    prevEnd.setDate(startOfCurrent.getDate() - 1);

    const currentKeys = new Set<string>();
    const dayTotals = new Map<string, number>();
    for (let i = 0; i < 7; i++) {
      const d = new Date(startOfCurrent);
      d.setDate(startOfCurrent.getDate() + i);
      const k = toDayKey(d);
      currentKeys.add(k);
      dayTotals.set(k, 0);
      buckets.push({ label: dayLabels[d.getDay()], minutes: 0 });
    }

    const prevStartKey = toDayKey(prevStart);
    const prevEndKey = toDayKey(prevEnd);

    for (const entry of log) {
      if (currentKeys.has(entry.dayKey)) {
        currentTotalSec += entry.seconds;
        dayTotals.set(entry.dayKey, (dayTotals.get(entry.dayKey) ?? 0) + entry.seconds);
        const cur = trackSecs.get(entry.trackPath) ?? { seconds: 0, plays: 0 };
        trackSecs.set(entry.trackPath, {
          seconds: cur.seconds + entry.seconds,
          plays: cur.plays + Math.max(entry.plays, 1),
        });
      } else if (entry.dayKey >= prevStartKey && entry.dayKey <= prevEndKey) {
        prevTotalSec += entry.seconds;
      }
    }

    for (let i = 0; i < 7; i++) {
      const d = new Date(startOfCurrent);
      d.setDate(startOfCurrent.getDate() + i);
      const sec = dayTotals.get(toDayKey(d)) ?? 0;
      buckets[i].minutes = Math.round(sec / 60);
    }
  } else {
    // 7 equal buckets covering the last 28 days (4 days each)
    const bucketStarts: string[] = [];
    for (let i = 6; i >= 0; i--) {
      const start = new Date(now);
      start.setDate(now.getDate() - i * 4 - 3);
      const end = new Date(now);
      end.setDate(now.getDate() - i * 4);
      bucketStarts.push(toDayKey(start));
      buckets.push({
        label: `${end.getDate()}/${end.getMonth() + 1}`,
        minutes: 0,
      });
    }

    const curStart = new Date(now);
    curStart.setDate(now.getDate() - 27);
    const prevStart = new Date(now);
    prevStart.setDate(now.getDate() - 55);
    const prevEnd = new Date(now);
    prevEnd.setDate(now.getDate() - 28);

    const curStartKey = toDayKey(curStart);
    const prevStartKey = toDayKey(prevStart);
    const prevEndKey = toDayKey(prevEnd);
    const bucketSecs = new Array<number>(7).fill(0);

    for (const entry of log) {
      if (entry.dayKey >= curStartKey) {
        currentTotalSec += entry.seconds;
        let bIdx = 6;
        for (let i = 0; i < 7; i++) {
          if (entry.dayKey >= bucketStarts[i]) bIdx = i;
        }
        bucketSecs[bIdx] += entry.seconds;
        const cur = trackSecs.get(entry.trackPath) ?? { seconds: 0, plays: 0 };
        trackSecs.set(entry.trackPath, {
          seconds: cur.seconds + entry.seconds,
          plays: cur.plays + Math.max(entry.plays, 1),
        });
      } else if (entry.dayKey >= prevStartKey && entry.dayKey <= prevEndKey) {
        prevTotalSec += entry.seconds;
      }
    }

    for (let i = 0; i < 7; i++) {
      buckets[i].minutes = Math.round(bucketSecs[i] / 60);
    }
  }

  let peakIndex = 0;
  for (let i = 1; i < buckets.length; i++) {
    if (buckets[i].minutes > buckets[peakIndex].minutes) {
      peakIndex = i;
    }
  }

  const totalMinutes = Math.round(currentTotalSec / 60);
  const prevMinutes = Math.round(prevTotalSec / 60);
  const percentDelta =
    prevMinutes > 0
      ? Math.round(((totalMinutes - prevMinutes) / prevMinutes) * 100)
      : totalMinutes > 0
        ? 100
        : 0;

  const topTracks: RankedTrackStat[] = Array.from(trackSecs.entries())
    .map(([path, stat]) => {
      const track = trackMap.get(path);
      if (!track) return null;
      const estimatedPlays =
        track.durationMs > 15000
          ? Math.max(1, Math.round(stat.seconds / (track.durationMs / 1000)))
          : 1;
      return {
        track,
        minutes: Math.max(1, Math.round(stat.seconds / 60)),
        seconds: stat.seconds,
        plays: Math.max(stat.plays, estimatedPlays),
      };
    })
    .filter((x): x is RankedTrackStat => x !== null)
    .sort((a, b) => b.seconds - a.seconds)
    .slice(0, 10);

  // Aggregate Top Artists & Top Genre from listened tracks (falling back to library distribution)
  const artistMap = new Map<
    string,
    { seconds: number; plays: number; bestTrackSec: number; coverHash: string | null }
  >();
  const genreSecs = new Map<string, number>();

  for (const [path, stat] of trackSecs.entries()) {
    const track = trackMap.get(path);
    if (!track) continue;
    const artistName =
      track.artist && track.artist.trim() && track.artist !== "Unknown Artist"
        ? track.artist.trim()
        : "Unknown Artist";
    const cur = artistMap.get(artistName);
    if (!cur) {
      artistMap.set(artistName, {
        seconds: stat.seconds,
        plays: stat.plays,
        bestTrackSec: stat.seconds,
        coverHash: track.coverHash,
      });
    } else {
      cur.seconds += stat.seconds;
      cur.plays += stat.plays;
      if (stat.seconds > cur.bestTrackSec && track.coverHash) {
        cur.bestTrackSec = stat.seconds;
        cur.coverHash = track.coverHash;
      } else if (!cur.coverHash && track.coverHash) {
        cur.coverHash = track.coverHash;
      }
    }

    const g = (track.genre || "").trim();
    if (g) {
      genreSecs.set(g, (genreSecs.get(g) ?? 0) + stat.seconds);
    }
  }

  let topArtists: RankedArtistStat[] = Array.from(artistMap.entries())
    .map(([artist, st]) => ({
      artist,
      minutes: Math.max(1, Math.round(st.seconds / 60)),
      seconds: st.seconds,
      plays: st.plays,
      coverHash: st.coverHash,
    }))
    .sort((a, b) => b.seconds - a.seconds)
    .slice(0, 5);

  if (topArtists.length === 0) {
    const fallbackArtists = new Map<string, { count: number; coverHash: string | null }>();
    for (const t of tracks) {
      const a = (t.artist || "").trim();
      if (!a || a === "Unknown Artist") continue;
      const cur = fallbackArtists.get(a);
      if (!cur) fallbackArtists.set(a, { count: 1, coverHash: t.coverHash });
      else {
        cur.count += 1;
        if (!cur.coverHash && t.coverHash) cur.coverHash = t.coverHash;
      }
    }
    topArtists = Array.from(fallbackArtists.entries())
      .sort((a, b) => b[1].count - a[1].count)
      .slice(0, 5)
      .map(([artist, st]) => ({
        artist,
        minutes: 0,
        seconds: 0,
        plays: 0,
        coverHash: st.coverHash,
      }));
  }

  let topGenre = "";
  if (genreSecs.size > 0) {
    topGenre = Array.from(genreSecs.entries()).sort((a, b) => b[1] - a[1])[0][0];
  } else {
    const libGenres = new Map<string, number>();
    for (const t of tracks) {
      const g = (t.genre || "").trim();
      if (g) libGenres.set(g, (libGenres.get(g) ?? 0) + 1);
    }
    if (libGenres.size > 0) {
      topGenre = Array.from(libGenres.entries()).sort((a, b) => b[1] - a[1])[0][0];
    } else {
      topGenre = "Eclectic";
    }
  }

  return {
    totalMinutes,
    percentDelta,
    buckets,
    peakIndex,
    topTracks,
    topArtists,
    topGenre,
  };
}
