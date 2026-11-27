import "server-only";
import { cache } from "react";
import { and, asc, eq, inArray } from "drizzle-orm";
import { getDb } from "@/db";
import {
  eventFunctions,
  events,
  guestGroups,
  households,
  invitations,
  messageTemplates,
  rsvps,
} from "@/db/schema";
import { householdContent } from "./household-message";

const TOKEN = /^[A-Za-z0-9_-]{16,64}$/;

/** Everything the public invitation page needs for one household, or null. */
export const loadInvitation = cache(async (token: string, baseUrl: string) => {
  if (!TOKEN.test(token)) return null;
  const db = await getDb();
  const [household] = await db.select().from(households).where(eq(households.inviteToken, token)).limit(1);
  if (!household || household.excluded) return null;
  const [event] = await db.select().from(events).where(eq(events.id, household.eventId)).limit(1);
  if (!event) return null;

  const [groups, allFunctions, invited, templates, answers] = await Promise.all([
    db.select().from(guestGroups).where(eq(guestGroups.eventId, event.id)),
    db
      .select()
      .from(eventFunctions)
      .where(eq(eventFunctions.eventId, event.id))
      .orderBy(asc(eventFunctions.date), asc(eventFunctions.startTime)),
    db.select({ functionId: invitations.functionId }).from(invitations).where(eq(invitations.householdId, household.id)),
    db.select().from(messageTemplates).where(eq(messageTemplates.eventId, event.id)),
    db.select().from(rsvps).where(eq(rsvps.householdId, household.id)),
  ]);

  const invitedIds = invited.map((i) => i.functionId);
  const content = householdContent(household, invitedIds, {
    event,
    groups,
    functions: allFunctions,
    templates,
    baseUrl,
  });
  const functions = allFunctions.filter((f) => invitedIds.includes(f.id));
  return { household, event, functions, answers, ...content };
});

export type Invitation = NonNullable<Awaited<ReturnType<typeof loadInvitation>>>;

/** Today's date (YYYY-MM-DD) in the event's time zone. */
export function todayIn(timezone: string): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: timezone }).format(new Date());
}

export function rsvpOpen(event: { rsvpDeadline: string | null; timezone: string }): boolean {
  return !event.rsvpDeadline || todayIn(event.timezone) <= event.rsvpDeadline;
}

export async function saveRsvps(
  householdId: string,
  functionIds: string[],
  answers: { functionId: string; response: "yes" | "no" | "maybe"; adults: number; children: number }[],
  note: string | null,
  source: "page" | "host",
) {
  const db = await getDb();
  const valid = answers.filter((a) => functionIds.includes(a.functionId));
  await db.transaction(async (tx) => {
    for (const a of valid) {
      const counts =
        a.response === "no" ? { adults: 0, children: 0 } : { adults: a.adults, children: a.children };
      await tx
        .insert(rsvps)
        .values({ householdId, functionId: a.functionId, response: a.response, ...counts, note, source })
        .onConflictDoUpdate({
          target: [rsvps.householdId, rsvps.functionId],
          set: { response: a.response, ...counts, note, source, updatedAt: new Date() },
        });
    }
    // Answers for functions they're no longer invited to are dropped.
    const stale = (
      await tx.select({ functionId: rsvps.functionId }).from(rsvps).where(eq(rsvps.householdId, householdId))
    )
      .map((r) => r.functionId)
      .filter((f) => !functionIds.includes(f));
    if (stale.length) {
      await tx
        .delete(rsvps)
        .where(and(eq(rsvps.householdId, householdId), inArray(rsvps.functionId, stale)));
    }
  });
}
