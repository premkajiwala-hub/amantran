export type NameStyle = "formal" | "friendly" | "custom";

export type NameFlag =
  | "empty"
  | "qualifier"
  | "initials"
  | "relationship"
  | "business"
  | "emoji_digits"
  | "single_word"
  | "native_script";

export const FLAG_LABELS: Record<NameFlag, string> = {
  empty: "No name",
  qualifier: "Had extra words (College, Office…)",
  initials: "Initials only",
  relationship: "Relationship word (Masi, Uncle…)",
  business: "Looks like a business",
  emoji_digits: "Had emoji or numbers",
  single_word: "First name only",
  native_script: "Written in Hindi or Gujarati script",
};

export type NameParts = {
  salutation: string;
  firstName: string;
  honorific: string;
  lastName: string;
  familySuffix: string;
};

export type ParsedName = NameParts & { flags: NameFlag[] };

const SALUTATIONS: Record<string, string> = {
  mr: "Mr.",
  mrs: "Mrs.",
  ms: "Ms.",
  miss: "Ms.",
  dr: "Dr.",
  doctor: "Dr.",
  prof: "Prof.",
  shri: "Shri",
  shree: "Shri",
  sri: "Shri",
  smt: "Smt.",
  shrimati: "Smt.",
  kum: "Kum.",
  adv: "Adv.",
  ca: "CA",
  er: "Er.",
};

export const SALUTATION_OPTIONS = ["", "Shri", "Smt.", "Kum.", "Dr.", "Prof.", "Mr.", "Mrs.", "Ms.", "Adv.", "CA", "Er."];
export const HONORIFIC_OPTIONS = ["", "bhai", "ben", "ji"];
export const FAMILY_SUFFIX_OPTIONS = ["", "& Family", "Parivar"];

/** Words people add to contact names that don't belong on an invitation. */
export const DEFAULT_QUALIFIERS = [
  "college", "office", "sir", "madam", "maam", "mam", "scet", "gym", "bank", "client",
  "new", "old", "school", "work", "colleague", "friend", "frnd", "neighbour", "neighbor",
  "jio", "airtel", "vi", "home", "personal", "business", "wp", "whatsapp", "mobile", "cell",
];

const RELATIONSHIPS = [
  "mummy", "mumma", "mom", "maa", "papa", "pappa", "dad", "daddy", "masi", "maasi", "mausi",
  "masa", "kaka", "kaki", "kaku", "mama", "mami", "fua", "foi", "phoi", "fai", "nana", "nani",
  "dada", "dadi", "bhabhi", "didi", "didi", "bhaiya", "bhaiyya", "jiju", "jijaji", "uncle",
  "aunty", "auntie", "bhai", "ben", "bhatrija", "sasu", "sasuma", "sasra",
];

const BUSINESS = [
  "plumber", "electrician", "kirana", "store", "stores", "repair", "ac", "service", "services",
  "salon", "pharmacy", "medical", "hospital", "clinic", "travels", "courier", "tailor",
  "mechanic", "delivery", "agency", "traders", "enterprises", "pvt", "ltd", "caterers",
  "decorators", "photographer", "studio", "driver", "maid", "dhobi", "milk", "doodh",
];

const FAMILY_WORDS = ["family", "parivar", "pariwar"];
const HONORIFIC_SUFFIXES = ["bhai", "ben", "behen", "ji"];

const EMOJI = /\p{Extended_Pictographic}|[\u{1F1E6}-\u{1F1FF}]|‍|️/gu;
const NATIVE = /[ऀ-ॿ઀-૿]/;

function titleCase(word: string): string {
  if (!/[a-z]/i.test(word)) return word;
  if (word === word.toUpperCase() || word === word.toLowerCase()) {
    return word.charAt(0).toUpperCase() + word.slice(1).toLowerCase();
  }
  return word;
}

/**
 * Splits a contact name into invitation-ready parts and flags anything that needs
 * the host's eye. Never guesses silently: removed words always raise a flag.
 */
export function parseContactName(
  raw: string,
  qualifiers: string[] = DEFAULT_QUALIFIERS,
): ParsedName {
  const flags = new Set<NameFlag>();
  const original = (raw ?? "").normalize("NFC");

  if (NATIVE.test(original)) {
    flags.add("native_script");
  }

  let text = original;
  if (EMOJI.test(text) || /\d/.test(text)) flags.add("emoji_digits");
  text = text.replace(EMOJI, " ").replace(/\d+/g, " ");

  // Text in brackets is almost always a qualifier: "Raj (Office)".
  text = text.replace(/[([{][^)\]}]*[)\]}]/g, () => {
    flags.add("qualifier");
    return " ";
  });

  const qualifierSet = new Set(qualifiers.map((q) => q.toLowerCase()));
  const tokens = text
    .split(/[\s,_/|]+|(?<=\.)(?=\S)/)
    .map((t) => t.replace(/^[-.]+|[-]+$/g, ""))
    .filter(Boolean);

  const parts: NameParts = {
    salutation: "",
    firstName: "",
    honorific: "",
    lastName: "",
    familySuffix: "",
  };
  const kept: string[] = [];

  for (let i = 0; i < tokens.length; i++) {
    const token = tokens[i];
    const key = token.toLowerCase().replace(/\./g, "");
    if (!key) continue;

    if (kept.length === 0 && !parts.salutation && SALUTATIONS[key]) {
      parts.salutation = SALUTATIONS[key];
      continue;
    }
    if (key === "&" || key === "and") {
      const next = tokens[i + 1]?.toLowerCase();
      if (next && FAMILY_WORDS.includes(next)) {
        parts.familySuffix = "& Family";
        i++;
        continue;
      }
    }
    if (FAMILY_WORDS.includes(key)) {
      parts.familySuffix = key === "family" ? "& Family" : "Parivar";
      continue;
    }
    if (qualifierSet.has(key)) {
      flags.add("qualifier");
      continue;
    }
    if (BUSINESS.includes(key)) {
      flags.add("business");
      continue;
    }
    if (RELATIONSHIPS.includes(key)) {
      // A standalone "bhai"/"ben"/"ji" right after the first name is an honorific.
      if (kept.length === 1 && !parts.honorific && HONORIFIC_SUFFIXES.includes(key)) {
        parts.honorific = key === "behen" ? "ben" : key;
        continue;
      }
      // "Ben Shah": a leading honorific-like word followed by more words is a first name.
      if (kept.length === 0 && HONORIFIC_SUFFIXES.includes(key) && i < tokens.length - 1) {
        kept.push(token);
        continue;
      }
      flags.add("relationship");
      continue;
    }
    kept.push(token);
  }

  if (kept.length === 0) {
    if (!flags.has("relationship") && !flags.has("business") && !flags.has("qualifier")) {
      flags.add("empty");
    }
    return { ...parts, flags: [...flags] };
  }

  // Attached honorific: "Rajeshbhai" -> Rajesh + bhai.
  let first = kept[0];
  if (!parts.honorific && !NATIVE.test(first)) {
    const lower = first.toLowerCase();
    for (const suffix of HONORIFIC_SUFFIXES) {
      if (lower.endsWith(suffix) && lower.length - suffix.length >= 3) {
        parts.honorific = suffix === "behen" ? "ben" : suffix;
        first = first.slice(0, first.length - suffix.length);
        break;
      }
    }
  }

  const latinWords = kept.filter((w) => /[a-z]/i.test(w));
  if (
    latinWords.length === kept.length &&
    kept.every((w) => /^[A-Z]{1,3}\.?$/.test(w)) &&
    kept.join("").replace(/\./g, "").length <= 4
  ) {
    flags.add("initials");
  }

  const fix = flags.has("initials") ? (w: string) => w : titleCase;
  parts.firstName = fix(first);
  if (kept.length > 1) {
    // Indian names often carry the father's name in the middle; invitations use first + surname.
    parts.lastName = fix(kept[kept.length - 1]);
  } else {
    flags.add("single_word");
  }

  return { ...parts, flags: [...flags] };
}

function squash(text: string): string {
  return text.replace(/\s+/g, " ").trim();
}

/** "Shri Rajeshbhai Patel & Family" (formal) or "Rajesh" (friendly). */
export function buildFormalLine(
  parts: NameParts,
  style: NameStyle,
  customPattern?: string | null,
): string {
  const first = parts.firstName + parts.honorific;
  if (style === "friendly") return squash(parts.firstName);
  if (style === "custom" && customPattern) {
    return squash(
      customPattern
        .replaceAll("{salutation}", parts.salutation)
        .replaceAll("{first}", parts.firstName)
        .replaceAll("{honorific}", parts.honorific)
        .replaceAll("{last}", parts.lastName)
        .replaceAll("{family}", parts.familySuffix),
    );
  }
  return squash([parts.salutation, first, parts.lastName, parts.familySuffix].join(" "));
}

/** The name used after "Dear" in the message: "Rajeshbhai", or "Raj" for friends. */
export function buildGreetingName(parts: NameParts, style: NameStyle): string {
  if (style === "friendly") return squash(parts.firstName);
  const first = squash(parts.firstName + parts.honorific);
  if (first) return first;
  return squash(`${parts.salutation} ${parts.lastName}`);
}
