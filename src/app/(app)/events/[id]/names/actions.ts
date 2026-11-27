"use server";

import { revalidatePath } from "next/cache";
import { and, eq, inArray } from "drizzle-orm";
import { z } from "zod";
import { households, LANGS, phoneNumbers } from "@/db/schema";
import { requireEvent } from "@/lib/dal";
import { resetInvitationsToGroupDefaults } from "@/lib/invitations";

const text = (max: number) => z.string().trim().max(max);
const nullableText = (max: number) =>
  z
    .string()
    .trim()
    .max(max)
    .nullable()
    .transform((v) => (v ? v : null));

const HouseholdPatch = z.object({
  salutation: text(20),
  firstName: text(60),
  honorific: text(10),
  lastName: text(60),
  familySuffix: text(20),
  overrideLine: nullableText(120),
  greetingOverride: nullableText(60),
  nativeLine: nullableText(120),
  nativeGreeting: nullableText(60),
  language: z.enum(LANGS).nullable(),
  approve: z.boolean(),
});

export type HouseholdPatchInput = z.input<typeof HouseholdPatch>;

export async function saveHousehold(
  eventId: string,
  householdId: string,
  input: HouseholdPatchInput,
): Promise<{ error?: string }> {
  const { db } = await requireEvent(eventId);
  const parsed = HouseholdPatch.safeParse(input);
  if (!parsed.success) return { error: parsed.error.issues[0]?.message ?? "Check the fields" };
  const { approve, ...fields } = parsed.data;
  if (approve && !fields.firstName && !fields.lastName && !fields.overrideLine) {
    return { error: "Add a name before approving." };
  }
  await db
    .update(households)
    .set({ ...fields, ...(approve ? { reviewState: "approved" as const } : {}) })
    .where(and(eq(households.id, householdId), eq(households.eventId, eventId)));
  revalidatePath(`/events/${eventId}`, "layout");
  return {};
}

const BulkPatch = z
  .object({
    salutation: text(20),
    honorific: text(10),
    familySuffix: text(20),
    language: z.enum(LANGS).nullable(),
    groupId: z.string().max(64).nullable(),
    approve: z.literal(true),
  })
  .partial();

export async function bulkUpdateHouseholds(
  eventId: string,
  ids: string[],
  input: z.input<typeof BulkPatch>,
): Promise<{ error?: string }> {
  const { db } = await requireEvent(eventId);
  const parsed = BulkPatch.safeParse(input);
  if (!parsed.success || ids.length === 0) return { error: "Nothing to change." };
  const { approve, groupId, ...fields } = parsed.data;
  const scoped = and(eq(households.eventId, eventId), inArray(households.id, ids.slice(0, 2000)));

  await db.transaction(async (tx) => {
    const set = {
      ...fields,
      ...(groupId !== undefined ? { groupId } : {}),
      ...(approve ? { reviewState: "approved" as const } : {}),
    };
    if (Object.keys(set).length) await tx.update(households).set(set).where(scoped);
    if (groupId !== undefined) await resetInvitationsToGroupDefaults(tx, eventId, ids);
  });
  revalidatePath(`/events/${eventId}`, "layout");
  return {};
}

/**
 * Merges households that are one family (e.g. husband and wife saved separately).
 * The first household keeps its name; the others' numbers move to it as extra numbers.
 */
export async function mergeHouseholds(eventId: string, ids: string[]): Promise<{ error?: string }> {
  const { db } = await requireEvent(eventId);
  if (ids.length < 2) return { error: "Select two or more guests to merge." };
  const [keep, ...rest] = ids;
  await db.transaction(async (tx) => {
    const owned = await tx
      .select({ id: households.id })
      .from(households)
      .where(and(eq(households.eventId, eventId), inArray(households.id, ids)));
    if (owned.length !== ids.length) throw new Error("Unknown household");
    await tx
      .update(phoneNumbers)
      .set({ householdId: keep, isPrimary: false })
      .where(inArray(phoneNumbers.householdId, rest));
    await tx.delete(households).where(inArray(households.id, rest));
  });
  revalidatePath(`/events/${eventId}`, "layout");
  return {};
}
