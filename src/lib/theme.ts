export type OldMoneyThemeId =
  | "frosted-glass"
  | "gradient-onyx-charcoal"
  | "gradient-yacht-ivy"
  | "gradient-estate-tweed"
  | "glacial-cadence"
  | "comic-ink-light"
  | "comic-ink-dark";

export type ThemeCategory = "dynamic" | "gradient" | "comic";

export interface OldMoneyThemeOption {
  id: OldMoneyThemeId;
  label: string;
  subtitle?: string;
  category: ThemeCategory;
  swatch: string;
  isLight: boolean;
}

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
  {
    id: "frosted-glass",
    label: "Frosted Glass",
    subtitle: "Lit by current cover",
    category: "dynamic",
    swatch:
      "linear-gradient(135deg, #3b82f6 0%, #a855f7 45%, #ec4899 78%, #f59e0b 100%)",
    isLight: false,
  },
  {
    id: "gradient-onyx-charcoal",
    label: "Onyx & Charcoal",
    subtitle: "Smooth Gradient · Option 1",
    category: "gradient",
    swatch: "linear-gradient(135deg, #060709 0%, #1d212b 52%, #343b4a 100%)",
    isLight: false,
  },
  {
    id: "gradient-yacht-ivy",
    label: "Yacht Club & Ivy",
    subtitle: "Smooth Gradient · Option 2",
    category: "gradient",
    swatch: "linear-gradient(135deg, #0b1e38 0%, #123b4f 52%, #1d4d3e 100%)",
    isLight: false,
  },
  {
    id: "gradient-estate-tweed",
    label: "Estate & Tweed",
    subtitle: "Smooth Gradient · Option 3",
    category: "gradient",
    swatch: "linear-gradient(135deg, #1f1710 0%, #3a2b1d 52%, #3c3a25 100%)",
    isLight: false,
  },
  {
    id: "glacial-cadence",
    label: "Glacial Cadence",
    subtitle: "Midnight Navy · Ice & Gold",
    category: "gradient",
    swatch: "linear-gradient(135deg, #0B121E 0%, #162338 48%, #88CCF1 78%, #C8B282 100%)",
    isLight: false,
  },
  {
    id: "comic-ink-light",
    label: "Comic Ink Light",
    subtitle: "Monochrome Comic Panel · Light",
    category: "comic",
    swatch: "linear-gradient(135deg, #F7F7F7 0%, #F7F7F7 52%, #111111 52%, #111111 100%)",
    isLight: true,
  },
  {
    id: "comic-ink-dark",
    label: "Comic Ink Dark",
    subtitle: "Monochrome Comic Panel · Dark",
    category: "comic",
    swatch: "linear-gradient(135deg, #121212 0%, #121212 52%, #F2F2F2 52%, #F2F2F2 100%)",
    isLight: false,
  },
];

export function isFrostedGlassTheme(id: OldMoneyThemeId): boolean {
  return id === "frosted-glass";
}

export function isComicInkTheme(id?: OldMoneyThemeId): boolean {
  return id === "comic-ink-light" || id === "comic-ink-dark";
}

export function isGlacialCadenceTheme(id?: OldMoneyThemeId): boolean {
  return id === "glacial-cadence";
}

export function isRichBackdropTheme(id: OldMoneyThemeId): boolean {
  return (
    id === "frosted-glass" ||
    id === "gradient-onyx-charcoal" ||
    id === "gradient-yacht-ivy" ||
    id === "gradient-estate-tweed" ||
    id === "glacial-cadence"
  );
}

const STORAGE_KEY = "hamzahxvi_theme_id";

export function loadSavedTheme(): OldMoneyThemeId {
  const saved = localStorage.getItem(STORAGE_KEY) as OldMoneyThemeId | null;
  if (saved && OLD_MONEY_THEMES.some((t) => t.id === saved)) {
    return saved;
  }
  return "gradient-onyx-charcoal";
}

export function applyTheme(id: OldMoneyThemeId) {
  document.documentElement.setAttribute("data-theme", id);
  localStorage.setItem(STORAGE_KEY, id);
}
