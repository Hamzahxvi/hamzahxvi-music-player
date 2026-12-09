import React, { useEffect, useRef, useState } from "react";
import {
  Heart,
  Languages,
  ListMusic,
  Music2,
  Pause,
  Pencil,
  Play,
  Plus,
  Repeat,
  Repeat1,
  Shuffle,
  SkipBack,
  SkipForward,
  Volume1,
  Volume2,
  VolumeX,
} from "lucide-react";

import type { PlaybackState, Playlist, RepeatMode, Track } from "../types/music";
import { api, getCoverUrl } from "../lib/api";
import { formatDuration } from "../lib/format";
import { WaveformSeekBar } from "./WaveformSeekBar";

interface PlaybackBarProps {
  currentTrack: Track | null;
  playback: PlaybackState;
  playlists: Playlist[];
  isComicInk?: boolean;
  isGlacial?: boolean;
  onTogglePlayPause: () => void;
  onNext: () => void;
  onPrevious: () => void;
  onSeek: (positionMs: number) => void;
  onVolumeChange: (volume: number) => void;
  onToggleShuffle: () => void;
  onCycleRepeat: () => void;
  onToggleFavourite: (path: string) => void;
  onInspectCurrent: () => void;
  onOpenLyrics: () => void;
  onEditTrackDetails: (paths: string[]) => void;
  onOpenTrackLyrics: (path: string) => void;
  onAddToPlaylist: (playlistId: number, paths: string[]) => void;
  onCreatePlaylistAndAdd: (name: string, paths: string[]) => void;
}

export const PlaybackBar: React.FC<PlaybackBarProps> = ({
  currentTrack,
  playback,
  playlists,
  isComicInk = false,
  isGlacial = false,
  onTogglePlayPause,
  onNext,
  onPrevious,
  onSeek,
  onVolumeChange,
  onToggleShuffle,
  onCycleRepeat,
  onToggleFavourite,
  onInspectCurrent,
  onOpenLyrics,
  onEditTrackDetails,
  onOpenTrackLyrics,
  onAddToPlaylist,
  onCreatePlaylistAndAdd,
}) => {
  const [scrubPosMs, setScrubPosMs] = useState<number | null>(null);
  const [livePosMs, setLivePosMs] = useState<number>(playback.positionMs);
  const [liveDurationMs, setLiveDurationMs] = useState<number>(playback.durationMs);
  const [contextMenu, setContextMenu] = useState<{ x: number; y: number } | null>(null);
  const [newPlaylistOpen, setNewPlaylistOpen] = useState(false);
  const [newPlaylistName, setNewPlaylistName] = useState("");
  const lastNonZeroVolume = useRef<number>(0.85);

  useEffect(() => {
    if (!contextMenu) return;
    const close = () => {
      setContextMenu(null);
      setNewPlaylistOpen(false);
      setNewPlaylistName("");
    };
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") close();
    };
    window.addEventListener("click", close);
    window.addEventListener("keydown", onKey);
    return () => {
      window.removeEventListener("click", close);
      window.removeEventListener("keydown", onKey);
    };
  }, [contextMenu]);

  useEffect(() => {
    setLivePosMs(playback.positionMs);
    setLiveDurationMs(playback.durationMs);
  }, [playback.currentPath, playback.positionMs, playback.durationMs]);

  useEffect(() => {
    let mounted = true;
    let unlisten: (() => void) | null = null;
    api
      .onPlaybackPosition((pos) => {
        if (!mounted) return;
        setLivePosMs(pos.positionMs);
        if (pos.durationMs > 0) setLiveDurationMs(pos.durationMs);
      })
      .then((fn) => {
        if (mounted) unlisten = fn;
        else fn();
      })
      .catch(() => {});
    return () => {
      mounted = false;
      unlisten?.();
    };
  }, []);

  const durationMs =
    liveDurationMs > 0 ? liveDurationMs : currentTrack?.durationMs ?? 0;
  const displayedPos = scrubPosMs !== null ? scrubPosMs : livePosMs;
  const volumePercent = Math.round(playback.volume * 100);
  const coverUrl = getCoverUrl(currentTrack?.coverHash);

  const handleToggleMute = () => {
    if (playback.volume > 0.001) {
      lastNonZeroVolume.current = playback.volume;
      onVolumeChange(0);
    } else {
      onVolumeChange(lastNonZeroVolume.current || 0.85);
    }
  };

  const repeatTitle: Record<RepeatMode, string> = {
    off: "Repeat: Off",
    all: "Repeat: All",
    one: "Repeat: One",
  };

  const dockContainerClass = isComicInk
    ? "comic-card rounded-2xl"
    : isGlacial
    ? "glacial-card rounded-lg text-[#F0F4F8]"
    : "bg-[#0A0C10]/68 backdrop-blur-md border border-white/14 rounded-2xl shadow-xl shadow-black/45 text-white";

  return (
    <footer
      onContextMenu={(e) => e.preventDefault()}
      className="relative px-3.5 py-2.5 flex items-center justify-between gap-2.5 shrink-0 select-none z-20"
    >
      {/* Left Dark Rounded Container: Current Track Info (Right-click for Edit / Lyrics / Playlist) */}
      <div
        onContextMenu={(e) => {
          if (!currentTrack) return;
          e.preventDefault();
          e.stopPropagation();
          setNewPlaylistOpen(false);
          setNewPlaylistName("");
          setContextMenu({
            x: Math.min(e.clientX, window.innerWidth - 245),
            y: Math.max(16, e.clientY),
          });
        }}
        className={`w-[28%] min-w-[205px] h-[68px] px-3 flex items-center gap-3 min-w-0 ${dockContainerClass}`}
      >
        <button
          type="button"
          onClick={onInspectCurrent}
          disabled={!currentTrack}
          className={`w-11 h-11 rounded-xl overflow-hidden shrink-0 flex items-center justify-center transition-colors cursor-pointer ${
            isComicInk
              ? "comic-btn p-0"
              : "bg-white/5 border border-white/15 hover:border-white/35 disabled:hover:border-white/15 shadow-md shadow-black/40"
          }`}
          title={currentTrack ? "Open Now Playing & Lyrics" : undefined}
        >
          {coverUrl ? (
            <img src={coverUrl} alt="" className="w-full h-full object-cover" />
          ) : (
            <Music2 className={`w-5 h-5 ${isComicInk ? "text-[var(--comic-ink-muted)]" : "text-white/40"}`} />
          )}
        </button>

        <div className="min-w-0 flex-1">
          {currentTrack ? (
            <>
              <button
                type="button"
                onClick={onInspectCurrent}
                className={`block w-full text-left truncate transition-colors cursor-pointer ${
                  isComicInk
                    ? "comic-display text-[15px] leading-tight text-[var(--comic-ink)]"
                    : "text-[13px] font-semibold text-white hover:text-[#EDE2CF]"
                }`}
                title={currentTrack.title}
              >
                {currentTrack.title}
              </button>
              <p
                className={`text-[11px] truncate ${
                  isComicInk ? "font-semibold text-[var(--comic-ink-muted)]" : "text-white/75"
                }`}
                title={currentTrack.artist}
              >
                {currentTrack.artist}
              </p>
            </>
          ) : (
            <>
              <p className={`text-xs font-semibold ${isComicInk ? "text-[var(--comic-ink)]" : "text-white/65"}`}>
                Not Playing
              </p>
              <p className={`text-[11px] truncate ${isComicInk ? "text-[var(--comic-ink-muted)]" : "text-white/45"}`}>
                Double-click a track to play
              </p>
            </>
          )}
        </div>

        {currentTrack && (
          <button
            type="button"
            onClick={() => onToggleFavourite(currentTrack.path)}
            className={`p-1.5 rounded-xl transition-colors shrink-0 cursor-pointer ${
              isComicInk
                ? currentTrack.isFavourite
                  ? "comic-btn-active"
                  : "comic-btn"
                : currentTrack.isFavourite
                  ? "text-[#EDE2CF] bg-white/12 hover:bg-white/18"
                  : "text-white/55 hover:text-white hover:bg-white/10"
            }`}
            title={
              currentTrack.isFavourite ? "Remove from Favourites" : "Add to Favourites"
            }
          >
            <Heart
              className={`w-4 h-4 ${
                currentTrack.isFavourite
                  ? isComicInk
                    ? "fill-current"
                    : "fill-[#EDE2CF]"
                  : ""
              }`}
            />
          </button>
        )}
      </div>

      {/* Center Dark Rounded Container: Transport Controls + Waveform Seek Bar */}
      <div
        className={`flex-1 max-w-2xl h-[68px] px-4 py-1.5 flex items-center gap-3.5 min-w-0 ${dockContainerClass}`}
      >
        {/* Transport Cluster */}
        {isGlacial ? (
          <div className="flex items-center gap-2 shrink-0">
            <span className="glacial-diamond-tip" />
            <div className="glacial-dock px-5 py-1.5 flex items-center gap-2.5">
              <button
                type="button"
                onClick={onPrevious}
                disabled={!currentTrack}
                className="p-1 text-[#B8E1FF] hover:text-white disabled:opacity-35 transition-colors cursor-pointer"
                title="Previous"
              >
                <SkipBack className="w-4 h-4 fill-current" />
              </button>

              <button
                type="button"
                onClick={onTogglePlayPause}
                disabled={!currentTrack && playback.queueLen === 0}
                className="w-8 h-8 mx-1 glacial-gold-diamond flex items-center justify-center text-[#C8B282] cursor-pointer disabled:opacity-40"
                title={playback.isPlaying ? "Pause" : "Play"}
              >
                <span className="-rotate-45 flex items-center justify-center">
                  {playback.isPlaying ? (
                    <Pause className="w-3.5 h-3.5 fill-current" />
                  ) : (
                    <Play className="w-3.5 h-3.5 fill-current ml-0.5" />
                  )}
                </span>
              </button>

              <button
                type="button"
                onClick={onNext}
                disabled={!currentTrack}
                className="p-1 text-[#B8E1FF] hover:text-white disabled:opacity-35 transition-colors cursor-pointer"
                title="Next"
              >
                <SkipForward className="w-4 h-4 fill-current" />
              </button>

              <span className="w-px h-4 bg-[#A5D8FF]/25 mx-0.5" />

              <button
                type="button"
                onClick={onToggleShuffle}
                className={`p-1 transition-colors cursor-pointer ${
                  playback.shuffle
                    ? "text-[#88CCF1] drop-shadow-[0_0_6px_rgba(136,204,241,0.75)]"
                    : "text-[#8FA3BF] hover:text-[#F0F4F8]"
                }`}
                title={playback.shuffle ? "Shuffle: On" : "Shuffle: Off"}
              >
                <Shuffle className="w-3.5 h-3.5" />
              </button>

              <button
                type="button"
                onClick={onCycleRepeat}
                className={`p-1 transition-colors cursor-pointer ${
                  playback.repeatMode !== "off"
                    ? "text-[#88CCF1] drop-shadow-[0_0_6px_rgba(136,204,241,0.75)]"
                    : "text-[#8FA3BF] hover:text-[#F0F4F8]"
                }`}
                title={repeatTitle[playback.repeatMode]}
              >
                {playback.repeatMode === "one" ? (
                  <Repeat1 className="w-3.5 h-3.5" />
                ) : (
                  <Repeat className="w-3.5 h-3.5" />
                )}
              </button>
            </div>
            <span className="glacial-diamond-tip" />
          </div>
        ) : (
        <div
          className={
            isComicInk
              ? "flex items-center gap-2 shrink-0"
              : "flex items-center gap-1 px-1.5 py-1 rounded-xl bg-white/[0.05] border border-white/10 shrink-0"
          }
        >
          <button
            type="button"
            onClick={onToggleShuffle}
            className={`transition-colors cursor-pointer flex items-center justify-center ${
              isComicInk
                ? `w-8 h-8 rounded-full ${playback.shuffle ? "comic-btn-active" : "comic-btn"}`
                : `p-1.5 rounded-lg ${
                    playback.shuffle
                      ? "text-[#EDE2CF] bg-white/14"
                      : "text-white/60 hover:text-white hover:bg-white/10"
                  }`
            }`}
            title={playback.shuffle ? "Shuffle: On" : "Shuffle: Off"}
          >
            <Shuffle className="w-3.5 h-3.5" />
          </button>

          <button
            type="button"
            onClick={onPrevious}
            disabled={!currentTrack}
            className={`transition-colors cursor-pointer flex items-center justify-center disabled:opacity-35 ${
              isComicInk
                ? "w-8 h-8 rounded-full comic-btn"
                : "p-1.5 rounded-lg text-white/85 hover:text-white hover:bg-white/10"
            }`}
            title="Previous"
          >
            <SkipBack className="w-4 h-4 fill-current" />
          </button>

          <button
            type="button"
            onClick={onTogglePlayPause}
            disabled={!currentTrack && playback.queueLen === 0}
            className={`rounded-full flex items-center justify-center transition-all cursor-pointer ${
              isComicInk
                ? "w-11 h-11 comic-btn"
                : "w-9 h-9 bg-[#EDE2CF] hover:bg-white text-[#0A0C10] no-text-shadow shadow-md shadow-black/45 active:scale-95 disabled:bg-white/15 disabled:text-white/35"
            }`}
            title={playback.isPlaying ? "Pause" : "Play"}
          >
            {playback.isPlaying ? (
              <Pause className="w-4 h-4 fill-current" />
            ) : (
              <Play className="w-4 h-4 fill-current ml-0.5" />
            )}
          </button>

          <button
            type="button"
            onClick={onNext}
            disabled={!currentTrack}
            className={`transition-colors cursor-pointer flex items-center justify-center disabled:opacity-35 ${
              isComicInk
                ? "w-8 h-8 rounded-full comic-btn"
                : "p-1.5 rounded-lg text-white/85 hover:text-white hover:bg-white/10"
            }`}
            title="Next"
          >
            <SkipForward className="w-4 h-4 fill-current" />
          </button>

          <button
            type="button"
            onClick={onCycleRepeat}
            className={`transition-colors cursor-pointer flex items-center justify-center ${
              isComicInk
                ? `w-8 h-8 rounded-full ${playback.repeatMode !== "off" ? "comic-btn-active" : "comic-btn"}`
                : `p-1.5 rounded-lg ${
                    playback.repeatMode !== "off"
                      ? "text-[#EDE2CF] bg-white/14"
                      : "text-white/60 hover:text-white hover:bg-white/10"
                  }`
            }`}
            title={repeatTitle[playback.repeatMode]}
          >
            {playback.repeatMode === "one" ? (
              <Repeat1 className="w-3.5 h-3.5" />
            ) : (
              <Repeat className="w-3.5 h-3.5" />
            )}
          </button>
        </div>
        )}

        {/* Scrubber: Glacial Luminous Waveform or Clean Straight-Line Seek Bar */}
        {isGlacial ? (
          <div className="flex-1 min-w-0 flex flex-col justify-center gap-0.5">
            <WaveformSeekBar
              seedKey={currentTrack?.path ?? "idle"}
              positionMs={displayedPos}
              durationMs={durationMs}
              isPlaying={playback.isPlaying}
              disabled={!currentTrack || durationMs <= 0}
              barCount={44}
              heightClass="h-6"
              variant="glacial"
              onSeek={onSeek}
              onScrubPreview={setScrubPosMs}
            />
            <div className="flex justify-end text-[10px] font-medium text-[#8FA3BF] tabular-nums pr-1">
              <span className="text-[#F0F4F8]">{formatDuration(displayedPos)}</span>
              <span className="mx-1">/</span>
              <span>{formatDuration(durationMs)}</span>
            </div>
          </div>
        ) : (
        <div className="flex-1 min-w-0 flex items-center gap-2.5">
          <span
            className={`w-9 text-right text-[11px] tabular-nums shrink-0 ${
              isComicInk ? "font-bold text-[var(--comic-ink)]" : "font-medium text-white/80"
            }`}
          >
            {formatDuration(displayedPos)}
          </span>

          <div className="group relative flex-1 h-5 flex items-center">
            <div
              className={`w-full rounded-full overflow-hidden transition-all duration-150 ${
                isComicInk
                  ? "h-3 border-2 border-[var(--comic-ink)] bg-[var(--comic-track-bg)]"
                  : "h-1.5 group-hover:h-2 bg-white/18"
              }`}
            >
              <div
                className={`h-full rounded-full transition-[width] duration-150 ${
                  isComicInk ? "bg-[var(--comic-ink)]" : "bg-[#EDE2CF]"
                }`}
                style={{
                  width: `${
                    durationMs > 0
                      ? Math.min(100, Math.max(0, (displayedPos / durationMs) * 100))
                      : 0
                  }%`,
                }}
              />
            </div>
            <input
              type="range"
              min={0}
              max={durationMs || 1}
              value={Math.min(displayedPos, durationMs || 1)}
              disabled={!currentTrack || durationMs <= 0}
              onChange={(e) => setScrubPosMs(Number(e.target.value))}
              onMouseUp={(e) => {
                const val = Number((e.target as HTMLInputElement).value);
                setScrubPosMs(null);
                onSeek(val);
              }}
              onTouchEnd={(e) => {
                const val = Number((e.target as HTMLInputElement).value);
                setScrubPosMs(null);
                onSeek(val);
              }}
              onKeyUp={(e) => {
                const val = Number((e.target as HTMLInputElement).value);
                setScrubPosMs(null);
                onSeek(val);
              }}
              className="player-slider absolute inset-0 w-full h-full m-0"
              aria-label="Seek track position"
            />
          </div>

          <span
            className={`w-9 text-left text-[11px] tabular-nums shrink-0 ${
              isComicInk ? "font-bold text-[var(--comic-ink-muted)]" : "font-medium text-white/65"
            }`}
          >
            {formatDuration(durationMs)}
          </span>
        </div>
        )}
      </div>

      {/* Right Dark Rounded Container: Lyrics + Volume */}
      <div
        className={`w-[24%] min-w-[185px] h-[68px] px-3 flex items-center justify-end gap-2 ${dockContainerClass}`}
      >
        <button
          type="button"
          onClick={onOpenLyrics}
          disabled={!currentTrack}
          className={`inline-flex items-center gap-1.5 px-2.5 py-1.5 text-xs transition-colors disabled:opacity-35 cursor-pointer ${
            isComicInk
              ? currentTrack && currentTrack.lyricEntries.length > 0
                ? "comic-pill-active"
                : "comic-pill"
              : currentTrack && currentTrack.lyricEntries.length > 0
                ? "rounded-xl text-[#EDE2CF] bg-white/12 hover:bg-white/18 border border-white/15"
                : "rounded-xl text-white/70 hover:text-white hover:bg-white/10"
          }`}
          title="Open Multi-Language / Side-by-Side Lyrics"
        >
          <Languages className="w-3.5 h-3.5" />
          <span className="hidden lg:inline text-[11px] font-semibold">Lyrics</span>
        </button>

        <button
          type="button"
          onClick={handleToggleMute}
          className={`p-1.5 transition-colors cursor-pointer ${
            isComicInk
              ? "rounded-full comic-btn"
              : "rounded-xl text-white/75 hover:text-white hover:bg-white/10"
          }`}
          title={playback.volume === 0 ? "Unmute" : "Mute"}
        >
          {playback.volume === 0 ? (
            <VolumeX className={`w-4 h-4 ${isComicInk ? "text-[var(--comic-ink-muted)]" : "text-white/45"}`} />
          ) : playback.volume < 0.5 ? (
            <Volume1 className="w-4 h-4" />
          ) : (
            <Volume2 className="w-4 h-4" />
          )}
        </button>

        <div className="relative w-20 h-4 flex items-center">
          <div
            className={`w-full rounded-full overflow-hidden ${
              isComicInk
                ? "h-2.5 border-2 border-[var(--comic-ink)] bg-[var(--comic-track-bg)]"
                : "h-1.5 bg-white/15"
            }`}
          >
            <div
              className={`h-full rounded-full ${isComicInk ? "bg-[var(--comic-ink)]" : "bg-[#EDE2CF]"}`}
              style={{ width: `${volumePercent}%` }}
            />
          </div>
          <input
            type="range"
            min={0}
            max={1}
            step={0.01}
            value={playback.volume}
            onChange={(e) => onVolumeChange(Number(e.target.value))}
            className="player-slider absolute inset-0 w-full h-full m-0"
            aria-label="Volume"
          />
        </div>

        <span
          className={`w-8 text-right text-[11px] tabular-nums ${
            isComicInk ? "font-bold text-[var(--comic-ink)]" : "font-medium text-white/70"
          }`}
        >
          {volumePercent}%
        </span>
      </div>

      {/* Right-Click Context Menu for Currently Playing Song */}
      {contextMenu && currentTrack && (
        <div
          style={{
            left: contextMenu.x,
            bottom: Math.max(12, window.innerHeight - contextMenu.y + 6),
          }}
          onClick={(e) => e.stopPropagation()}
          className="fixed z-50 w-56 py-1.5 rounded-xl bg-slate-900 border border-slate-700/90 shadow-2xl shadow-black/70 text-xs text-slate-100"
        >
          <button
            type="button"
            onClick={() => {
              onEditTrackDetails([currentTrack.path]);
              setContextMenu(null);
            }}
            className="w-full px-3 py-2 flex items-center gap-2.5 text-left hover:bg-slate-800 transition-colors cursor-pointer"
          >
            <Pencil className="w-3.5 h-3.5 text-slate-300" />
            <span>Edit Music Details</span>
          </button>

          <button
            type="button"
            onClick={() => {
              onOpenTrackLyrics(currentTrack.path);
              setContextMenu(null);
            }}
            className="w-full px-3 py-2 flex items-center gap-2.5 text-left hover:bg-slate-800 transition-colors cursor-pointer"
          >
            <Languages className="w-3.5 h-3.5 text-slate-300" />
            <span>Multi-Language Lyrics</span>
          </button>

          <div className="my-1 border-t border-slate-800" />
          <div className="px-3 py-1 text-[10px] font-semibold uppercase tracking-wider text-slate-400">
            Add to Playlist
          </div>

          {playlists.length === 0 ? (
            <div className="px-3 py-1.5 text-[11px] text-slate-500">
              No playlists yet
            </div>
          ) : (
            <div className="max-h-40 overflow-y-auto">
              {playlists.map((pl) => (
                <button
                  key={pl.id}
                  type="button"
                  onClick={() => {
                    onAddToPlaylist(pl.id, [currentTrack.path]);
                    setContextMenu(null);
                  }}
                  className="w-full px-3 py-1.5 flex items-center gap-2 text-left text-slate-200 hover:bg-slate-800 truncate transition-colors cursor-pointer"
                >
                  <ListMusic className="w-3.5 h-3.5 text-teal-400 shrink-0" />
                  <span className="truncate">{pl.name}</span>
                </button>
              ))}
            </div>
          )}

          <div className="my-1 border-t border-slate-800" />
          {newPlaylistOpen ? (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                const trimmed = newPlaylistName.trim();
                if (!trimmed) return;
                onCreatePlaylistAndAdd(trimmed, [currentTrack.path]);
                setContextMenu(null);
                setNewPlaylistOpen(false);
                setNewPlaylistName("");
              }}
              className="px-2.5 py-1.5 flex items-center gap-1.5"
            >
              <input
                type="text"
                autoFocus
                value={newPlaylistName}
                onChange={(e) => setNewPlaylistName(e.target.value)}
                placeholder="Playlist name..."
                className="flex-1 min-w-0 px-2 py-1 rounded bg-slate-950 border border-slate-700 text-xs text-slate-100 focus:outline-none focus:border-teal-400"
              />
              <button
                type="submit"
                className="px-2 py-1 rounded bg-teal-500 text-slate-950 font-semibold hover:bg-teal-400 cursor-pointer"
              >
                Add
              </button>
            </form>
          ) : (
            <button
              type="button"
              onClick={() => setNewPlaylistOpen(true)}
              className="w-full px-3 py-2 flex items-center gap-2.5 text-left text-slate-200 hover:bg-slate-800 transition-colors cursor-pointer"
            >
              <Plus className="w-3.5 h-3.5 text-slate-300" />
              <span>New Playlist...</span>
            </button>
          )}
        </div>
      )}
    </footer>
  );
};
