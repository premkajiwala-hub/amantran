"use server";

import { revalidatePath } from "next/cache";
import { and, eq, isNull } from "drizzle-orm";
import { z } from "zod";
import { guestGroups, LANGS, messageTemplates } from "@/db/schema";
import { requireEvent } from "@/lib/dal";
import { missingPlaceholders, unknownPlaceholders } from "@/lib/templates";

const Input = z.object({
  language: z.enum(LANGS),
  groupId: z.string().max(64).nullable(),
  body: z.string().trim().min(1, "Write a message").max(1500, "Keep the message under 1,500 characters"),
});

export async function saveTemplate(
  eventId: string,
  input: z.input<typeof Input>,
): Promise<{ error?: string }> {
  const { db } = await requireEvent(eventId);
  const parsed = Input.safeParse(input);
  if (!parsed.success) return { error: parsed.error.issues[0]?.message ?? "Check the message" };
  const { language, groupId, body } = parsed.data;
  if (missingPlaceholders(body).length) {
    return { error: "Keep {invite_link} in the message: it's how guests see their card and RSVP." };
  }
  const unknown = unknownPlaceholders(body);
  if (unknown.length) return { error: `Unknown placeholder: {${unknown[0]}}` };
  if (groupId) {
    const [g] = await db
      .select({ id: guestGroups.id })
      .from(guestGroups)
      .where(and(eq(guestGroups.id, groupId), eq(guestGroups.eventId, eventId)));
    if (!g) return { error: "Unknown group" };
  }

  const where = and(
    eq(messageTemplates.eventId, eventId),
    eq(messageTemplates.language, language),
    groupId ? eq(messageTemplates.groupId, groupId) : isNull(messageTemplates.groupId),
  );
  const [existing] = await db.select({ id: messageTemplates.id }).from(messageTemplates).where(where);
  if (existing) {
    await db.update(messageTemplates).set({ body }).where(eq(messageTemplates.id, existing.id));
  } else {
    await db.insert(messageTemplates).values({ eventId, language, groupId, body });
  }
  revalidatePath(`/events/${eventId}`, "layout");
  return {};
}

/** Removes a custom message, going back to the default (or the language's main message). */
export async function resetTemplate(
  eventId: string,
  language: (typeof LANGS)[number],
  groupId: string | null,
): Promise<void> {
  const { db } = await requireEvent(eventId);
  await db
    .delete(messageTemplates)
    .where(
      and(
        eq(messageTemplates.eventId, eventId),
        eq(messageTemplates.language, language),
        groupId ? eq(messageTemplates.groupId, groupId) : isNull(messageTemplates.groupId),
      ),
    );
  revalidatePath(`/events/${eventId}`, "layout");
}
