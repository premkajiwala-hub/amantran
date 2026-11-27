import type { Lang } from "./langs";

export const LANGUAGE_NAMES: Record<Lang, { english: string; native: string }> = {
  en: { english: "English", native: "English" },
  hi: { english: "Hindi", native: "हिन्दी" },
  gu: { english: "Gujarati", native: "ગુજરાતી" },
};

export const LOCALES: Record<Lang, string> = { en: "en-IN", hi: "hi-IN", gu: "gu-IN" };

export function languageLabel(lang: Lang): string {
  const n = LANGUAGE_NAMES[lang];
  return lang === "en" ? n.english : `${n.english} (${n.native})`;
}

/** Formats a YYYY-MM-DD date for display in the given language. */
export function formatDate(isoDate: string, lang: Lang, opts?: Intl.DateTimeFormatOptions): string {
  const [y, m, d] = isoDate.split("-").map(Number);
  const date = new Date(Date.UTC(y, m - 1, d));
  return new Intl.DateTimeFormat(LOCALES[lang], {
    weekday: "long",
    day: "numeric",
    month: "long",
    year: "numeric",
    timeZone: "UTC",
    ...opts,
  }).format(date);
}

/** Formats an HH:MM time for display in the given language. */
export function formatTime(time: string, lang: Lang): string {
  const [h, m] = time.split(":").map(Number);
  const date = new Date(Date.UTC(2000, 0, 1, h, m));
  return new Intl.DateTimeFormat(LOCALES[lang], {
    hour: "numeric",
    minute: "2-digit",
    timeZone: "UTC",
  }).format(date);
}
