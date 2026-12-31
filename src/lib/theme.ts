/**
 * Monochrome Clear Liquid Glass & dark glass surface theme presets.
 * Tuned for smooth 60 FPS rendering on integrated GPUs (blur capped at 16px).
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
  blur: number; // 0 - 100 (mapped to 0 - 16px for iGPU headroom)
  refraction: number; // 0 - 100
  edgeHighlights: number; // 0 - 100
  roundedCorners: number; // 10 - 26 (px)
}

export const GLASS_MODE_PRESETS: Record<GlassMode, Omit<GlassSettings, "roundedCorners">> = {
  clear: {
    mode: "clear",
    transparency: 82,
    blur: 45,
    refraction: 75,
    edgeHighlights: 70,
  },
  default: {
    mode: "default",
    transparency: 60,
    blur: 62,
    refraction: 50,
    edgeHighlights: 55,
  },
  tinted: {
    mode: "tinted",
    transparency: 28,
    blur: 80,
    refraction: 38,
    edgeHighlights: 45,
  },
};

export const DEFAULT_GLASS_SETTINGS: GlassSettings = {
  ...GLASS_MODE_PRESETS.clear,
  roundedCorners: 20,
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
    description: "Floating crystal glass with specular edges",
    canvasHex: "#08090C",
    panelHex: "#14161C",
    accentHex: "#FFFFFF",
    tintRgb: "215, 224, 240",
  },
  {
    id: "pitch-noir",
    name: "Obsidian Glass",
    description: "Deep monochrome black shell with crisp white controls",
    canvasHex: "#060608",
    panelHex: "#111215",
    accentHex: "#FFFFFF",
    tintRgb: "190, 195, 205",
  },
  {
    id: "midnight-slate",
    name: "Midnight Slate",
    description: "Cool slate ambient wash with frosted surfaces",
    canvasHex: "#080B12",
    panelHex: "#111724",
    accentHex: "#E2F1FF",
    tintRgb: "120, 175, 235",
  },
  {
    id: "velvet-dusk",
    name: "Velvet Dusk",
    description: "Soft dusk charcoal with subtle violet tint",
    canvasHex: "#0B0911",
    panelHex: "#161222",
    accentHex: "#EFE6FF",
    tintRgb: "178, 145, 230",
  },
  {
    id: "warm-carbon",
    name: "Warm Carbon",
    description: "Warm graphite glass with champagne highlights",
    canvasHex: "#0D0C0A",
    panelHex: "#181613",
    accentHex: "#F3EADB",
    tintRgb: "214, 199, 174",
  },
] as const;

/**
 * Monochrome-to-warm spectrum bar for the Listening Recap card footer.
 */
export const PITCH_NOIR_SPECTRUM_PALETTE = [
  { name: "Obsidian", hex: "#23252C" },
  { name: "Slate", hex: "#383C47" },
  { name: "Mist", hex: "#6B7080" },
  { name: "Silver", hex: "#9EA4B4" },
  { name: "Pearl", hex: "#D6DAE4" },
  { name: "Rose", hex: "#FF83AC" },
  { name: "Pure", hex: "#FFFFFF" },
] as const;

const STORAGE_KEY = "hamzahxvi_theme_id";
const GLASS_STORAGE_KEY = "hamzahxvi_glass_settings_v2";

const VALID_THEME_IDS = new Set<string>(APP_THEMES.map((t) => t.id));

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

function clampNum(val: unknown, min: number, max: number, fallback: number): number {
  if (typeof val !== "number" || Number.isNaN(val)) return fallback;
  return Math.min(max, Math.max(min, Math.round(val)));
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
      blur: clampNum(parsed.blur, 0, 100, DEFAULT_GLASS_SETTINGS.blur),
      refraction: clampNum(parsed.refraction, 0, 100, DEFAULT_GLASS_SETTINGS.refraction),
      edgeHighlights: clampNum(
        parsed.edgeHighlights,
        0,
        100,
        DEFAULT_GLASS_SETTINGS.edgeHighlights
      ),
      roundedCorners: clampNum(
        parsed.roundedCorners,
        10,
        26,
        DEFAULT_GLASS_SETTINGS.roundedCorners
      ),
    };
  } catch {
    return { ...DEFAULT_GLASS_SETTINGS };
  }
}

export function applyTheme(id: AppThemeId = DEFAULT_THEME_ID) {
  const canonical = coerceThemeId(id);
  document.documentElement.setAttribute("data-theme", canonical);
  localStorage.setItem(STORAGE_KEY, canonical);
  applyGlassSettings(loadGlassSettings(), canonical);
}

/**
 * Maps slider percentages to GPU-friendly CSS variables.
 * Blur is strictly capped at 16px so integrated GPUs stay locked at 60 FPS.
 */
export function applyGlassSettings(
  settings: GlassSettings,
  activeThemeId?: AppThemeId
) {
  const theme =
    APP_THEMES.find((t) => t.id === (activeThemeId ?? loadSavedTheme())) ??
    APP_THEMES[0];
  const root = document.documentElement.style;

  // Higher transparency = lower fill opacity
  const opacityFactor = 1 - settings.transparency / 100;
  const panelAlpha =
    settings.mode === "clear"
      ? 0.24 + opacityFactor * 0.42
      : settings.mode === "tinted"
      ? 0.36 + opacityFactor * 0.44
      : 0.34 + opacityFactor * 0.42;

  const dockAlpha = Math.min(0.84, Math.max(0.66, 0.68 + opacityFactor * 0.16));
  const cardAlpha =
    settings.mode === "clear"
      ? 0.04 + opacityFactor * 0.055
      : settings.mode === "tinted"
      ? 0.075 + opacityFactor * 0.075
      : 0.055 + opacityFactor * 0.065;

  // Cap effective backdrop blur at 16px for integrated GPU performance
  const effectiveBlurPx = Math.round((settings.blur / 100) * 16 * 10) / 10;
  const topRimAlpha = 0.06 + (settings.edgeHighlights / 100) * 0.22;
  const bottomRimAlpha = 0.02 + (settings.edgeHighlights / 100) * 0.08;
  const outerBorderAlpha = 0.06 + (settings.edgeHighlights / 100) * 0.11;
  const sheenAlpha = (settings.refraction / 100) * 0.14;
  const tintWash = settings.mode === "tinted" ? 0.13 : settings.mode === "clear" ? 0.035 : 0.055;

  root.setProperty("--glass-blur", `${effectiveBlurPx}px`);
  root.setProperty("--glass-radius", `${settings.roundedCorners}px`);
  root.setProperty("--glass-edge-top", `rgba(255, 255, 255, ${topRimAlpha.toFixed(3)})`);
  root.setProperty("--glass-edge-bottom", `rgba(255, 255, 255, ${bottomRimAlpha.toFixed(3)})`);
  root.setProperty("--glass-border", `rgba(255, 255, 255, ${outerBorderAlpha.toFixed(3)})`);
  root.setProperty("--glass-sheen", `rgba(255, 255, 255, ${sheenAlpha.toFixed(3)})`);
  root.setProperty(
    "--glass-island-bg",
    `linear-gradient(180deg, rgba(${theme.tintRgb}, ${tintWash.toFixed(3)}) 0%, rgba(15, 17, 23, ${panelAlpha.toFixed(3)}) 100%)`
  );
  root.setProperty(
    "--glass-dock-bg",
    `linear-gradient(180deg, rgba(255, 255, 255, 0.10) 0%, rgba(255, 255, 255, 0.02) 100%), rgba(16, 18, 22, ${dockAlpha.toFixed(3)})`
  );
  root.setProperty(
    "--glass-card-bg",
    settings.mode === "tinted"
      ? `rgba(${theme.tintRgb}, ${(cardAlpha + 0.02).toFixed(3)})`
      : `rgba(255, 255, 255, ${cardAlpha.toFixed(3)})`
  );
  root.setProperty("--glass-tint-rgb", theme.tintRgb);

  try {
    localStorage.setItem(GLASS_STORAGE_KEY, JSON.stringify(settings));
  } catch {
    // Ignore storage quota errors
  }
}
