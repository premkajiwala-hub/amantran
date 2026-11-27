import "@fontsource/playfair-display/600.css";
import "@fontsource/cormorant-garamond/600.css";
import "@fontsource/noto-serif-gujarati/600.css";
import "@fontsource/rasa/600.css";
import "@fontsource/mukta-vaani/600.css";
import "@fontsource/tiro-devanagari-hindi/400.css";
import "@fontsource/noto-serif-devanagari/600.css";
import "@fontsource/mukta/600.css";
import type { Lang } from "./langs";

export type CardFont = {
  key: string;
  label: string;
  family: string;
  weight: number;
  /** Which script it's offered for: en = Latin, hi = Devanagari, gu = Gujarati. */
  script: Lang;
};

/** Fonts are bundled with the app, so cards render offline. */
export const CARD_FONTS: CardFont[] = [
  { key: "playfair", label: "Playfair Display", family: '"Playfair Display"', weight: 600, script: "en" },
  { key: "cormorant", label: "Cormorant Garamond", family: '"Cormorant Garamond"', weight: 600, script: "en" },
  { key: "noto-serif-gu", label: "Noto Serif Gujarati", family: '"Noto Serif Gujarati"', weight: 600, script: "gu" },
  { key: "rasa", label: "Rasa", family: '"Rasa"', weight: 600, script: "gu" },
  { key: "mukta-vaani", label: "Mukta Vaani", family: '"Mukta Vaani"', weight: 600, script: "gu" },
  { key: "tiro-deva", label: "Tiro Devanagari", family: '"Tiro Devanagari Hindi"', weight: 400, script: "hi" },
  { key: "noto-serif-deva", label: "Noto Serif Devanagari", family: '"Noto Serif Devanagari"', weight: 600, script: "hi" },
  { key: "mukta", label: "Mukta", family: '"Mukta"', weight: 600, script: "hi" },
];

export const DEFAULT_FONTS: Record<Lang, string> = {
  en: "playfair",
  hi: "tiro-deva",
  gu: "noto-serif-gu",
};

export function fontByKey(key: string | undefined, script: Lang): CardFont {
  return (
    CARD_FONTS.find((f) => f.key === key) ?? CARD_FONTS.find((f) => f.key === DEFAULT_FONTS[script])!
  );
}

const GUJARATI = /[઀-૿]/;
const DEVANAGARI = /[ऀ-ॿ]/;

/** The script a piece of text is written in, which decides the font used to draw it. */
export function scriptOf(text: string): Lang {
  if (GUJARATI.test(text)) return "gu";
  if (DEVANAGARI.test(text)) return "hi";
  return "en";
}
