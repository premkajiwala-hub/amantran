import type { Metadata } from "next";
import { asc, eq } from "drizzle-orm";
import { Card, PageHeader } from "@/components/ui";
import { eventFunctions } from "@/db/schema";
import { requireEvent } from "@/lib/dal";
import { formatDate } from "@/lib/i18n";
import { deletionDate } from "@/lib/purge";
import { deleteEvent, deleteFunction, saveFunction, updateEvent } from "./actions";
import { DeleteEvent } from "./delete-event";
import { EventForm } from "./event-form";
import { FunctionForm } from "./function-form";
import { FunctionList } from "./function-list";

export const metadata: Metadata = { title: "Event details" };

export default async function SetupPage({ params }: PageProps<"/events/[id]/setup">) {
  const { id } = await params;
  const { event, db } = await requireEvent(id);
  const functions = await db
    .select()
    .from(eventFunctions)
    .where(eq(eventFunctions.eventId, id))
    .orderBy(asc(eventFunctions.date), asc(eventFunctions.startTime));

  const save = saveFunction.bind(null, id);
  return (
    <>
      <PageHeader
        title="Event details"
        description="Names written in Hindi or Gujarati are used for guests who get invitations in that language."
      />
      <div className="flex flex-col gap-6">
        <Card>
          <EventForm event={event} action={updateEvent.bind(null, id)} />
        </Card>
        <Card>
          <h2 className="mb-3 font-semibold">Functions</h2>
          <FunctionList functions={functions} save={save} remove={deleteFunction.bind(null, id)} />
          <div className="mt-4 border-t border-line pt-4">
            <h3 className="mb-3 text-sm font-semibold">Add a function</h3>
            <FunctionForm action={save} />
          </div>
        </Card>
        <DeleteEvent
          coupleNames={event.coupleNames}
          deletionDate={(() => {
            const d = deletionDate(functions.at(-1)?.date ?? null);
            return d ? formatDate(d, "en") : null;
          })()}
          remove={deleteEvent.bind(null, id)}
        />
      </div>
    </>
  );
}
