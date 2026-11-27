export const LANGS = ["en", "hi", "gu"] as const;
export type Lang = (typeof LANGS)[number];
export type NativeLang = Exclude<Lang, "en">;
