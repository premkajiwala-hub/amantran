"use server";

import { revalidatePath } from "next/cache";
import { and, eq } from "drizzle-orm";
import { households, invitations, rsvps } from "@/db/schema";
import { requireEvent } from "@/lib/dal";

/** The host records a reply they got by phone or in person. */
export async function recordReply(
  eventId: string,
  householdId: string,
  functionId: string,
  response: "yes" | "no" | "maybe" | "none",
  adults: number,
  children: number,
): Promise<void> {
  const { db } = await requireEvent(eventId);
  const [inv] = await db
    .select({ id: invitations.householdId })
    .from(invitations)
    .innerJoin(households, eq(households.id, invitations.householdId))
    .where(
      and(
        eq(invitations.householdId, householdId),
        eq(invitations.functionId, functionId),
        eq(households.eventId, eventId),
      ),
    );
  if (!inv) return;
  if (response === "none") {
    await db.delete(rsvps).where(and(eq(rsvps.householdId, householdId), eq(rsvps.functionId, functionId)));
  } else {
    const a = response === "no" ? 0 : Math.max(0, Math.min(50, Math.round(adults)));
    const c = response === "no" ? 0 : Math.max(0, Math.min(50, Math.round(children)));
    await db
      .insert(rsvps)
      .values({ householdId, functionId, response, adults: a, children: c, source: "host" })
      .onConflictDoUpdate({
        target: [rsvps.householdId, rsvps.functionId],
        set: { response, adults: a, children: c, source: "host", updatedAt: new Date() },
      });
  }
  revalidatePath(`/events/${eventId}`, "layout");
}
