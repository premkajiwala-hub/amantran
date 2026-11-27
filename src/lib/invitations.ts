import "server-only";
import { and, eq, inArray } from "drizzle-orm";
import type { Db } from "@/db";
import { eventFunctions, guestGroups, households, invitations } from "@/db/schema";

type Tx = Parameters<Parameters<Db["transaction"]>[0]>[0] | Db;

/**
 * Sets each household's invited functions to its group's defaults.
 * Households without a group are invited to every function.
 */
export async function resetInvitationsToGroupDefaults(
  tx: Tx,
  eventId: string,
  householdIds: string[],
): Promise<void> {
  if (householdIds.length === 0) return;
  const [rows, groups, functions] = await Promise.all([
    tx
      .select({ id: households.id, groupId: households.groupId })
      .from(households)
      .where(and(eq(households.eventId, eventId), inArray(households.id, householdIds))),
    tx.select().from(guestGroups).where(eq(guestGroups.eventId, eventId)),
    tx.select({ id: eventFunctions.id }).from(eventFunctions).where(eq(eventFunctions.eventId, eventId)),
  ]);
  const allFunctionIds = functions.map((f) => f.id);
  const valid = new Set(allFunctionIds);

  await tx.delete(invitations).where(inArray(invitations.householdId, householdIds));
  const values = rows.flatMap((h) => {
    const group = groups.find((g) => g.id === h.groupId);
    const ids = group ? group.defaultFunctionIds.filter((f) => valid.has(f)) : allFunctionIds;
    return ids.map((functionId) => ({ householdId: h.id, functionId }));
  });
  if (values.length) await tx.insert(invitations).values(values).onConflictDoNothing();
}

/** A new function is added to every group's defaults and every household's invitation. */
export async function inviteEveryoneToFunction(tx: Tx, eventId: string, functionId: string) {
  const groups = await tx.select().from(guestGroups).where(eq(guestGroups.eventId, eventId));
  for (const g of groups) {
    if (!g.defaultFunctionIds.includes(functionId)) {
      await tx
        .update(guestGroups)
        .set({ defaultFunctionIds: [...g.defaultFunctionIds, functionId] })
        .where(eq(guestGroups.id, g.id));
    }
  }
  const hs = await tx
    .select({ id: households.id })
    .from(households)
    .where(eq(households.eventId, eventId));
  if (hs.length) {
    await tx
      .insert(invitations)
      .values(hs.map((h) => ({ householdId: h.id, functionId })))
      .onConflictDoNothing();
  }
}
