/**
 * Clear Liquid Glass & dark glass surface theme presets for hamzahxvi music player.
 * Tuned for smooth 60 FPS rendering on integrated GPUs.
 */
export type AppThemeId =
  | "clear-glass"
  | "pitch-noir"
  | "midnight-slate"
  | "velvet-dusk"
  | "warm-carbon";

export const DEFAULT_THEME_ID: AppThemeId = "clear-glass";

export type GlassMode = "clear" | "default" | "tinted";

export interface GlassSettings {
  mode: GlassMode;
  transparency: number; // 0 - 100
  blur: number; // 0 - 24 (px)
  refraction: number; // 0 - 100
  edgeHighlights: number; // 0 - 100
  roundedCorners: number; // 6 - 22 (px)
}

export const DEFAULT_GLASS_SETTINGS: GlassSettings = {
  mode: "clear",
  transparency: 62,
  blur: 14,
  refraction: 55,
  edgeHighlights: 72,
  roundedCorners: 14,
};

export interface AppThemeOption {
  id: AppThemeId;
  name: string;
  description: string;
  canvasHex: string;
  panelHex: string;
  accentHex: string;
  tintRgb: string;
}

export const APP_THEMES: readonly AppThemeOption[] = [
  {
    id: "clear-glass",
    name: "Clear Liquid Glass",
    description: "Translucent crystal glass with specular edge highlights",
    canvasHex: "#07090D",
    panelHex: "#12161E",
    accentHex: "#1ED760",
    tintRgb: "210, 228, 255",
  },
  {
    id: "pitch-noir",
    name: "Obsidian Glass",
    description: "Pure obsidian shell with emerald accent",
    canvasHex: "#08090B",
    panelHex: "#111317",
    accentHex: "#1ED760",
    tintRgb: "30, 215, 96",
  },
  {
    id: "midnight-slate",
    name: "Midnight Slate",
    description: "Deep slate tint with ice-blue accent",
    canvasHex: "#080B12",
    panelHex: "#101622",
    accentHex: "#38BDF8",
    tintRgb: "56, 189, 248",
  },
  {
    id: "velvet-dusk",
    name: "Velvet Dusk",
    description: "Charcoal-violet surface with lilac accent",
    canvasHex: "#0B0911",
    panelHex: "#151220",
    accentHex: "#C084FC",
    tintRgb: "192, 132, 252",
  },
  {
    id: "warm-carbon",
    name: "Warm Carbon",
    description: "Warm graphite shell with champagne accent",
    canvasHex: "#0D0C0A",
    panelHex: "#171512",
    accentHex: "#D6C7AE",
    tintRgb: "214, 199, 174",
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
const GLASS_STORAGE_KEY = "hamzahxvi_glass_settings_v1";

const VALID_THEME_IDS = new Set<string>(APP_THEMES.map((t) => t.id));

/**
 * Coerces any legacy saved theme ID to a supported theme (defaulting to "clear-glass")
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

export function loadGlassSettings(): GlassSettings {
  try {
    const raw = localStorage.getItem(GLASS_STORAGE_KEY);
    if (!raw) return { ...DEFAULT_GLASS_SETTINGS };
    const parsed = JSON.parse(raw) as Partial<GlassSettings>;
    const mode: GlassMode =
      parsed.mode === "clear" || parsed.mode === "default" || parsed.mode === "tinted"
        ? parsed.mode
        : DEFAULT_GLASS_SETTINGS.mode;
    return {
      mode,
      transparency: clampNum(parsed.transparency, 0, 100, DEFAULT_GLASS_SETTINGS.transparency),
      blur: clampNum(parsed.blur, 0, 24, DEFAULT_GLASS_SETTINGS.blur),
      refraction: clampNum(parsed.refraction, 0, 100, DEFAULT_GLASS_SETTINGS.refraction),
      edgeHighlights: clampNum(
        parsed.edgeHighlights,
        0,
        100,
        DEFAULT_GLASS_SETTINGS.edgeHighlights
      ),
      roundedCorners: clampNum(
        parsed.roundedCorners,
        6,
        22,
        DEFAULT_GLASS_SETTINGS.roundedCorners
      ),
    };
  } catch {
    return { ...DEFAULT_GLASS_SETTINGS };
  }
}

function clampNum(val: unknown, min: number, max: number, fallback: number): number {
  if (typeof val !== "number" || Number.isNaN(val)) return fallback;
  return Math.min(max, Math.max(min, Math.round(val)));
}

export function applyTheme(id: AppThemeId = DEFAULT_THEME_ID) {
  const canonical = coerceThemeId(id);
  document.documentElement.setAttribute("data-theme", canonical);
  localStorage.setItem(STORAGE_KEY, canonical);
  applyGlassSettings(loadGlassSettings(), canonical);
}

export function applyGlassSettings(
  settings: GlassSettings,
  activeThemeId?: AppThemeId
) {
  const theme =
    APP_THEMES.find((t) => t.id === (activeThemeId ?? loadSavedTheme())) ??
    APP_THEMES[0];
  const root = document.documentElement.style;

  // Higher transparency = lower surface opacity (more see-through)
  const tFactor = 1 - settings.transparency / 100; // 0 = ultra-clear, 1 = opaque
  const basePanelAlpha =
    settings.mode === "clear"
      ? 0.24 + tFactor * 0.42
      : settings.mode === "tinted"
      ? 0.34 + tFactor * 0.44
      : 0.48 + tFactor * 0.42;

  const baseCardAlpha =
    settings.mode === "clear"
      ? 0.045 + tFactor * 0.06
      : settings.mode === "tinted"
      ? 0.075 + tFactor * 0.08
      : 0.06 + tFactor * 0.07;

  const blurPx = Math.min(24, Math.max(0, settings.blur));
  const edgeAlpha = (settings.edgeHighlights / 100) * 0.3;
  const borderAlpha = 0.07 + (settings.edgeHighlights / 100) * 0.12;
  const sheenAlpha = (settings.refraction / 100) * 0.16;
  const tintAlpha = settings.mode === "tinted" ? 0.12 : settings.mode === "clear" ? 0.04 : 0.02;

  root.setProperty("--glass-blur", `${blurPx}px`);
  root.setProperty("--glass-radius", `${settings.roundedCorners}px`);
  root.setProperty("--glass-edge", `rgba(255, 255, 255, ${edgeAlpha.toFixed(3)})`);
  root.setProperty("--glass-border", `rgba(255, 255, 255, ${borderAlpha.toFixed(3)})`);
  root.setProperty("--glass-sheen", `rgba(255, 255, 255, ${sheenAlpha.toFixed(3)})`);
  root.setProperty(
    "--glass-panel-bg",
    settings.mode === "tinted"
      ? `linear-gradient(180deg, rgba(${theme.tintRgb}, ${tintAlpha.toFixed(3)}) 0%, rgba(12, 15, 22, ${basePanelAlpha.toFixed(3)}) 100%)`
      : `rgba(14, 17, 23, ${basePanelAlpha.toFixed(3)})`
  );
  root.setProperty(
    "--glass-card-bg",
    settings.mode === "tinted"
      ? `rgba(${theme.tintRgb}, ${(baseCardAlpha + 0.03).toFixed(3)})`
      : `rgba(255, 255, 255, ${baseCardAlpha.toFixed(3)})`
  );
  root.setProperty("--glass-tint-rgb", theme.tintRgb);
  root.setProperty("--glass-mode", settings.mode);

  try {
    localStorage.setItem(GLASS_STORAGE_KEY, JSON.stringify(settings));
  } catch {
    // Ignore storage quota errors
  }
}
