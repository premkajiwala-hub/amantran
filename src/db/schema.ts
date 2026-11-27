import {
  boolean,
  customType,
  date,
  index,
  integer,
  jsonb,
  pgTable,
  primaryKey,
  text,
  timestamp,
  uniqueIndex,
} from "drizzle-orm/pg-core";

export const LANGS = ["en", "hi", "gu"] as const;
export type Lang = (typeof LANGS)[number];
export type NativeLang = Exclude<Lang, "en">;

export type NameStyle = "formal" | "friendly" | "custom";
export type ReviewState = "needs_review" | "suggested" | "approved";
export type NumberStatus =
  | "valid"
  | "assumed_cc"
  | "needs_cc"
  | "invalid"
  | "landline"
  | "us";
export type WhatsappStatus = "unverified" | "unreachable";
export type RecipientStatus =
  | "pending"
  | "opened"
  | "sent"
  | "skipped"
  | "unreachable";
export type RsvpResponse = "yes" | "no" | "maybe";

/** One text box drawn on the card. Coordinates are in card pixels. */
export type CardSlot = {
  id: string;
  kind: "name" | "functions";
  x: number;
  y: number;
  width: number;
  height: number;
  /** Font family key from the font catalogue, per language. */
  fonts: Record<Lang, string>;
  color: string;
  align: "left" | "center" | "right";
  maxLines: 1 | 2;
  minSize: number;
  maxSize: number;
  prefix: Partial<Record<Lang, string>>;
};

const bytea = customType<{ data: Buffer; driverData: Uint8Array }>({
  dataType() {
    return "bytea";
  },
  fromDriver(value) {
    return Buffer.from(value);
  },
});

const id = () =>
  text("id")
    .primaryKey()
    .$defaultFn(() => crypto.randomUUID());
const createdAt = () =>
  timestamp("created_at", { withTimezone: true }).notNull().defaultNow();
const updatedAt = () =>
  timestamp("updated_at", { withTimezone: true })
    .notNull()
    .defaultNow()
    .$onUpdate(() => new Date());

export const users = pgTable("users", {
  id: id(),
  email: text("email").notNull().unique(),
  name: text("name"),
  createdAt: createdAt(),
});

export const events = pgTable("events", {
  id: id(),
  ownerId: text("owner_id")
    .notNull()
    .references(() => users.id, { onDelete: "cascade" }),
  coupleNames: text("couple_names").notNull(),
  hostLine: text("host_line").notNull().default(""),
  /** Couple names and host line written in Hindi or Gujarati script. */
  localized: jsonb("localized")
    .$type<Partial<Record<NativeLang, { coupleNames?: string; hostLine?: string }>>>()
    .notNull()
    .default({}),
  defaultLanguage: text("default_language").$type<Lang>().notNull().default("en"),
  timezone: text("timezone").notNull().default("Asia/Kolkata"),
  rsvpDeadline: date("rsvp_deadline"),
  /** Optional number guests can message from the invitation page. */
  hostPhone: text("host_phone"),
  purgeAt: timestamp("purge_at", { withTimezone: true }),
  createdAt: createdAt(),
  updatedAt: updatedAt(),
});

export const eventFunctions = pgTable(
  "event_functions",
  {
    id: id(),
    eventId: text("event_id")
      .notNull()
      .references(() => events.id, { onDelete: "cascade" }),
    name: text("name").notNull(),
    localizedNames: jsonb("localized_names")
      .$type<Partial<Record<NativeLang, string>>>()
      .notNull()
      .default({}),
    /** Local date, YYYY-MM-DD, in the event's time zone. */
    date: date("date").notNull(),
    /** Local time, HH:MM. */
    startTime: text("start_time"),
    endTime: text("end_time"),
    venueName: text("venue_name"),
    address: text("address"),
    mapUrl: text("map_url"),
    dressCode: text("dress_code"),
    sort: integer("sort").notNull().default(0),
  },
  (t) => [index("event_functions_event_idx").on(t.eventId)],
);

export const guestGroups = pgTable(
  "guest_groups",
  {
    id: id(),
    eventId: text("event_id")
      .notNull()
      .references(() => events.id, { onDelete: "cascade" }),
    name: text("name").notNull(),
    nameStyle: text("name_style").$type<NameStyle>().notNull().default("formal"),
    customPattern: text("custom_pattern"),
    /** Null means "use the event's default language". */
    language: text("language").$type<Lang>(),
    sendPriority: integer("send_priority").notNull().default(100),
    defaultFunctionIds: jsonb("default_function_ids")
      .$type<string[]>()
      .notNull()
      .default([]),
    createdAt: createdAt(),
  },
  (t) => [index("guest_groups_event_idx").on(t.eventId)],
);

export const blobs = pgTable(
  "blobs",
  {
    id: id(),
    eventId: text("event_id")
      .notNull()
      .references(() => events.id, { onDelete: "cascade" }),
    contentType: text("content_type").notNull(),
    size: integer("size").notNull(),
    bytes: bytea("bytes").notNull(),
    createdAt: createdAt(),
  },
  (t) => [index("blobs_event_idx").on(t.eventId)],
);

export const households = pgTable(
  "households",
  {
    id: id(),
    eventId: text("event_id")
      .notNull()
      .references(() => events.id, { onDelete: "cascade" }),
    groupId: text("group_id").references(() => guestGroups.id, {
      onDelete: "set null",
    }),
    rawName: text("raw_name").notNull().default(""),
    salutation: text("salutation").notNull().default(""),
    firstName: text("first_name").notNull().default(""),
    honorific: text("honorific").notNull().default(""),
    lastName: text("last_name").notNull().default(""),
    familySuffix: text("family_suffix").notNull().default(""),
    /** Replaces the computed formal line when set. */
    overrideLine: text("override_line"),
    /** Replaces the computed greeting name when set. */
    greetingOverride: text("greeting_override"),
    /** Formal line and greeting written in Hindi or Gujarati script. */
    nativeLine: text("native_line"),
    nativeGreeting: text("native_greeting"),
    /** Null means "use the group's or event's language". */
    language: text("language").$type<Lang>(),
    adults: integer("adults"),
    children: integer("children"),
    reviewState: text("review_state").$type<ReviewState>().notNull().default("needs_review"),
    flags: jsonb("flags").$type<string[]>().notNull().default([]),
    notes: text("notes"),
    inviteToken: text("invite_token").notNull().unique(),
    excluded: boolean("excluded").notNull().default(false),
    cardBlobId: text("card_blob_id").references(() => blobs.id, { onDelete: "set null" }),
    previewBlobId: text("preview_blob_id").references(() => blobs.id, {
      onDelete: "set null",
    }),
    cardHash: text("card_hash"),
    createdAt: createdAt(),
    updatedAt: updatedAt(),
  },
  (t) => [index("households_event_idx").on(t.eventId)],
);

export const phoneNumbers = pgTable(
  "phone_numbers",
  {
    id: id(),
    householdId: text("household_id")
      .notNull()
      .references(() => households.id, { onDelete: "cascade" }),
    eventId: text("event_id")
      .notNull()
      .references(() => events.id, { onDelete: "cascade" }),
    rawInput: text("raw_input").notNull(),
    /** AES-256-GCM encrypted E.164 number. Null when the number can't be parsed. */
    e164Enc: text("e164_enc"),
    /** Keyed hash of the E.164 number, for duplicate checks. */
    e164Hash: text("e164_hash"),
    /** Display form with the middle digits hidden. */
    masked: text("masked").notNull(),
    country: text("country"),
    numberStatus: text("number_status").$type<NumberStatus>().notNull(),
    whatsappStatus: text("whatsapp_status")
      .$type<WhatsappStatus>()
      .notNull()
      .default("unverified"),
    isPrimary: boolean("is_primary").notNull().default(true),
    createdAt: createdAt(),
  },
  (t) => [
    uniqueIndex("phone_numbers_event_hash_uq").on(t.eventId, t.e164Hash),
    index("phone_numbers_household_idx").on(t.householdId),
  ],
);

export const invitations = pgTable(
  "invitations",
  {
    householdId: text("household_id")
      .notNull()
      .references(() => households.id, { onDelete: "cascade" }),
    functionId: text("function_id")
      .notNull()
      .references(() => eventFunctions.id, { onDelete: "cascade" }),
  },
  (t) => [primaryKey({ columns: [t.householdId, t.functionId] })],
);

export const cardTemplates = pgTable("card_templates", {
  id: id(),
  eventId: text("event_id")
    .notNull()
    .unique()
    .references(() => events.id, { onDelete: "cascade" }),
  imageBlobId: text("image_blob_id").references(() => blobs.id, { onDelete: "set null" }),
  width: integer("width").notNull().default(0),
  height: integer("height").notNull().default(0),
  slots: jsonb("slots").$type<CardSlot[]>().notNull().default([]),
  stressCheckedAt: timestamp("stress_checked_at", { withTimezone: true }),
  createdAt: createdAt(),
  updatedAt: updatedAt(),
});

export const messageTemplates = pgTable(
  "message_templates",
  {
    id: id(),
    eventId: text("event_id")
      .notNull()
      .references(() => events.id, { onDelete: "cascade" }),
    language: text("language").$type<Lang>().notNull(),
    /** Null means the default template for this language. */
    groupId: text("group_id").references(() => guestGroups.id, { onDelete: "cascade" }),
    body: text("body").notNull(),
    createdAt: createdAt(),
    updatedAt: updatedAt(),
  },
  (t) => [index("message_templates_event_idx").on(t.eventId)],
);

export const campaigns = pgTable("campaigns", {
  id: id(),
  eventId: text("event_id")
    .notNull()
    .references(() => events.id, { onDelete: "cascade" }),
  status: text("status")
    .$type<"approved" | "sending" | "completed">()
    .notNull()
    .default("approved"),
  approvedAt: timestamp("approved_at", { withTimezone: true }).notNull().defaultNow(),
  createdAt: createdAt(),
});

export const campaignRecipients = pgTable(
  "campaign_recipients",
  {
    id: id(),
    campaignId: text("campaign_id")
      .notNull()
      .references(() => campaigns.id, { onDelete: "cascade" }),
    householdId: text("household_id")
      .notNull()
      .references(() => households.id, { onDelete: "cascade" }),
    phoneId: text("phone_id").references(() => phoneNumbers.id, { onDelete: "set null" }),
    position: integer("position").notNull(),
    language: text("language").$type<Lang>().notNull(),
    messageText: text("message_text").notNull(),
    status: text("status").$type<RecipientStatus>().notNull().default("pending"),
    openedAt: timestamp("opened_at", { withTimezone: true }),
    sentAt: timestamp("sent_at", { withTimezone: true }),
    updatedAt: updatedAt(),
  },
  (t) => [
    uniqueIndex("campaign_recipients_campaign_household_uq").on(t.campaignId, t.householdId),
  ],
);

export const rsvps = pgTable(
  "rsvps",
  {
    id: id(),
    householdId: text("household_id")
      .notNull()
      .references(() => households.id, { onDelete: "cascade" }),
    functionId: text("function_id")
      .notNull()
      .references(() => eventFunctions.id, { onDelete: "cascade" }),
    response: text("response").$type<RsvpResponse>().notNull(),
    adults: integer("adults").notNull().default(0),
    children: integer("children").notNull().default(0),
    note: text("note"),
    source: text("source").$type<"page" | "host">().notNull().default("page"),
    updatedAt: updatedAt(),
  },
  (t) => [uniqueIndex("rsvps_household_function_uq").on(t.householdId, t.functionId)],
);

export const auditLog = pgTable(
  "audit_log",
  {
    id: id(),
    eventId: text("event_id")
      .notNull()
      .references(() => events.id, { onDelete: "cascade" }),
    actorId: text("actor_id"),
    action: text("action").notNull(),
    data: jsonb("data").$type<Record<string, unknown>>().notNull().default({}),
    at: timestamp("at", { withTimezone: true }).notNull().defaultNow(),
  },
  (t) => [index("audit_log_event_idx").on(t.eventId)],
);
