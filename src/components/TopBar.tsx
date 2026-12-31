import React, { useMemo } from "react";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { ChevronLeft, ChevronRight, Music2 } from "lucide-react";

import type { Track } from "../types/music";
import {
  GlassBadge,
  GlassButtonGroup,
  GlassButtonGroupItem,
  GlassButtonGroupSeparator,
} from "@/components/liquid-glass";
import {
  GlassSearch,
  type GlassSearchLayer,
} from "@/components/liquid-glass/glass-search";

interface TopBarProps {
  title: string;
  subtitle: string;
  canGoBack: boolean;
  canGoForward: boolean;
  onGoBack: () => void;
  onGoForward: () => void;
  searchQuery: string;
  onSearchChange: (q: string) => void;
  onSubmitLink?: (url: string) => void;
  tracks?: Track[];
  onPlaySearchTrack?: (track: Track) => void;
  selectedCount: number;
}

export const TopBar: React.FC<TopBarProps> = ({
  canGoBack,
  canGoForward,
  onGoBack,
  onGoForward,
  onSearchChange,
  onSubmitLink,
  tracks = [],
  onPlaySearchTrack,
  selectedCount,
}) => {
  const handleDoubleClickDrag = () => {
    getCurrentWindow().toggleMaximize().catch(() => {});
  };

  const trackByPath = useMemo(() => {
    const map = new Map<string, Track>();
    for (const t of tracks) map.set(t.path, t);
    return map;
  }, [tracks]);

  const searchLayers: GlassSearchLayer[] = useMemo(
    () => [
      {
        value: "songs",
        label: "Songs",
        icon: <Music2 className="w-4 h-4" />,
        items: tracks.slice(0, 200).map((t) => ({
          value: t.path,
          label: t.title,
          description: t.artist,
          keywords: [t.artist, t.album, t.genre ?? ""].filter(Boolean),
        })),
      },
    ],
    [tracks]
  );

  return (
    <header className="pointer-events-none absolute top-0 left-0 right-0 z-30 h-12 pt-0 px-0 flex items-center justify-between gap-3 select-none">
      {/* Left: WebGL2 Liquid Glass Back / Forward Button Group */}
      <div
        data-tauri-drag-region
        onDoubleClick={handleDoubleClickDrag}
        className="pointer-events-auto flex-1 h-full flex items-center gap-2.5 min-w-0"
      >
        <GlassButtonGroup size="md" aria-label="History navigation">
          <GlassButtonGroupItem
            disabled={!canGoBack}
            onClick={onGoBack}
            aria-label="Go back"
            className="!px-2.5"
          >
            <ChevronLeft className="w-4 h-4" />
          </GlassButtonGroupItem>
          <GlassButtonGroupSeparator />
          <GlassButtonGroupItem
            disabled={!canGoForward}
            onClick={onGoForward}
            aria-label="Go forward"
            className="!px-2.5"
          >
            <ChevronRight className="w-4 h-4" />
          </GlassButtonGroupItem>
        </GlassButtonGroup>

        {selectedCount > 1 && (
          <GlassBadge className="bg-white/20 text-white text-[11px] font-semibold">
            {`${selectedCount} selected`}
          </GlassBadge>
        )}
      </div>

      {/* Center: WebGL2 Liquid Glass Search Field */}
      <div className="pointer-events-auto relative w-full max-w-[400px] flex items-center">
        <GlassSearch
          label="Search library"
          placeholder="Search songs, artists, or paste a link"
          layers={searchLayers}
          layersAfter={4000}
          className="w-full"
          onQueryChange={(q) => {
            const trimmed = q.trim();
            if (/^https?:\/\//i.test(trimmed) && onSubmitLink) {
              onSubmitLink(trimmed);
              return;
            }
            onSearchChange(q);
          }}
          onAction={(item) => {
            const target = trackByPath.get(item.value);
            if (target && onPlaySearchTrack) {
              onPlaySearchTrack(target);
            }
          }}
        />
      </div>

      {/* Right: Open Drag Spacer */}
      <div
        data-tauri-drag-region
        onDoubleClick={handleDoubleClickDrag}
        className="pointer-events-auto flex-1 h-full min-w-[16px]"
      />
    </header>
  );
};
