import type { Metadata } from "next";
import { asc, desc, eq } from "drizzle-orm";
import { Card, LinkButton, PageHeader } from "@/components/ui";
import { campaignRecipients, campaigns, guestGroups, households, phoneNumbers } from "@/db/schema";
import { decrypt } from "@/lib/crypto";
import { requireEvent } from "@/lib/dal";
import { formalLineFor } from "@/lib/household-text";
import { whatsappLink } from "@/lib/phone";
import { setRecipientStatus } from "./actions";
import { SendQueue, type QueueItem } from "./send-queue";

export const metadata: Metadata = { title: "Send" };

export default async function SendPage({ params, searchParams }: PageProps<"/events/[id]/send">) {
  const { id } = await params;
  const { open } = await searchParams;
  const target = open === "web" ? "web" : "app";
  const { db } = await requireEvent(id);

  const [campaign] = await db
    .select()
    .from(campaigns)
    .where(eq(campaigns.eventId, id))
    .orderBy(desc(campaigns.createdAt))
    .limit(1);

  if (!campaign) {
    return (
      <>
        <PageHeader title="Send invitations" />
        <Card className="flex flex-col items-start gap-3 text-sm text-muted">
          Approve your invitations first. That prepares each household&apos;s card and message.
          <LinkButton href={`/events/${id}/review`}>Go to review</LinkButton>
        </Card>
      </>
    );
  }

  const [rows, groups] = await Promise.all([
    db
      .select({
        r: campaignRecipients,
        h: households,
        masked: phoneNumbers.masked,
        e164Enc: phoneNumbers.e164Enc,
      })
      .from(campaignRecipients)
      .innerJoin(households, eq(households.id, campaignRecipients.householdId))
      .leftJoin(phoneNumbers, eq(phoneNumbers.id, campaignRecipients.phoneId))
      .where(eq(campaignRecipients.campaignId, campaign.id))
      .orderBy(asc(campaignRecipients.position)),
    db.select().from(guestGroups).where(eq(guestGroups.eventId, id)),
  ]);

  const items: QueueItem[] = rows.map((row) => ({
    id: row.r.id,
    label:
      formalLineFor(row.h, groups.find((g) => g.id === row.h.groupId) ?? null, row.r.language) ||
      row.h.rawName,
    masked: row.masked ?? "",
    status: row.r.status,
    lang: row.r.language,
    message: row.r.messageText,
    cardUrl: row.h.cardBlobId ? `/i/${row.h.inviteToken}/card.jpg` : null,
    inviteUrl: `/i/${row.h.inviteToken}`,
  }));

  const currentRow = rows.find((row) => row.r.status === "opened") ?? rows.find((row) => row.r.status === "pending");
  let link: string | null = null;
  if (currentRow?.e164Enc) {
    // Only the household on screen gets its number decrypted.
    link = whatsappLink(decrypt(currentRow.e164Enc), currentRow.r.messageText, target);
  }

  async function setStatus(recipientId: string, status: QueueItem["status"]) {
    "use server";
    return setRecipientStatus(id, recipientId, status);
  }

  return (
    <>
      <PageHeader
        title="Send invitations"
        description="Amantran opens WhatsApp with each message typed in. You tap Send in WhatsApp, then come back here for the next one."
      />
      <SendQueue
        items={items}
        currentId={currentRow?.r.id ?? null}
        link={link}
        target={target}
        setStatus={setStatus}
      />
    </>
  );
}
