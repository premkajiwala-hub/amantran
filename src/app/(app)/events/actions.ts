"use server";

import { redirect } from "next/navigation";
import { z } from "zod";
import { getDb } from "@/db";
import { events, guestGroups, LANGS } from "@/db/schema";
import { requireUser } from "@/lib/dal";
import { DEFAULT_GROUPS } from "@/lib/groups";

const CreateEvent = z.object({
  coupleNames: z.string().trim().min(1, "Enter the couple's names").max(120),
  defaultLanguage: z.enum(LANGS),
});

export type CreateEventState = { error?: string } | undefined;

export async function createEvent(
  _prev: CreateEventState,
  formData: FormData,
): Promise<CreateEventState> {
  const user = await requireUser();
  const parsed = CreateEvent.safeParse({
    coupleNames: formData.get("coupleNames"),
    defaultLanguage: formData.get("defaultLanguage"),
  });
  if (!parsed.success) return { error: parsed.error.issues[0]?.message ?? "Check the form" };

  const db = await getDb();
  const eventId = await db.transaction(async (tx) => {
    const [event] = await tx
      .insert(events)
      .values({ ownerId: user.id, ...parsed.data })
      .returning({ id: events.id });
    await tx
      .insert(guestGroups)
      .values(DEFAULT_GROUPS.map((g) => ({ ...g, eventId: event.id })));
    return event.id;
  });
  redirect(`/events/${eventId}/setup`);
}
