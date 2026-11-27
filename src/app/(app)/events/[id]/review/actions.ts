"use server";

import { revalidatePath } from "next/cache";
import { and, eq } from "drizzle-orm";
import { auditLog, households } from "@/db/schema";
import { deleteBlob, storeImage } from "@/lib/blobs";
import { approve, loadReview } from "@/lib/campaign";
import { requireEvent } from "@/lib/dal";
import { appUrl } from "@/lib/url";

/** Stores one household's rendered card and link-preview image. */
export async function saveHouseholdCards(
  eventId: string,
  householdId: string,
  cardHash: string,
  formData: FormData,
): Promise<{ error?: string }> {
  const { db } = await requireEvent(eventId);
  const card = formData.get("card");
  const preview = formData.get("preview");
  if (!(card instanceof File) || !(preview instanceof File)) return { error: "Missing images" };
  const [h] = await db
    .select({ cardBlobId: households.cardBlobId, previewBlobId: households.previewBlobId })
    .from(households)
    .where(and(eq(households.id, householdId), eq(households.eventId, eventId)));
  if (!h) return { error: "Unknown guest" };
  try {
    const cardBlobId = await storeImage(db, eventId, card);
    const previewBlobId = await storeImage(db, eventId, preview);
    await db
      .update(households)
      .set({ cardBlobId, previewBlobId, cardHash: cardHash.slice(0, 128) })
      .where(eq(households.id, householdId));
    await deleteBlob(db, h.cardBlobId);
    await deleteBlob(db, h.previewBlobId);
  } catch (e) {
    return { error: e instanceof Error ? e.message : "Upload failed" };
  }
  return {};
}

export async function approveCampaign(eventId: string): Promise<{ error?: string; added?: number; updated?: number }> {
  const { db, event, user } = await requireEvent(eventId);
  const review = await loadReview(db, event, await appUrl());
  if (review.functions.length === 0) return { error: "Add at least one function first." };
  if (review.template && !review.template.stressCheckedAt) {
    return { error: "Check the card's hard cases in step 5 first." };
  }
  const ready = review.rows.filter((r) => r.problems.length === 0);
  if (ready.length === 0) return { error: "No household is ready yet." };
  if (review.template) {
    const missingCards = ready.filter((r) => !r.h.cardBlobId);
    if (missingCards.length) return { error: `${missingCards.length} cards haven't been prepared yet.` };
  }
  const result = await approve(db, event, review);
  await db.insert(auditLog).values({ eventId, actorId: user.id, action: "campaign.approved", data: result });
  revalidatePath(`/events/${eventId}`, "layout");
  return result;
}
