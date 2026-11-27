"use server";

import { revalidatePath } from "next/cache";
import { and, eq } from "drizzle-orm";
import { campaignRecipients, campaigns, phoneNumbers, type RecipientStatus } from "@/db/schema";
import { requireEvent } from "@/lib/dal";

const STATUSES: RecipientStatus[] = ["pending", "opened", "sent", "skipped", "unreachable"];

export async function setRecipientStatus(
  eventId: string,
  recipientId: string,
  status: RecipientStatus,
): Promise<void> {
  const { db } = await requireEvent(eventId);
  if (!STATUSES.includes(status)) return;
  const [row] = await db
    .select({ id: campaignRecipients.id, phoneId: campaignRecipients.phoneId, status: campaignRecipients.status })
    .from(campaignRecipients)
    .innerJoin(campaigns, eq(campaigns.id, campaignRecipients.campaignId))
    .where(and(eq(campaignRecipients.id, recipientId), eq(campaigns.eventId, eventId)));
  if (!row) return;

  const now = new Date();
  await db
    .update(campaignRecipients)
    .set({
      status,
      ...(status === "opened" ? { openedAt: now } : {}),
      ...(status === "sent" ? { sentAt: now } : {}),
      ...(status === "pending" ? { sentAt: null } : {}),
    })
    .where(eq(campaignRecipients.id, recipientId));

  if (row.phoneId && (status === "unreachable" || row.status === "unreachable")) {
    await db
      .update(phoneNumbers)
      .set({ whatsappStatus: status === "unreachable" ? "unreachable" : "unverified" })
      .where(eq(phoneNumbers.id, row.phoneId));
  }
  revalidatePath(`/events/${eventId}`, "layout");
}
