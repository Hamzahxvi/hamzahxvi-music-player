export type OldMoneyThemeId =
  | "black"
  | "white"
  | "light-grey"
  | "beige"
  | "khaki"
  | "dark-green"
  | "navy-blue"
  | "maroon";

export interface OldMoneyThemeOption {
  id: OldMoneyThemeId;
  label: string;
  swatch: string;
  isLight: boolean;
}

/**
 * Recommended 7-Color Old Money Sequence (Ordered by Luminance):
 * White, Light Grey, Beige, Khaki, Dark Green, Navy Blue, Maroon
 */
export const OLD_MONEY_7_PALETTE = [
  { name: "White", hex: "#F5F5F2" },
  { name: "Light Grey", hex: "#C4C4BE" },
  { name: "Beige", hex: "#D6C7AE" },
  { name: "Khaki", hex: "#9E9173" },
  { name: "Dark Green", hex: "#2F5947" },
  { name: "Navy Blue", hex: "#263B59" },
  { name: "Maroon", hex: "#6B2737" },
] as const;

export const OLD_MONEY_THEMES: OldMoneyThemeOption[] = [
  { id: "black", label: "Pure Black", swatch: "#000000", isLight: false },
  { id: "white", label: "White", swatch: "#F5F5F2", isLight: true },
  { id: "light-grey", label: "Light Grey", swatch: "#C4C4BE", isLight: true },
  { id: "beige", label: "Beige", swatch: "#D6C7AE", isLight: true },
  { id: "khaki", label: "Khaki", swatch: "#9E9173", isLight: false },
  { id: "dark-green", label: "Dark Green", swatch: "#2F5947", isLight: false },
  { id: "navy-blue", label: "Navy Blue", swatch: "#263B59", isLight: false },
  { id: "maroon", label: "Maroon", swatch: "#6B2737", isLight: false },
];

const STORAGE_KEY = "hamzahxvi_theme_id";

export function loadSavedTheme(): OldMoneyThemeId {
  const saved = localStorage.getItem(STORAGE_KEY) as OldMoneyThemeId | null;
  if (saved && OLD_MONEY_THEMES.some((t) => t.id === saved)) {
    return saved;
  }
  return "black";
}

export function applyTheme(id: OldMoneyThemeId) {
  document.documentElement.setAttribute("data-theme", id);
  localStorage.setItem(STORAGE_KEY, id);
}
