import type { Metadata } from "next";
import Link from "next/link";
import { asc, count, desc, eq, inArray } from "drizzle-orm";
import { Card, PageHeader } from "@/components/ui";
import { getDb } from "@/db";
import { eventFunctions, events, households } from "@/db/schema";
import { requireUser } from "@/lib/dal";
import { formatDate } from "@/lib/i18n";
import { NewEventForm } from "./new-event-form";

export const metadata: Metadata = { title: "Your weddings" };

export default async function EventsPage() {
  const user = await requireUser();
  const db = await getDb();
  const rows = await db
    .select()
    .from(events)
    .where(eq(events.ownerId, user.id))
    .orderBy(desc(events.createdAt));

  const ids = rows.map((e) => e.id);
  const guestCounts = ids.length
    ? await db
        .select({ eventId: households.eventId, n: count() })
        .from(households)
        .where(inArray(households.eventId, ids))
        .groupBy(households.eventId)
    : [];
  const firstDates = ids.length
    ? await db
        .select({ eventId: eventFunctions.eventId, date: eventFunctions.date })
        .from(eventFunctions)
        .where(inArray(eventFunctions.eventId, ids))
        .orderBy(asc(eventFunctions.date))
    : [];

  return (
    <>
      <PageHeader title="Your weddings" />
      <div className="grid gap-6 md:grid-cols-[1fr_320px]">
        <div className="flex flex-col gap-3">
          {rows.length === 0 ? (
            <Card className="text-sm text-muted">
              No weddings yet. Create one to start adding guests.
            </Card>
          ) : (
            rows.map((e) => {
              const guests = guestCounts.find((g) => g.eventId === e.id)?.n ?? 0;
              const first = firstDates.find((d) => d.eventId === e.id)?.date;
              return (
                <Link key={e.id} href={`/events/${e.id}`}>
                  <Card className="transition-colors hover:border-maroon">
                    <p className="text-lg font-semibold text-ink">{e.coupleNames}</p>
                    <p className="mt-1 text-sm text-muted">
                      {first ? formatDate(first, "en") : "No functions yet"} · {guests}{" "}
                      {guests === 1 ? "household" : "households"}
                    </p>
                  </Card>
                </Link>
              );
            })
          )}
        </div>
        <Card>
          <h2 className="mb-4 font-semibold">New wedding</h2>
          <NewEventForm />
        </Card>
      </div>
    </>
  );
}
