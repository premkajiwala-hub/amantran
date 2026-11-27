"use server";

import { revalidatePath } from "next/cache";
import { and, eq, inArray } from "drizzle-orm";
import { z } from "zod";
import { guestGroups, households, phoneNumbers } from "@/db/schema";
import { encrypt, keyedHash, newToken } from "@/lib/crypto";
import { requireEvent } from "@/lib/dal";
import { resetInvitationsToGroupDefaults } from "@/lib/invitations";
import { parseContactName } from "@/lib/names";
import { checkPhone, SENDABLE } from "@/lib/phone";

const Rows = z
  .array(
    z.object({
      name: z.string().max(200),
      phone: z.string().max(40),
      group: z.string().trim().max(60).optional(),
    }),
  )
  .min(1, "Select at least one guest")
  .max(2000, "Import at most 2,000 guests at a time");

export type ImportResult =
  | { ok: true; added: number; duplicates: { name: string; existing: string }[]; toFix: number }
  | { ok: false; error: string };

export async function importGuests(
  eventId: string,
  input: { name: string; phone: string; group?: string }[],
  defaultGroupId: string | null,
): Promise<ImportResult> {
  const { db } = await requireEvent(eventId);
  const parsed = Rows.safeParse(input);
  if (!parsed.success) return { ok: false, error: parsed.error.issues[0]?.message ?? "Invalid rows" };

  const groups = await db.select().from(guestGroups).where(eq(guestGroups.eventId, eventId));
  const existing = await db
    .select({ hash: phoneNumbers.e164Hash, rawName: households.rawName })
    .from(phoneNumbers)
    .innerJoin(households, eq(households.id, phoneNumbers.householdId))
    .where(eq(phoneNumbers.eventId, eventId));
  const seen = new Map<string, string>();
  for (const e of existing) if (e.hash) seen.set(e.hash, e.rawName);

  const groupByName = new Map(groups.map((g) => [g.name.toLowerCase(), g.id]));
  const newGroupNames = new Map<string, string>();
  const duplicates: { name: string; existing: string }[] = [];
  let toFix = 0;

  const prepared = parsed.data.flatMap((row) => {
    const check = checkPhone(row.phone);
    const hash = check.e164 ? keyedHash(check.e164) : null;
    if (hash && seen.has(hash)) {
      duplicates.push({ name: row.name, existing: seen.get(hash)! });
      return [];
    }
    if (hash) seen.set(hash, row.name);
    if (!SENDABLE.includes(check.status)) toFix++;

    let groupKey: string | null = defaultGroupId;
    if (row.group) {
      const key = row.group.toLowerCase();
      if (!groupByName.has(key) && !newGroupNames.has(key)) newGroupNames.set(key, row.group);
      groupKey = `name:${key}`;
    }
    return [{ row, check, hash, groupKey, name: parseContactName(row.name) }];
  });

  if (prepared.length === 0) return { ok: true, added: 0, duplicates, toFix };

  await db.transaction(async (tx) => {
    if (newGroupNames.size) {
      const created = await tx
        .insert(guestGroups)
        .values([...newGroupNames.values()].map((name) => ({ eventId, name })))
        .returning({ id: guestGroups.id, name: guestGroups.name });
      for (const g of created) groupByName.set(g.name.toLowerCase(), g.id);
    }
    const resolveGroup = (key: string | null) =>
      key?.startsWith("name:") ? (groupByName.get(key.slice(5)) ?? null) : key;

    const householdIds: string[] = [];
    for (let i = 0; i < prepared.length; i += 400) {
      const chunk = prepared.slice(i, i + 400);
      const inserted = await tx
        .insert(households)
        .values(
          chunk.map(({ row, name, groupKey }) => ({
            eventId,
            groupId: resolveGroup(groupKey),
            rawName: row.name.trim(),
            salutation: name.salutation,
            firstName: name.firstName,
            honorific: name.honorific,
            lastName: name.lastName,
            familySuffix: name.familySuffix,
            flags: name.flags,
            reviewState: name.flags.length ? ("needs_review" as const) : ("approved" as const),
            inviteToken: newToken(),
          })),
        )
        .returning({ id: households.id });
      await tx.insert(phoneNumbers).values(
        chunk.map(({ row, check, hash }, j) => ({
          householdId: inserted[j].id,
          eventId,
          rawInput: row.phone.trim(),
          e164Enc: check.e164 ? encrypt(check.e164) : null,
          e164Hash: hash,
          masked: check.masked || "No number",
          country: check.country ?? null,
          numberStatus: check.status,
        })),
      );
      householdIds.push(...inserted.map((h) => h.id));
    }
    await resetInvitationsToGroupDefaults(tx, eventId, householdIds);
  });

  revalidatePath(`/events/${eventId}`, "layout");
  return { ok: true, added: prepared.length, duplicates, toFix };
}

export async function updatePhone(
  eventId: string,
  phoneId: string,
  raw: string,
): Promise<{ error?: string }> {
  const { db } = await requireEvent(eventId);
  const check = checkPhone(raw);
  if (!check.e164) return { error: "That number still doesn't look right." };
  const hash = keyedHash(check.e164);
  const [clash] = await db
    .select({ id: phoneNumbers.id })
    .from(phoneNumbers)
    .where(and(eq(phoneNumbers.eventId, eventId), eq(phoneNumbers.e164Hash, hash)))
    .limit(1);
  if (clash && clash.id !== phoneId) return { error: "Another guest already has this number." };

  await db
    .update(phoneNumbers)
    .set({
      rawInput: raw.trim(),
      e164Enc: encrypt(check.e164),
      e164Hash: hash,
      masked: check.masked,
      country: check.country ?? null,
      // The host typed this number, so an assumed +91 counts as confirmed.
      numberStatus: check.status === "assumed_cc" ? "valid" : check.status,
      whatsappStatus: "unverified",
    })
    .where(and(eq(phoneNumbers.id, phoneId), eq(phoneNumbers.eventId, eventId)));
  revalidatePath(`/events/${eventId}`, "layout");
  return {};
}

/** The host confirms that numbers without a country code are Indian (+91). */
export async function confirmAssumedCountryCodes(eventId: string): Promise<void> {
  const { db } = await requireEvent(eventId);
  await db
    .update(phoneNumbers)
    .set({ numberStatus: "valid" })
    .where(and(eq(phoneNumbers.eventId, eventId), eq(phoneNumbers.numberStatus, "assumed_cc")));
  revalidatePath(`/events/${eventId}`, "layout");
}

export async function deleteHouseholds(eventId: string, ids: string[]): Promise<void> {
  const { db } = await requireEvent(eventId);
  if (ids.length === 0) return;
  await db
    .delete(households)
    .where(and(eq(households.eventId, eventId), inArray(households.id, ids.slice(0, 2000))));
  revalidatePath(`/events/${eventId}`, "layout");
}
