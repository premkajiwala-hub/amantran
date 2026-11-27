import type { Metadata } from "next";
import { asc, eq } from "drizzle-orm";
import { Card, PageHeader } from "@/components/ui";
import { guestGroups, households, phoneNumbers } from "@/db/schema";
import { requireEvent } from "@/lib/dal";
import {
  bulkUpdateHouseholds,
  mergeHouseholds,
  saveHousehold,
  type HouseholdPatchInput,
} from "./actions";
import { NameGrid, type NameRow } from "./name-grid";

export const metadata: Metadata = { title: "Names" };

export default async function NamesPage({ params }: PageProps<"/events/[id]/names">) {
  const { id } = await params;
  const { event, db } = await requireEvent(id);

  const [groups, list] = await Promise.all([
    db.select().from(guestGroups).where(eq(guestGroups.eventId, id)).orderBy(asc(guestGroups.sendPriority)),
    db
      .select({ h: households, masked: phoneNumbers.masked })
      .from(households)
      .leftJoin(phoneNumbers, eq(phoneNumbers.householdId, households.id))
      .where(eq(households.eventId, id))
      .orderBy(asc(households.rawName)),
  ]);

  // A household can have several numbers after a merge; show it once.
  const seen = new Set<string>();
  const rows: NameRow[] = [];
  for (const { h, masked } of list) {
    if (seen.has(h.id)) continue;
    seen.add(h.id);
    rows.push({
      id: h.id,
      rawName: h.rawName,
      masked: masked ?? "",
      flags: h.flags,
      reviewState: h.reviewState,
      salutation: h.salutation,
      firstName: h.firstName,
      honorific: h.honorific,
      lastName: h.lastName,
      familySuffix: h.familySuffix,
      overrideLine: h.overrideLine,
      greetingOverride: h.greetingOverride,
      nativeLine: h.nativeLine,
      nativeGreeting: h.nativeGreeting,
      language: h.language,
      groupId: h.groupId,
    });
  }

  async function save(householdId: string, patch: HouseholdPatchInput) {
    "use server";
    return saveHousehold(id, householdId, patch);
  }
  async function bulk(ids: string[], patch: Parameters<typeof bulkUpdateHouseholds>[2]) {
    "use server";
    return bulkUpdateHouseholds(id, ids, patch);
  }
  async function merge(ids: string[]) {
    "use server";
    return mergeHouseholds(id, ids);
  }

  return (
    <>
      <PageHeader
        title="Names"
        description="Check how each household is addressed. Press Enter in a row to approve it and move to the next."
      />
      {rows.length === 0 ? (
        <Card className="text-sm text-muted">Add guests first.</Card>
      ) : (
        <NameGrid
          rows={rows}
          groups={groups.map((g) => ({
            id: g.id,
            name: g.name,
            nameStyle: g.nameStyle,
            customPattern: g.customPattern,
            language: g.language,
          }))}
          defaultLanguage={event.defaultLanguage}
          save={save}
          bulk={bulk}
          merge={merge}
        />
      )}
    </>
  );
}
