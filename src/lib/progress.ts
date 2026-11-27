import "server-only";
import { and, count, eq } from "drizzle-orm";
import type { Db } from "@/db";
import { eventFunctions, households, phoneNumbers } from "@/db/schema";

export type StepProgress = {
  path: string;
  title: string;
  detail: string;
  done: boolean;
  warning?: boolean;
};

export async function getEventProgress(db: Db, eventId: string): Promise<StepProgress[]> {
  const [[fns], [hs], [badNumbers], [review]] = await Promise.all([
    db.select({ n: count() }).from(eventFunctions).where(eq(eventFunctions.eventId, eventId)),
    db.select({ n: count() }).from(households).where(eq(households.eventId, eventId)),
    db
      .select({ n: count() })
      .from(phoneNumbers)
      .where(
        and(
          eq(phoneNumbers.eventId, eventId),
          // needs_cc and invalid numbers block sending
          eq(phoneNumbers.numberStatus, "needs_cc"),
        ),
      ),
    db
      .select({ n: count() })
      .from(households)
      .where(and(eq(households.eventId, eventId), eq(households.reviewState, "needs_review"))),
  ]);

  return [
    {
      path: "/setup",
      title: "1. Event details",
      detail: fns.n ? `${fns.n} function${fns.n === 1 ? "" : "s"} added` : "Add the couple and functions",
      done: fns.n > 0,
    },
    {
      path: "/guests",
      title: "2. Guests",
      detail: hs.n
        ? `${hs.n} household${hs.n === 1 ? "" : "s"}${badNumbers.n ? ` · ${badNumbers.n} numbers to fix` : ""}`
        : "Import your guest list",
      done: hs.n > 0 && badNumbers.n === 0,
      warning: badNumbers.n > 0,
    },
    {
      path: "/names",
      title: "3. Names",
      detail: hs.n ? (review.n ? `${review.n} names to review` : "All names reviewed") : "After guests",
      done: hs.n > 0 && review.n === 0,
      warning: review.n > 0,
    },
  ];
}
