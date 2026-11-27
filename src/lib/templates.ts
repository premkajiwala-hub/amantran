import type { Lang } from "./langs";

export const PLACEHOLDERS = [
  { key: "name", label: "Guest's name", example: "Rajeshbhai Patel" },
  { key: "couple", label: "Couple", example: "Rita & Parth" },
  { key: "functions", label: "Their functions", example: "Mehendi, Wedding" },
  { key: "date", label: "First date", example: "20 December 2026" },
  { key: "venue", label: "Venue", example: "Shubh Banquet, Surat" },
  { key: "host", label: "Invited by", example: "Shah family" },
] as const;

export type PlaceholderKey = (typeof PLACEHOLDERS)[number]["key"];
export type MessageVars = Record<PlaceholderKey, string>;

/** Ready-made messages that go with the card photo. Editable in the app. */
export const DEFAULT_TEMPLATES: Record<Lang, string> = {
  en: [
    "Dear {name},",
    "",
    "With the blessings of our elders, we warmly invite you and your family to the wedding of {couple}, starting {date}.",
    "",
    "Your invitation card is attached. We would love to have you with us. 🙏",
    "— {host}",
  ].join("\n"),
  hi: [
    "प्रिय {name},",
    "",
    "बड़ों के आशीर्वाद से, {couple} के शुभ विवाह में {date} से आप सपरिवार सादर आमंत्रित हैं।",
    "",
    "निमंत्रण पत्र साथ में भेज रहे हैं। आपकी उपस्थिति हमारे लिए सौभाग्य होगी। 🙏",
    "— {host}",
  ].join("\n"),
  gu: [
    "પ્રિય {name},",
    "",
    "વડીલોના આશીર્વાદ સાથે, {couple} ના શુભ લગ્ન પ્રસંગે {date} થી આપને સહપરિવાર પધારવા અમારું હાર્દિક આમંત્રણ છે.",
    "",
    "આમંત્રણ પત્રિકા સાથે મોકલી છે. આપની હાજરી અમારા માટે આનંદની વાત હશે. 🙏",
    "— {host}",
  ].join("\n"),
};

/**
 * Fills a template's {placeholders}. Lines left with no words (for example "— " when
 * there's no host line) are removed, and runs of blank lines are collapsed.
 */
export function renderMessage(template: string, vars: Partial<MessageVars>): string {
  const filled = template.replace(/\{([a-z_]+)\}/g, (match, key: string) =>
    key in vars ? (vars[key as PlaceholderKey] ?? "") : match,
  );
  const lines = filled.split("\n").filter((line) => {
    const t = line.trim();
    return t === "" || /[\p{L}\p{N}]/u.test(t);
  });
  return lines
    .join("\n")
    .replace(/\n{3,}/g, "\n\n")
    .trim();
}

export function unknownPlaceholders(template: string): string[] {
  const known = new Set<string>(PLACEHOLDERS.map((p) => p.key));
  return [...template.matchAll(/\{([a-z_]+)\}/g)].map((m) => m[1]).filter((k) => !known.has(k));
}
