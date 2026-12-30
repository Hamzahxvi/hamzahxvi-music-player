/**
 * Lightweight dark glass / surface theme presets for hamzahxvi music player.
 * All presets avoid full-viewport blur passes so integrated GPUs stay smooth.
 */
export type AppThemeId =
  | "pitch-noir"
  | "midnight-slate"
  | "velvet-dusk"
  | "warm-carbon";

export const DEFAULT_THEME_ID: AppThemeId = "pitch-noir";

export interface AppThemeOption {
  id: AppThemeId;
  name: string;
  description: string;
  canvasHex: string;
  panelHex: string;
  accentHex: string;
}

export const APP_THEMES: readonly AppThemeOption[] = [
  {
    id: "pitch-noir",
    name: "Obsidian Glass",
    description: "Pure obsidian shell with emerald accent",
    canvasHex: "#08090B",
    panelHex: "#111317",
    accentHex: "#1ED760",
  },
  {
    id: "midnight-slate",
    name: "Midnight Slate",
    description: "Deep slate tint with ice-blue accent",
    canvasHex: "#080B12",
    panelHex: "#101622",
    accentHex: "#38BDF8",
  },
  {
    id: "velvet-dusk",
    name: "Velvet Dusk",
    description: "Charcoal-violet surface with lilac accent",
    canvasHex: "#0B0911",
    panelHex: "#151220",
    accentHex: "#C084FC",
  },
  {
    id: "warm-carbon",
    name: "Warm Carbon",
    description: "Warm graphite shell with champagne accent",
    canvasHex: "#0D0C0A",
    panelHex: "#171512",
    accentHex: "#D6C7AE",
  },
] as const;

/**
 * Accent bar spectrum for the Weekly Recap footer bar.
 */
export const PITCH_NOIR_SPECTRUM_PALETTE = [
  { name: "Card", hex: "#1F1F1F" },
  { name: "Border", hex: "#2E2E34" },
  { name: "Faint", hex: "#9896AF" },
  { name: "Muted", hex: "#B9B7CB" },
  { name: "Accent", hex: "#C0ADFF" },
  { name: "Pink", hex: "#FF83AC" },
  { name: "Green", hex: "#1ED760" },
] as const;

const STORAGE_KEY = "hamzahxvi_theme_id";

const VALID_THEME_IDS = new Set<string>(APP_THEMES.map((t) => t.id));

/**
 * Coerces any legacy saved theme ID to a supported theme (defaulting to "pitch-noir")
 * without breaking persisted state or LAN sync.
 */
export function coerceThemeId(id?: string | null): AppThemeId {
  if (id && VALID_THEME_IDS.has(id)) {
    return id as AppThemeId;
  }
  return DEFAULT_THEME_ID;
}

export function loadSavedTheme(): AppThemeId {
  const coerced = coerceThemeId(localStorage.getItem(STORAGE_KEY));
  localStorage.setItem(STORAGE_KEY, coerced);
  return coerced;
}

export function applyTheme(id: AppThemeId = DEFAULT_THEME_ID) {
  const canonical = coerceThemeId(id);
  document.documentElement.setAttribute("data-theme", canonical);
  localStorage.setItem(STORAGE_KEY, canonical);
}
