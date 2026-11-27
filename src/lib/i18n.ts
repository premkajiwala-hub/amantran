import type { Lang } from "@/db/schema";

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

/** Common Indian wedding functions, with names in Hindi and Gujarati. */
export const FUNCTION_PRESETS: { name: string; hi: string; gu: string }[] = [
  { name: "Ganesh Sthapana", hi: "गणेश स्थापना", gu: "ગણેશ સ્થાપના" },
  { name: "Mehendi", hi: "मेहंदी", gu: "મહેંદી" },
  { name: "Haldi", hi: "हल्दी", gu: "પીઠી" },
  { name: "Mameru", hi: "मामेरा", gu: "મામેરું" },
  { name: "Sangeet", hi: "संगीत संध्या", gu: "સંગીત સંધ્યા" },
  { name: "Garba", hi: "गरबा", gu: "રાસ ગરબા" },
  { name: "Wedding", hi: "शुभ विवाह", gu: "શુભ લગ્ન" },
  { name: "Reception", hi: "स्वागत समारोह", gu: "સ્વાગત સમારંભ" },
];
