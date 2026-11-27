"use server";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { and, eq } from "drizzle-orm";
import { z } from "zod";
import { eventFunctions, events, LANGS } from "@/db/schema";
import { requireEvent } from "@/lib/dal";
import { inviteEveryoneToFunction } from "@/lib/invitations";
import { checkPhone } from "@/lib/phone";

export type FormState = { error?: string; ok?: boolean } | undefined;

/** Optional text field: missing or blank becomes null. */
const opt = (max: number) =>
  z.preprocess(
    (v) => (typeof v === "string" ? v : ""),
    z
      .string()
      .trim()
      .max(max)
      .transform((v) => (v === "" ? null : v)),
  );

/** Optional HH:MM time field. */
const time = z.preprocess(
  (v) => (typeof v === "string" ? v : ""),
  z
    .string()
    .regex(/^(\d{2}:\d{2})?$/, "Use a time like 18:30")
    .transform((v) => v || null),
);

const EventDetails = z.object({
  coupleNames: z.string().trim().min(1, "Enter the couple's names").max(120),
  coupleNamesHi: opt(120),
  coupleNamesGu: opt(120),
  hostLine: z.preprocess((v) => v ?? "", z.string().trim().max(200)),
  hostLineHi: opt(200),
  hostLineGu: opt(200),
  defaultLanguage: z.enum(LANGS),
  rsvpDeadline: opt(10),
  hostPhone: opt(30),
});

export async function updateEvent(
  eventId: string,
  _prev: FormState,
  formData: FormData,
): Promise<FormState> {
  const { db } = await requireEvent(eventId);
  const parsed = EventDetails.safeParse(Object.fromEntries(formData));
  if (!parsed.success) return { error: parsed.error.issues[0]?.message ?? "Check the form" };
  const d = parsed.data;

  let hostPhone: string | null = null;
  if (d.hostPhone) {
    const check = checkPhone(d.hostPhone);
    if (!check.e164) return { error: "The host's WhatsApp number doesn't look right." };
    hostPhone = check.e164;
  }

  await db
    .update(events)
    .set({
      coupleNames: d.coupleNames,
      hostLine: d.hostLine,
      localized: {
        hi: { coupleNames: d.coupleNamesHi ?? undefined, hostLine: d.hostLineHi ?? undefined },
        gu: { coupleNames: d.coupleNamesGu ?? undefined, hostLine: d.hostLineGu ?? undefined },
      },
      defaultLanguage: d.defaultLanguage,
      rsvpDeadline: d.rsvpDeadline,
      hostPhone,
    })
    .where(eq(events.id, eventId));
  revalidatePath(`/events/${eventId}`, "layout");
  return { ok: true };
}

const FunctionInput = z.object({
  functionId: opt(64),
  name: z.string().trim().min(1, "Give the function a name").max(80),
  nameHi: opt(80),
  nameGu: opt(80),
  date: z.string().regex(/^\d{4}-\d{2}-\d{2}$/, "Pick a date"),
  startTime: time,
  endTime: time,
  venueName: opt(120),
  address: opt(300),
  mapUrl: opt(500).refine((v) => !v || /^https?:\/\//.test(v), "Map link must start with https://"),
  dressCode: opt(120),
});

export async function saveFunction(
  eventId: string,
  _prev: FormState,
  formData: FormData,
): Promise<FormState> {
  const { db } = await requireEvent(eventId);
  const parsed = FunctionInput.safeParse(Object.fromEntries(formData));
  if (!parsed.success) return { error: parsed.error.issues[0]?.message ?? "Check the form" };
  const { functionId, nameHi, nameGu, ...rest } = parsed.data;
  const values = {
    ...rest,
    localizedNames: { hi: nameHi ?? undefined, gu: nameGu ?? undefined },
  };

  if (functionId) {
    await db
      .update(eventFunctions)
      .set(values)
      .where(and(eq(eventFunctions.id, functionId), eq(eventFunctions.eventId, eventId)));
  } else {
    await db.transaction(async (tx) => {
      const [created] = await tx
        .insert(eventFunctions)
        .values({ ...values, eventId })
        .returning({ id: eventFunctions.id });
      await inviteEveryoneToFunction(tx, eventId, created.id);
    });
  }
  revalidatePath(`/events/${eventId}`, "layout");
  return { ok: true };
}

/** Permanently deletes the wedding with every guest, number, card and RSVP. */
export async function deleteEvent(eventId: string, confirmText: string): Promise<{ error?: string }> {
  const { db, event } = await requireEvent(eventId);
  if (confirmText.trim() !== event.coupleNames.trim()) {
    return { error: "Type the couple's names exactly to confirm." };
  }
  await db.delete(events).where(eq(events.id, eventId));
  redirect("/events");
}

export async function deleteFunction(eventId: string, functionId: string): Promise<void> {
  const { db } = await requireEvent(eventId);
  await db
    .delete(eventFunctions)
    .where(and(eq(eventFunctions.id, functionId), eq(eventFunctions.eventId, eventId)));
  revalidatePath(`/events/${eventId}`, "layout");
}
