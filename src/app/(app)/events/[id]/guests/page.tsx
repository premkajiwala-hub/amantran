import type { Metadata } from "next";
import { and, asc, eq } from "drizzle-orm";
import { Button, Card, PageHeader } from "@/components/ui";
import { guestGroups, households, phoneNumbers } from "@/db/schema";
import { requireEvent } from "@/lib/dal";
import { SENDABLE } from "@/lib/phone";
import type { ImportRow } from "@/lib/import";
import {
  confirmAssumedCountryCodes,
  deleteHouseholds,
  importGuests,
  updatePhone,
} from "./actions";
import { GuestTable, type GuestRow } from "./guest-table";
import { ImportPanel } from "./import-panel";

export const metadata: Metadata = { title: "Guests" };

export default async function GuestsPage({ params }: PageProps<"/events/[id]/guests">) {
  const { id } = await params;
  const { db } = await requireEvent(id);

  const [groups, list] = await Promise.all([
    db
      .select({ id: guestGroups.id, name: guestGroups.name })
      .from(guestGroups)
      .where(eq(guestGroups.eventId, id))
      .orderBy(asc(guestGroups.sendPriority), asc(guestGroups.name)),
    db
      .select({
        id: households.id,
        rawName: households.rawName,
        inviteToken: households.inviteToken,
        groupName: guestGroups.name,
        phoneId: phoneNumbers.id,
        masked: phoneNumbers.masked,
        numberStatus: phoneNumbers.numberStatus,
        whatsappStatus: phoneNumbers.whatsappStatus,
      })
      .from(households)
      .leftJoin(guestGroups, eq(guestGroups.id, households.groupId))
      .leftJoin(
        phoneNumbers,
        and(eq(phoneNumbers.householdId, households.id), eq(phoneNumbers.isPrimary, true)),
      )
      .where(eq(households.eventId, id))
      .orderBy(asc(households.rawName)),
  ]);

  const rows: GuestRow[] = list.map((r) => ({ ...r, masked: r.masked ?? "No number" }));
  const ready = rows.filter(
    (r) => r.numberStatus && SENDABLE.includes(r.numberStatus) && r.whatsappStatus !== "unreachable",
  ).length;
  const assumed = rows.filter((r) => r.numberStatus === "assumed_cc").length;

  async function importAction(rows: ImportRow[], defaultGroupId: string | null) {
    "use server";
    return importGuests(id, rows, defaultGroupId);
  }
  async function updatePhoneAction(phoneId: string, raw: string) {
    "use server";
    return updatePhone(id, phoneId, raw);
  }
  async function deleteAction(ids: string[]) {
    "use server";
    return deleteHouseholds(id, ids);
  }
  async function confirmAction() {
    "use server";
    return confirmAssumedCountryCodes(id);
  }

  return (
    <>
      <PageHeader
        title="Guests"
        description="One row per household. Duplicate numbers are skipped automatically."
      />
      <div className="flex flex-col gap-6">
        <ImportPanel groups={groups} importAction={importAction} />
        {rows.length ? (
          <Card>
            <div className="mb-4 flex flex-wrap gap-6 text-sm">
              <p>
                <span className="text-2xl font-semibold text-leaf">{ready}</span>{" "}
                <span className="text-muted">ready to send</span>
              </p>
              <p>
                <span className="text-2xl font-semibold text-alert">{rows.length - ready}</span>{" "}
                <span className="text-muted">need fixing</span>
              </p>
            </div>
            {assumed ? (
              <div className="mb-4 flex flex-wrap items-center justify-between gap-3 rounded-lg bg-saffron-soft px-3 py-2 text-sm">
                <span>
                  {assumed} {assumed === 1 ? "number has" : "numbers have"} no country code. We assumed
                  India (+91).
                </span>
                <form action={confirmAction}>
                  <Button type="submit" variant="secondary">
                    Yes, they&apos;re all Indian numbers
                  </Button>
                </form>
              </div>
            ) : null}
            <GuestTable
              rows={rows}
              updatePhone={updatePhoneAction}
              deleteHouseholds={deleteAction}
            />
          </Card>
        ) : null}
      </div>
    </>
  );
}
