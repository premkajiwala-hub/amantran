import type { Metadata } from "next";
import { asc, count, eq } from "drizzle-orm";
import { Card, PageHeader } from "@/components/ui";
import { eventFunctions, guestGroups, households, invitations } from "@/db/schema";
import { requireEvent } from "@/lib/dal";
import { effectiveLanguage, formalLineFor } from "@/lib/household-text";
import { deleteGroup, saveGroup, setInvitations, type GroupInputValue } from "./actions";
import { FunctionMatrix, type MatrixRow } from "./function-matrix";
import { GroupEditor, type GroupData } from "./group-editor";
import { NewGroup } from "./new-group";

export const metadata: Metadata = { title: "Groups" };

export default async function GroupsPage({ params }: PageProps<"/events/[id]/groups">) {
  const { id } = await params;
  const { event, db } = await requireEvent(id);

  const [groups, members, functions, hs, invites] = await Promise.all([
    db
      .select()
      .from(guestGroups)
      .where(eq(guestGroups.eventId, id))
      .orderBy(asc(guestGroups.sendPriority), asc(guestGroups.name)),
    db
      .select({ groupId: households.groupId, n: count() })
      .from(households)
      .where(eq(households.eventId, id))
      .groupBy(households.groupId),
    db
      .select({ id: eventFunctions.id, name: eventFunctions.name })
      .from(eventFunctions)
      .where(eq(eventFunctions.eventId, id))
      .orderBy(asc(eventFunctions.date), asc(eventFunctions.startTime)),
    db.select().from(households).where(eq(households.eventId, id)).orderBy(asc(households.rawName)),
    db
      .select({ householdId: invitations.householdId, functionId: invitations.functionId })
      .from(invitations)
      .innerJoin(households, eq(households.id, invitations.householdId))
      .where(eq(households.eventId, id)),
  ]);

  const groupData: GroupData[] = groups.map((g) => ({
    id: g.id,
    name: g.name,
    nameStyle: g.nameStyle,
    customPattern: g.customPattern,
    language: g.language,
    sendPriority: g.sendPriority,
    defaultFunctionIds: g.defaultFunctionIds,
    members: members.find((m) => m.groupId === g.id)?.n ?? 0,
  }));

  const invitedBy = new Map<string, string[]>();
  for (const i of invites) invitedBy.set(i.householdId, [...(invitedBy.get(i.householdId) ?? []), i.functionId]);
  const matrix: MatrixRow[] = hs.map((h) => {
    const group = groups.find((g) => g.id === h.groupId) ?? null;
    const lang = effectiveLanguage(h, group, event.defaultLanguage);
    return {
      id: h.id,
      label: formalLineFor(h, group, lang) || h.rawName,
      groupId: h.groupId,
      invited: invitedBy.get(h.id) ?? [],
    };
  });

  async function save(groupId: string | null, input: GroupInputValue) {
    "use server";
    return saveGroup(id, groupId, input);
  }
  async function remove(groupId: string) {
    "use server";
    return deleteGroup(id, groupId);
  }
  async function setInv(householdIds: string[], functionId: string, invited: boolean) {
    "use server";
    return setInvitations(id, householdIds, functionId, invited);
  }

  return (
    <>
      <PageHeader
        title="Groups and functions"
        description="Each group has its own invitation language, name style and functions. Individual guests can be changed in Names or in the table below."
      />
      <div className="grid gap-4 lg:grid-cols-2">
        {groupData.map((g) => (
          <GroupEditor
            key={`${g.id}-${JSON.stringify(g)}`}
            group={g}
            functions={functions}
            eventLanguage={event.defaultLanguage}
            save={save}
            remove={remove}
          />
        ))}
        <NewGroup functions={functions} eventLanguage={event.defaultLanguage} save={save} />
      </div>
      <Card className="mt-6">
        <h2 className="mb-3 font-semibold">Who is invited to what</h2>
        <FunctionMatrix
          rows={matrix}
          functions={functions}
          groups={groups.map((g) => ({ id: g.id, name: g.name }))}
          setInvitations={setInv}
        />
      </Card>
    </>
  );
}
