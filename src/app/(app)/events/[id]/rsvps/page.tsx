import type { Metadata } from "next";
import { and, asc, eq } from "drizzle-orm";
import { Card, PageHeader } from "@/components/ui";
import { eventFunctions, guestGroups, households, invitations, phoneNumbers, rsvps } from "@/db/schema";
import { requireEvent } from "@/lib/dal";
import { effectiveLanguage, formalLineFor } from "@/lib/household-text";
import { recordReply } from "./actions";
import { RsvpTable, type RsvpRow } from "./rsvp-table";

export const metadata: Metadata = { title: "RSVPs" };

export default async function RsvpsPage({ params }: PageProps<"/events/[id]/rsvps">) {
  const { id } = await params;
  const { event, db } = await requireEvent(id);

  const [functions, groups, hs, invites, answers] = await Promise.all([
    db
      .select({ id: eventFunctions.id, name: eventFunctions.name })
      .from(eventFunctions)
      .where(eq(eventFunctions.eventId, id))
      .orderBy(asc(eventFunctions.date), asc(eventFunctions.startTime)),
    db.select().from(guestGroups).where(eq(guestGroups.eventId, id)),
    db
      .select({ h: households, masked: phoneNumbers.masked })
      .from(households)
      .leftJoin(
        phoneNumbers,
        and(eq(phoneNumbers.householdId, households.id), eq(phoneNumbers.isPrimary, true)),
      )
      .where(eq(households.eventId, id))
      .orderBy(asc(households.rawName)),
    db
      .select({ householdId: invitations.householdId, functionId: invitations.functionId })
      .from(invitations)
      .innerJoin(households, eq(households.id, invitations.householdId))
      .where(eq(households.eventId, id)),
    db
      .select({ r: rsvps })
      .from(rsvps)
      .innerJoin(households, eq(households.id, rsvps.householdId))
      .where(eq(households.eventId, id)),
  ]);

  const rows: RsvpRow[] = hs.map(({ h, masked }) => {
    const group = groups.find((g) => g.id === h.groupId) ?? null;
    const lang = effectiveLanguage(h, group, event.defaultLanguage);
    const mine = answers.filter((a) => a.r.householdId === h.id).map((a) => a.r);
    return {
      id: h.id,
      label: formalLineFor(h, group, lang) || h.rawName,
      masked: masked ?? "",
      group: group?.name ?? "",
      invited: invites.filter((i) => i.householdId === h.id).map((i) => i.functionId),
      answers: Object.fromEntries(
        mine.map((a) => [a.functionId, { response: a.response, adults: a.adults, children: a.children, source: a.source }]),
      ),
      note: mine.find((a) => a.note)?.note ?? "",
    };
  });

  async function record(
    householdId: string,
    functionId: string,
    response: "yes" | "no" | "maybe" | "none",
    adults: number,
    children: number,
  ) {
    "use server";
    return recordReply(id, householdId, functionId, response, adults, children);
  }

  return (
    <>
      <PageHeader
        title="RSVPs"
        description="Replies from invitation pages appear here as they come in. You can also record replies you got by phone."
      />
      {functions.length === 0 ? (
        <Card className="text-sm text-muted">Add functions first.</Card>
      ) : (
        <RsvpTable rows={rows} functions={functions} record={record} fileName={event.coupleNames} />
      )}
    </>
  );
}
