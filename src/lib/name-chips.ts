/** Quick edits for a guest's name on the card: titles, bhai/ben and "& Family". */

const TITLES = ["Shri", "Smt.", "Shrimati", "Dr.", "Mr.", "Mrs.", "Ms.", "Kum."];
const FAMILY = /\s*(&|and)\s+family$/i;
const HONORIFICS = ["bhai", "ben"];

const squash = (s: string) => s.replace(/\s+/g, " ").trim();

export function hasTitle(name: string, title: string): boolean {
  return squash(name).toLowerCase().startsWith(`${title.toLowerCase()} `);
}

/** Adds or removes a title like "Shri"; adding one replaces any other title. */
export function toggleTitle(name: string, title: string): string {
  const n = squash(name);
  if (hasTitle(n, title)) return squash(n.slice(title.length));
  const withoutOther = TITLES.reduce((acc, t) => (hasTitle(acc, t) ? squash(acc.slice(t.length)) : acc), n);
  return squash(`${title} ${withoutOther}`);
}

function firstNameIndex(words: string[]): number {
  return words.findIndex((w) => !TITLES.some((t) => t.toLowerCase() === w.toLowerCase()));
}

export function hasHonorific(name: string, honorific: string): boolean {
  const words = squash(name).split(" ");
  const i = firstNameIndex(words);
  return i >= 0 && words[i].toLowerCase().endsWith(honorific) && words[i].length > honorific.length + 1;
}

/** Adds or removes "bhai"/"ben" on the first name: "Rajesh" ↔ "Rajeshbhai". */
export function toggleHonorific(name: string, honorific: string): string {
  const words = squash(name).split(" ");
  const i = firstNameIndex(words);
  if (i < 0 || !words[i]) return name;
  const w = words[i];
  if (hasHonorific(name, honorific)) {
    words[i] = w.slice(0, w.length - honorific.length);
  } else {
    const base = HONORIFICS.reduce((acc, h) => (acc.toLowerCase().endsWith(h) && acc.length > h.length + 1 ? acc.slice(0, -h.length) : acc), w);
    words[i] = base + honorific;
  }
  return squash(words.join(" "));
}

export function hasFamily(name: string): boolean {
  return FAMILY.test(squash(name));
}

export function toggleFamily(name: string): string {
  const n = squash(name);
  return hasFamily(n) ? squash(n.replace(FAMILY, "")) : `${n} & Family`;
}
