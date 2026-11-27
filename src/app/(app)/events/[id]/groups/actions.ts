"use server";

import { revalidatePath } from "next/cache";
import { and, eq, inArray } from "drizzle-orm";
import { z } from "zod";
import { eventFunctions, guestGroups, households, invitations, LANGS } from "@/db/schema";
import { requireEvent } from "@/lib/dal";
import { resetInvitationsToGroupDefaults } from "@/lib/invitations";

const GroupInput = z.object({
  name: z.string().trim().min(1, "Give the group a name").max(60),
  nameStyle: z.enum(["formal", "friendly", "custom"]),
  customPattern: z
    .string()
    .trim()
    .max(120)
    .nullable()
    .transform((v) => v || null),
  language: z.enum(LANGS).nullable(),
  sendPriority: z.number().int().min(0).max(1000),
  defaultFunctionIds: z.array(z.string().max(64)).max(50),
  applyToGuests: z.boolean(),
});

export type GroupInputValue = z.input<typeof GroupInput>;

export async function saveGroup(
  eventId: string,
  groupId: string | null,
  input: GroupInputValue,
): Promise<{ error?: string }> {
  const { db } = await requireEvent(eventId);
  const parsed = GroupInput.safeParse(input);
  if (!parsed.success) return { error: parsed.error.issues[0]?.message ?? "Check the group" };
  const { applyToGuests, ...values } = parsed.data;
  if (values.nameStyle === "custom" && !values.customPattern) {
    return { error: "Write the custom pattern, e.g. {first}{honorific} {last} Parivar" };
  }
  const fnIds = (
    await db.select({ id: eventFunctions.id }).from(eventFunctions).where(eq(eventFunctions.eventId, eventId))
  ).map((f) => f.id);
  values.defaultFunctionIds = values.defaultFunctionIds.filter((f) => fnIds.includes(f));

  await db.transaction(async (tx) => {
    let id = groupId;
    if (id) {
      await tx
        .update(guestGroups)
        .set(values)
        .where(and(eq(guestGroups.id, id), eq(guestGroups.eventId, eventId)));
    } else {
      const [created] = await tx
        .insert(guestGroups)
        .values({ ...values, eventId })
        .returning({ id: guestGroups.id });
      id = created.id;
    }
    if (applyToGuests && id) {
      const members = await tx
        .select({ id: households.id })
        .from(households)
        .where(and(eq(households.eventId, eventId), eq(households.groupId, id)));
      await resetInvitationsToGroupDefaults(
        tx,
        eventId,
        members.map((m) => m.id),
      );
    }
  });
  revalidatePath(`/events/${eventId}`, "layout");
  return {};
}

export async function deleteGroup(eventId: string, groupId: string): Promise<void> {
  const { db } = await requireEvent(eventId);
  await db
    .delete(guestGroups)
    .where(and(eq(guestGroups.id, groupId), eq(guestGroups.eventId, eventId)));
  revalidatePath(`/events/${eventId}`, "layout");
}

/** Invites or uninvites households to one function. */
export async function setInvitations(
  eventId: string,
  householdIds: string[],
  functionId: string,
  invited: boolean,
): Promise<void> {
  const { db } = await requireEvent(eventId);
  const ids = householdIds.slice(0, 2000);
  if (ids.length === 0) return;
  const [fn] = await db
    .select({ id: eventFunctions.id })
    .from(eventFunctions)
    .where(and(eq(eventFunctions.id, functionId), eq(eventFunctions.eventId, eventId)));
  if (!fn) return;
  const owned = await db
    .select({ id: households.id })
    .from(households)
    .where(and(eq(households.eventId, eventId), inArray(households.id, ids)));
  const ownedIds = owned.map((h) => h.id);
  if (ownedIds.length === 0) return;

  if (invited) {
    await db
      .insert(invitations)
      .values(ownedIds.map((householdId) => ({ householdId, functionId })))
      .onConflictDoNothing();
  } else {
    await db
      .delete(invitations)
      .where(and(eq(invitations.functionId, functionId), inArray(invitations.householdId, ownedIds)));
  }
  revalidatePath(`/events/${eventId}`, "layout");
}
