import type { Lang, NameStyle } from "@/db/schema";
import { buildFormalLine, buildGreetingName, type NameParts } from "./names";

export type HouseholdNameFields = NameParts & {
  overrideLine: string | null;
  greetingOverride: string | null;
  nativeLine: string | null;
  nativeGreeting: string | null;
  language: Lang | null;
};

export type GroupStyle = {
  nameStyle: NameStyle;
  customPattern: string | null;
  language: Lang | null;
} | null;

export function effectiveLanguage(
  h: { language: Lang | null },
  group: GroupStyle,
  eventDefault: Lang,
): Lang {
  return h.language ?? group?.language ?? eventDefault;
}

/** The line printed on the card and invitation page, in the household's language. */
export function formalLineFor(h: HouseholdNameFields, group: GroupStyle, lang: Lang): string {
  if (lang !== "en" && h.nativeLine) return h.nativeLine;
  if (h.overrideLine) return h.overrideLine;
  return buildFormalLine(h, group?.nameStyle ?? "formal", group?.customPattern);
}

/** The name after "Dear" in the WhatsApp message, in the household's language. */
export function greetingFor(h: HouseholdNameFields, group: GroupStyle, lang: Lang): string {
  if (lang !== "en" && h.nativeGreeting) return h.nativeGreeting;
  if (h.greetingOverride) return h.greetingOverride;
  return buildGreetingName(h, group?.nameStyle ?? "formal");
}

/** True when a Hindi or Gujarati household still shows a name in English letters. */
export function missingNativeName(h: HouseholdNameFields, lang: Lang): boolean {
  return lang !== "en" && !h.nativeLine;
}
