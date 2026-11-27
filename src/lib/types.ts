import type { Lang } from "./langs";

export type NumberStatus = "valid" | "assumed_cc" | "needs_cc" | "invalid" | "landline" | "us";

/** A blank on the card that Amantran fills for each guest. Coordinates are card pixels. */
export type CardSlot = {
  id: string;
  /** "name" is the guest's name; "extra" is any other per-guest blank (e.g. number of persons). */
  kind: "name" | "extra";
  label: string;
  x: number;
  y: number;
  width: number;
  height: number;
  /** Font key per script: en = Latin, hi = Devanagari, gu = Gujarati. */
  fonts: Record<Lang, string>;
  color: string;
  align: "left" | "center" | "right";
  maxLines: 1 | 2;
  minSize: number;
  maxSize: number;
  /** Default value for "extra" slots, e.g. "Family". */
  defaultValue?: string;
};

export type EventFunction = {
  id: string;
  name: string;
  /** YYYY-MM-DD when the card gives a full date. */
  date: string | null;
  /** The date exactly as written on the card, used when it can't be read as a full date. */
  dateText: string;
  time: string;
  venue: string;
  address: string;
};

export type SendStatus = "pending" | "sent" | "skipped" | "not_on_whatsapp";

export type Guest = {
  id: string;
  source: "contacts" | "manual" | "file";
  /** The name as saved in the phone's contacts. */
  contactName: string;
  /** The name written on the card and in the message. */
  name: string;
  /** The English-letters name kept when names are converted to Gujarati or Hindi, for undo. */
  latinName: string | null;
  phone: string;
  e164: string | null;
  numberStatus: NumberStatus;
  /** From WhatsApp's entries in the phone's contacts; null when unknown. */
  onWhatsApp: boolean | null;
  flags: string[];
  reviewed: boolean;
  functionIds: string[];
  /** Values for the card's "extra" slots, by slot id. */
  extras: Record<string, string>;
  sendStatus: SendStatus;
  sentAt: number | null;
};

export type StepId = "card" | "contacts" | "names" | "functions" | "message" | "send";

export type CardInfo = {
  /** Key of the card image in on-device storage. */
  imageKey: string;
  width: number;
  height: number;
  fileName: string;
};

export type Project = {
  version: 1;
  id: string;
  createdAt: number;
  step: StepId;
  card: CardInfo | null;
  /** Whether the AI has read the card (or the host filled the details in by hand). */
  cardRead: boolean;
  /** True when the AI couldn't find a clear blank for the name and guessed. */
  nameSpotGuessed: boolean;
  /** As written on the card. */
  coupleNames: string;
  coupleNamesEnglish: string;
  hostLine: string;
  cardLanguage: Lang;
  functions: EventFunction[];
  slots: CardSlot[];
  guests: Guest[];
  message: { language: Lang; body: string; edited: boolean };
  whatsappPackage: "com.whatsapp" | "com.whatsapp.w4b";
};
