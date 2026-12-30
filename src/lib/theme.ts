/**
 * Canonical single monochrome dark theme ("pitch-noir"):
 * Pure black canvas (#000000), flat dark panels (#121212), elevated cards (#1F1F1F),
 * hairline borders, high-contrast light text, and emerald active accent (#1ED760).
 */
export type AppThemeId = "pitch-noir";

export const DEFAULT_THEME_ID: AppThemeId = "pitch-noir";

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

/**
 * Coerces any legacy saved theme ID to the canonical "pitch-noir" theme
 * without breaking persisted state or LAN sync.
 */
export function coerceThemeId(_id?: string | null): AppThemeId {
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
