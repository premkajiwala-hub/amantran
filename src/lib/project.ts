import { DEFAULT_FONTS } from "./card-fonts";
import { scaleBox, type CardReading } from "./card-schema";
import type { Lang } from "./langs";
import { buildFormalLine, parseContactName } from "./names";
import { checkPhone } from "./phone";
import { DEFAULT_TEMPLATES } from "./templates";
import type { CardSlot, EventFunction, Guest, Project } from "./types";

export const newId = () => crypto.randomUUID();

export function newProject(): Project {
  return {
    version: 1,
    id: newId(),
    createdAt: Date.now(),
    step: "card",
    card: null,
    cardRead: false,
    nameSpotGuessed: false,
    coupleNames: "",
    coupleNamesEnglish: "",
    hostLine: "",
    cardLanguage: "en",
    functions: [],
    slots: [],
    guests: [],
    message: { language: "en", body: DEFAULT_TEMPLATES.en, edited: false },
    whatsappPackage: "com.whatsapp",
  };
}

const HEX = /^#[0-9a-f]{6}$/i;

export const COUNT_DEFAULTS: Record<Lang, string> = { en: "Family", hi: "सपरिवार", gu: "સહપરિવાર" };

/** A name box centred in the top third, for when no blank was found or the host draws one. */
export function defaultNameSlot(card: { width: number; height: number }, color = "#7a1626"): CardSlot {
  const height = Math.round(card.height * 0.07);
  return {
    id: "name",
    kind: "name",
    label: "Guest name",
    x: Math.round(card.width * 0.12),
    y: Math.round(card.height * 0.22),
    width: Math.round(card.width * 0.76),
    height,
    fonts: { ...DEFAULT_FONTS },
    color,
    align: "center",
    maxLines: 2,
    minSize: Math.max(12, Math.round(height * 0.3)),
    maxSize: Math.max(16, Math.round(height * 0.8)),
  };
}

/** Turns Claude's reading of the card into the project's functions and name boxes. */
export function applyReading(
  project: Project,
  reading: CardReading,
  sentSize: { width: number; height: number },
): Project {
  const card = project.card!;
  const lang: Lang = reading.language === "hi" || reading.language === "gu" ? reading.language : "en";

  const functions: EventFunction[] = reading.functions.map((f) => ({
    id: newId(),
    name: f.name.trim(),
    date: /^\d{4}-\d{2}-\d{2}$/.test(f.date) ? f.date : null,
    dateText: f.date_text.trim(),
    time: /^\d{2}:\d{2}$/.test(f.time) ? f.time : "",
    venue: f.venue.trim(),
    address: f.address.trim(),
  }));

  const slots: CardSlot[] = [];
  let extraIndex = 0;
  for (const blank of reading.guest_blanks) {
    const box = scaleBox(blank, sentSize, card);
    const color = HEX.test(blank.text_color) ? blank.text_color : "#7a1626";
    if (blank.kind === "name") {
      if (slots.some((s) => s.kind === "name")) continue;
      slots.push({
        ...defaultNameSlot(card, color),
        ...box,
        minSize: Math.max(12, Math.round(box.height * 0.3)),
        maxSize: Math.max(16, Math.round(box.height * 0.8)),
      });
    } else {
      extraIndex++;
      slots.push({
        id: `extra-${extraIndex}`,
        kind: "extra",
        label: blank.label.trim() || "Guest detail",
        ...box,
        fonts: { ...DEFAULT_FONTS },
        color,
        align: "center",
        maxLines: 1,
        minSize: Math.max(10, Math.round(box.height * 0.35)),
        maxSize: Math.max(14, Math.round(box.height * 0.8)),
        defaultValue: blank.kind === "guest_count" ? COUNT_DEFAULTS[lang] : "",
      });
    }
  }
  if (!slots.some((s) => s.kind === "name")) slots.unshift(defaultNameSlot(card));

  const allIds = functions.map((f) => f.id);
  return {
    ...project,
    cardRead: true,
    nameSpotGuessed: !reading.name_blank_found,
    cardLanguage: lang,
    coupleNames: reading.couple_names.trim(),
    coupleNamesEnglish: reading.couple_names_english.trim(),
    hostLine: reading.host_line.trim(),
    functions,
    slots,
    // Everyone already in the list is invited to every function found.
    guests: project.guests.map((g) => ({ ...g, functionIds: allIds })),
    message: project.message.edited ? project.message : { language: lang, body: DEFAULT_TEMPLATES[lang], edited: false },
  };
}

/** The name an imported contact gets on the card: cleaned, without qualifiers like "College". */
export function cleanName(contactName: string): { name: string; flags: string[] } {
  const parsed = parseContactName(contactName);
  const name = buildFormalLine(parsed, "formal") || contactName.trim();
  return { name, flags: parsed.flags };
}

export function makeGuest(
  input: { contactName: string; phone: string; onWhatsApp: boolean | null; source: Guest["source"] },
  project: Project,
): Guest {
  const check = checkPhone(input.phone);
  const { name, flags } = cleanName(input.contactName);
  return {
    id: newId(),
    source: input.source,
    contactName: input.contactName.trim(),
    name,
    latinName: null,
    phone: check.display ?? input.phone.trim(),
    e164: check.e164 ?? null,
    numberStatus: check.status,
    onWhatsApp: input.onWhatsApp,
    flags,
    // Clean names are fine as they are; odd names and people not on WhatsApp get a look first.
    reviewed: flags.length === 0 && input.onWhatsApp !== false,
    functionIds: project.functions.map((f) => f.id),
    extras: Object.fromEntries(
      project.slots.filter((s) => s.kind === "extra").map((s) => [s.id, s.defaultValue ?? ""]),
    ),
    sendStatus: "pending",
    sentAt: null,
  };
}

/** Problems that stop a guest from getting their card, or that the host should look at. */
export function guestIssues(guest: Guest, all: Guest[]): string[] {
  const issues: string[] = [];
  if (!guest.name.trim()) issues.push("No name");
  if (!guest.e164) issues.push("Number needs fixing");
  if (guest.e164 && all.some((g) => g.id !== guest.id && g.e164 === guest.e164)) issues.push("Same number twice");
  const key = guest.name.trim().toLowerCase();
  if (key && all.some((g) => g.id !== guest.id && g.name.trim().toLowerCase() === key && g.e164 !== guest.e164)) {
    issues.push("Same name, different number");
  }
  if (guest.onWhatsApp === false) issues.push("Not on WhatsApp");
  return issues;
}
