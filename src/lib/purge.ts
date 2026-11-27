import "server-only";
import { eq, inArray, max } from "drizzle-orm";
import type { Db } from "@/db";
import { eventFunctions, events } from "@/db/schema";

export const KEEP_DAYS_AFTER_LAST_FUNCTION = 30;
const KEEP_DAYS_WITHOUT_FUNCTIONS = 365;

function addDays(isoDate: string, days: number): string {
  const [y, m, d] = isoDate.split("-").map(Number);
  return new Date(Date.UTC(y, m - 1, d + days)).toISOString().slice(0, 10);
}

/** The day an event's guest data is deleted: 30 days after its last function. */
export function deletionDate(lastFunctionDate: string | null): string | null {
  return lastFunctionDate ? addDays(lastFunctionDate, KEEP_DAYS_AFTER_LAST_FUNCTION) : null;
}

/** Deletes events (and, by cascade, all their guests, numbers, cards and RSVPs) past their deletion date. */
export async function purgeExpiredEvents(db: Db, today = new Date().toISOString().slice(0, 10)): Promise<number> {
  const rows = await db
    .select({ id: events.id, createdAt: events.createdAt, last: max(eventFunctions.date) })
    .from(events)
    .leftJoin(eventFunctions, eq(eventFunctions.eventId, events.id))
    .groupBy(events.id, events.createdAt);

  const expired = rows
    .filter((r) => {
      const del = deletionDate(r.last);
      if (del) return del <= today;
      const created = r.createdAt.toISOString().slice(0, 10);
      return addDays(created, KEEP_DAYS_WITHOUT_FUNCTIONS) <= today;
    })
    .map((r) => r.id);

  if (expired.length) await db.delete(events).where(inArray(events.id, expired));
  return expired.length;
}
