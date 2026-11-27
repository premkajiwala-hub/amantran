import "server-only";
import { and, count, desc, eq, inArray, isNotNull } from "drizzle-orm";
import type { Db } from "@/db";
import {
  campaignRecipients,
  campaigns,
  cardTemplates,
  eventFunctions,
  guestGroups,
  households,
  messageTemplates,
  phoneNumbers,
  rsvps,
} from "@/db/schema";

export type StepProgress = {
  path: string;
  title: string;
  detail: string;
  done: boolean;
  warning?: boolean;
};

const plural = (n: number, one: string, many = `${one}s`) => `${n} ${n === 1 ? one : many}`;

export async function getEventProgress(db: Db, eventId: string): Promise<StepProgress[]> {
  const [[fns], [hs], [badNumbers], [review], [groups], [template], [custom], [campaign], [replies]] =
    await Promise.all([
      db.select({ n: count() }).from(eventFunctions).where(eq(eventFunctions.eventId, eventId)),
      db.select({ n: count() }).from(households).where(eq(households.eventId, eventId)),
      db
        .select({ n: count() })
        .from(phoneNumbers)
        .where(
          and(
            eq(phoneNumbers.eventId, eventId),
            eq(phoneNumbers.isPrimary, true),
            inArray(phoneNumbers.numberStatus, ["needs_cc", "invalid", "assumed_cc"]),
          ),
        ),
      db
        .select({ n: count() })
        .from(households)
        .where(and(eq(households.eventId, eventId), eq(households.reviewState, "needs_review"))),
      db.select({ n: count() }).from(guestGroups).where(eq(guestGroups.eventId, eventId)),
      db
        .select({ image: cardTemplates.imageBlobId, checked: cardTemplates.stressCheckedAt })
        .from(cardTemplates)
        .where(eq(cardTemplates.eventId, eventId)),
      db.select({ n: count() }).from(messageTemplates).where(eq(messageTemplates.eventId, eventId)),
      db
        .select({ id: campaigns.id })
        .from(campaigns)
        .where(eq(campaigns.eventId, eventId))
        .orderBy(desc(campaigns.createdAt))
        .limit(1),
      db
        .select({ n: count() })
        .from(rsvps)
        .innerJoin(households, eq(households.id, rsvps.householdId))
        .where(and(eq(households.eventId, eventId), isNotNull(rsvps.response))),
    ]);

  let queued = 0;
  let sent = 0;
  if (campaign) {
    const rows = await db
      .select({ status: campaignRecipients.status, n: count() })
      .from(campaignRecipients)
      .where(eq(campaignRecipients.campaignId, campaign.id))
      .groupBy(campaignRecipients.status);
    queued = rows.reduce((s, r) => s + r.n, 0);
    sent = rows.find((r) => r.status === "sent")?.n ?? 0;
  }

  return [
    {
      path: "/setup",
      title: "1. Event details",
      detail: fns.n ? `${plural(fns.n, "function")} added` : "Add the couple and functions",
      done: fns.n > 0,
    },
    {
      path: "/guests",
      title: "2. Guests",
      detail: hs.n
        ? `${plural(hs.n, "household")}${badNumbers.n ? ` · ${plural(badNumbers.n, "number")} to fix or confirm` : ""}`
        : "Import your guest list",
      done: hs.n > 0 && badNumbers.n === 0,
      warning: badNumbers.n > 0,
    },
    {
      path: "/names",
      title: "3. Names",
      detail: hs.n ? (review.n ? `${plural(review.n, "name")} to review` : "All names reviewed") : "After guests",
      done: hs.n > 0 && review.n === 0,
      warning: review.n > 0,
    },
    {
      path: "/groups",
      title: "4. Groups and functions",
      detail: `${plural(groups.n, "group")}, each with its own language and name style`,
      done: groups.n > 0 && fns.n > 0,
    },
    {
      path: "/card",
      title: "5. Card",
      detail: !template?.image ? "Upload your card or use a simple one" : template.checked ? "Checked" : "Check the hard cases",
      done: Boolean(template?.image && template.checked),
      warning: Boolean(template?.image && !template.checked),
    },
    {
      path: "/messages",
      title: "6. Messages",
      detail: custom.n ? `${plural(custom.n, "custom message")}` : "Using the ready-made messages",
      done: true,
    },
    {
      path: "/review",
      title: "7. Review",
      detail: campaign ? `${plural(queued, "household")} approved` : "Approve to prepare every card",
      done: Boolean(campaign),
    },
    {
      path: "/send",
      title: "8. Send",
      detail: campaign ? `${sent} of ${queued} sent` : "After review",
      done: Boolean(campaign) && queued > 0 && sent === queued,
    },
    {
      path: "/rsvps",
      title: "RSVPs",
      detail: replies.n ? `${plural(replies.n, "reply", "replies")} so far` : "Replies appear as guests answer",
      done: false,
    },
  ];
}
