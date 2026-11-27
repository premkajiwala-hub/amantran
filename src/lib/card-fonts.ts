import {
  Baloo_2,
  Baloo_Bhai_2,
  Cormorant_Garamond,
  Great_Vibes,
  Hind_Vadodara,
  Kalam,
  Mukta,
  Mukta_Vaani,
  Noto_Serif_Devanagari,
  Noto_Serif_Gujarati,
  Playfair_Display,
  Rasa,
  Tiro_Devanagari_Hindi,
  Yatra_One,
} from "next/font/google";
import type { Lang } from "./langs";

const playfair = Playfair_Display({ subsets: ["latin"], weight: ["600"], display: "swap" });
const cormorant = Cormorant_Garamond({ subsets: ["latin"], weight: ["600"], display: "swap" });
const greatVibes = Great_Vibes({ subsets: ["latin"], weight: ["400"], display: "swap" });
const notoSerifGu = Noto_Serif_Gujarati({ subsets: ["gujarati", "latin"], weight: ["600"], display: "swap" });
const rasa = Rasa({ subsets: ["gujarati", "latin"], weight: ["600"], display: "swap" });
const hindVadodara = Hind_Vadodara({ subsets: ["gujarati", "latin"], weight: ["600"], display: "swap" });
const muktaVaani = Mukta_Vaani({ subsets: ["gujarati", "latin"], weight: ["600"], display: "swap" });
const balooBhai = Baloo_Bhai_2({ subsets: ["gujarati", "latin"], weight: ["600"], display: "swap" });
const notoSerifDeva = Noto_Serif_Devanagari({ subsets: ["devanagari", "latin"], weight: ["600"], display: "swap" });
const tiroDeva = Tiro_Devanagari_Hindi({ subsets: ["devanagari", "latin"], weight: ["400"], display: "swap" });
const yatra = Yatra_One({ subsets: ["devanagari", "latin"], weight: ["400"], display: "swap" });
const kalam = Kalam({ subsets: ["devanagari", "latin"], weight: ["700"], display: "swap" });
const mukta = Mukta({ subsets: ["devanagari", "latin"], weight: ["600"], display: "swap" });
const baloo2 = Baloo_2({ subsets: ["devanagari", "latin"], weight: ["600"], display: "swap" });

export type CardFont = {
  key: string;
  label: string;
  family: string;
  weight: number;
  className: string;
  /** Which script it's offered for: en = Latin, hi = Devanagari, gu = Gujarati. */
  script: Lang;
};

const f = (
  key: string,
  label: string,
  font: { style: { fontFamily: string }; className: string },
  weight: number,
  script: Lang,
): CardFont => ({ key, label, family: font.style.fontFamily, weight, className: font.className, script });

export const CARD_FONTS: CardFont[] = [
  f("playfair", "Playfair Display", playfair, 600, "en"),
  f("cormorant", "Cormorant Garamond", cormorant, 600, "en"),
  f("great-vibes", "Great Vibes (script)", greatVibes, 400, "en"),
  f("noto-serif-gu", "Noto Serif Gujarati", notoSerifGu, 600, "gu"),
  f("rasa", "Rasa", rasa, 600, "gu"),
  // Hind Vadodara and Baloo Bhai draw some joined letters (ગ્ન) as half-forms.
  f("mukta-vaani", "Mukta Vaani", muktaVaani, 600, "gu"),
  f("hind-vadodara", "Hind Vadodara (simpler joins)", hindVadodara, 600, "gu"),
  f("baloo-bhai", "Baloo Bhai (simpler joins)", balooBhai, 600, "gu"),
  f("tiro-deva", "Tiro Devanagari", tiroDeva, 400, "hi"),
  f("noto-serif-deva", "Noto Serif Devanagari", notoSerifDeva, 600, "hi"),
  f("yatra", "Yatra One", yatra, 400, "hi"),
  f("kalam", "Kalam (handwritten)", kalam, 700, "hi"),
  f("mukta", "Mukta", mukta, 600, "hi"),
  f("baloo-2", "Baloo 2", baloo2, 600, "hi"),
];

export const DEFAULT_FONTS: Record<Lang, string> = {
  en: "playfair",
  hi: "tiro-deva",
  gu: "noto-serif-gu",
};

export function fontByKey(key: string | undefined, script: Lang): CardFont {
  return (
    CARD_FONTS.find((x) => x.key === key) ??
    CARD_FONTS.find((x) => x.key === DEFAULT_FONTS[script])!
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
