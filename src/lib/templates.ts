import type { Lang } from "./langs";

export const PLACEHOLDERS = [
  { key: "greeting_name", label: "Greeting name", example: "Rajeshbhai" },
  { key: "formal_line", label: "Full name line", example: "Shri Rajeshbhai Patel & Family" },
  { key: "couple", label: "Couple", example: "Rita & Parth" },
  { key: "hosts", label: "Invited by", example: "Shah family" },
  { key: "functions", label: "Their functions", example: "Mehendi, Wedding" },
  { key: "first_date", label: "First date", example: "Saturday, 19 December 2026" },
  { key: "invite_link", label: "Invitation link", example: "https://amantran.example/i/…" },
] as const;

export type PlaceholderKey = (typeof PLACEHOLDERS)[number]["key"];
export type MessageVars = Record<PlaceholderKey, string>;

/** Ready-made messages. Hosts can edit them per language and per group. */
export const DEFAULT_TEMPLATES: Record<Lang, string> = {
  en: [
    "Dear {greeting_name},",
    "",
    "With the blessings of our elders, we warmly invite you and your family to the wedding of {couple}, starting {first_date}.",
    "",
    "Your personal invitation, with all the details and RSVP: {invite_link}",
    "",
    "We would love to have you with us. 🙏",
    "— {hosts}",
  ].join("\n"),
  hi: [
    "प्रिय {greeting_name},",
    "",
    "बड़ों के आशीर्वाद से, {couple} के शुभ विवाह में {first_date} से आप सपरिवार सादर आमंत्रित हैं।",
    "",
    "आपका व्यक्तिगत निमंत्रण, सभी कार्यक्रमों की जानकारी और RSVP: {invite_link}",
    "",
    "आपकी उपस्थिति हमारे लिए सौभाग्य होगी। 🙏",
    "— {hosts}",
  ].join("\n"),
  gu: [
    "પ્રિય {greeting_name},",
    "",
    "વડીલોના આશીર્વાદ સાથે, {couple} ના શુભ લગ્ન પ્રસંગે {first_date} થી આપને સહપરિવાર પધારવા અમારું હાર્દિક આમંત્રણ છે.",
    "",
    "આપનું વ્યક્તિગત આમંત્રણ, બધા પ્રસંગોની વિગતો અને RSVP: {invite_link}",
    "",
    "આપની હાજરી અમારા માટે આનંદની વાત હશે. 🙏",
    "— {hosts}",
  ].join("\n"),
};

/**
 * Fills a template's {placeholders}. Lines that end up with no words (for example
 * "— " when there's no host line) are removed, and blank lines are collapsed.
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

export function missingPlaceholders(template: string): PlaceholderKey[] {
  return template.includes("{invite_link}") ? [] : ["invite_link"];
}

export function unknownPlaceholders(template: string): string[] {
  const known = new Set<string>(PLACEHOLDERS.map((p) => p.key));
  return [...template.matchAll(/\{([a-z_]+)\}/g)].map((m) => m[1]).filter((k) => !known.has(k));
}

/** wa.me links get unreliable when very long; Gujarati and Hindi letters take 9 URL characters each. */
export const MAX_ENCODED_LENGTH = 4000;
