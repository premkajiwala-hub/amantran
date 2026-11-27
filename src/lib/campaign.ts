import "server-only";
import { and, asc, desc, eq, inArray } from "drizzle-orm";
import type { Db } from "@/db";
import {
  campaignRecipients,
  campaigns,
  cardTemplates,
  eventFunctions,
  events,
  guestGroups,
  households,
  invitations,
  messageTemplates,
  phoneNumbers,
} from "@/db/schema";
import { householdContent } from "./household-message";
import { SENDABLE } from "./phone";

type EventRow = typeof events.$inferSelect;

/** Loads everything needed to review or approve the event's invitations. */
export async function loadReview(db: Db, event: EventRow, baseUrl: string) {
  const id = event.id;
  const [groups, functions, templates, hs, phones, invites, [template], [campaign]] = await Promise.all([
    db.select().from(guestGroups).where(eq(guestGroups.eventId, id)),
    db
      .select()
      .from(eventFunctions)
      .where(eq(eventFunctions.eventId, id))
      .orderBy(asc(eventFunctions.date), asc(eventFunctions.startTime)),
    db.select().from(messageTemplates).where(eq(messageTemplates.eventId, id)),
    db.select().from(households).where(eq(households.eventId, id)),
    db
      .select()
      .from(phoneNumbers)
      .where(and(eq(phoneNumbers.eventId, id), eq(phoneNumbers.isPrimary, true))),
    db
      .select({ householdId: invitations.householdId, functionId: invitations.functionId })
      .from(invitations)
      .innerJoin(households, eq(households.id, invitations.householdId))
      .where(eq(households.eventId, id)),
    db.select().from(cardTemplates).where(eq(cardTemplates.eventId, id)),
    db.select().from(campaigns).where(eq(campaigns.eventId, id)).orderBy(desc(campaigns.createdAt)).limit(1),
  ]);
  const recipients = campaign
    ? await db.select().from(campaignRecipients).where(eq(campaignRecipients.campaignId, campaign.id))
    : [];

  const ctx = { event, groups, functions, templates, baseUrl };
  const priority = (groupId: string | null) => groups.find((g) => g.id === groupId)?.sendPriority ?? 1000;

  const rows = hs
    .map((h) => {
      const phone = phones.find((p) => p.householdId === h.id) ?? null;
      const invitedIds = invites.filter((i) => i.householdId === h.id).map((i) => i.functionId);
      const content = householdContent(h, invitedIds, ctx);
      const recipient = recipients.find((r) => r.householdId === h.id) ?? null;
      const problems: string[] = [];
      if (h.excluded) problems.push("Excluded");
      if (!phone) problems.push("No number");
      else if (!SENDABLE.includes(phone.numberStatus)) problems.push("Number needs fixing");
      else if (phone.numberStatus === "assumed_cc") problems.push("+91 not confirmed");
      if (phone?.whatsappStatus === "unreachable") problems.push("Not on WhatsApp");
      if (h.reviewState !== "approved") problems.push("Name not approved");
      if (invitedIds.length === 0) problems.push("Not invited to any function");
      if (!content.formalLine) problems.push("No name");
      return {
        h,
        phone,
        priority: priority(h.groupId),
        invitedIds,
        content,
        recipient,
        problems,
        changedSinceApproval: Boolean(
          recipient && recipient.status === "pending" && recipient.messageText !== content.message,
        ),
      };
    })
    .sort((a, b) => a.priority - b.priority || a.content.formalLine.localeCompare(b.content.formalLine));

  return { groups, functions, template: template ?? null, campaign: campaign ?? null, rows };
}

export type ReviewData = Awaited<ReturnType<typeof loadReview>>;

/**
 * Freezes what each ready household will receive. Re-approving updates households
 * that haven't been sent yet and adds new ones; sent households never change.
 */
export async function approve(db: Db, event: EventRow, review: ReviewData): Promise<{ added: number; updated: number }> {
  const ready = review.rows.filter((r) => r.problems.length === 0);
  let added = 0;
  let updated = 0;
  await db.transaction(async (tx) => {
    let campaign = review.campaign;
    if (!campaign) {
      [campaign] = await tx.insert(campaigns).values({ eventId: event.id }).returning();
    } else {
      await tx.update(campaigns).set({ approvedAt: new Date() }).where(eq(campaigns.id, campaign.id));
    }
    let position = 0;
    for (const r of ready) {
      position++;
      if (r.recipient) {
        if (r.recipient.status === "pending" || r.recipient.status === "skipped") {
          await tx
            .update(campaignRecipients)
            .set({ messageText: r.content.message, language: r.content.lang, phoneId: r.phone!.id, position })
            .where(eq(campaignRecipients.id, r.recipient.id));
          updated++;
        } else {
          await tx.update(campaignRecipients).set({ position }).where(eq(campaignRecipients.id, r.recipient.id));
        }
      } else {
        await tx.insert(campaignRecipients).values({
          campaignId: campaign.id,
          householdId: r.h.id,
          phoneId: r.phone!.id,
          position,
          language: r.content.lang,
          messageText: r.content.message,
        });
        added++;
      }
    }
    // Households that are no longer ready drop out of the queue unless already contacted.
    const readyIds = ready.map((r) => r.h.id);
    const drop = review.rows
      .filter((r) => r.recipient && !readyIds.includes(r.h.id) && r.recipient.status === "pending")
      .map((r) => r.recipient!.id);
    if (drop.length) await tx.delete(campaignRecipients).where(inArray(campaignRecipients.id, drop));
  });
  return { added, updated };
}
