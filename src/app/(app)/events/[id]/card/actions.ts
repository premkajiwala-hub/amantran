"use server";

import { revalidatePath } from "next/cache";
import { eq } from "drizzle-orm";
import { z } from "zod";
import { cardTemplates, LANGS, type CardSlot } from "@/db/schema";
import { deleteBlob, storeImage } from "@/lib/blobs";
import { requireEvent } from "@/lib/dal";

const fontRecord = z.object({ en: z.string().max(40), hi: z.string().max(40), gu: z.string().max(40) });

const Slot = z.object({
  id: z.string().min(1).max(40),
  kind: z.enum(["name", "functions"]),
  x: z.number().min(0),
  y: z.number().min(0),
  width: z.number().min(10),
  height: z.number().min(10),
  fonts: fontRecord,
  color: z.string().regex(/^#[0-9a-fA-F]{6}$/),
  align: z.enum(["left", "center", "right"]),
  maxLines: z.union([z.literal(1), z.literal(2)]),
  minSize: z.number().int().min(6).max(400),
  maxSize: z.number().int().min(6).max(600),
  prefix: z.partialRecord(z.enum(LANGS), z.string().max(40)),
});

function defaultSlots(width: number, height: number): CardSlot[] {
  return [
    {
      id: "name",
      kind: "name",
      x: Math.round(width * 0.1),
      y: Math.round(height * 0.2),
      width: Math.round(width * 0.8),
      height: Math.round(height * 0.08),
      fonts: { en: "playfair", hi: "tiro-deva", gu: "noto-serif-gu" },
      color: "#7a1626",
      align: "center",
      maxLines: 2,
      minSize: Math.max(14, Math.round(width / 50)),
      maxSize: Math.round(width / 14),
      prefix: {},
    },
  ];
}

export async function uploadCardImage(
  eventId: string,
  formData: FormData,
  slots?: CardSlot[],
): Promise<{ error?: string }> {
  const { db } = await requireEvent(eventId);
  const file = formData.get("file");
  const width = Number(formData.get("width"));
  const height = Number(formData.get("height"));
  if (!(file instanceof File) || !width || !height) return { error: "Choose an image." };

  let blobId: string;
  try {
    blobId = await storeImage(db, eventId, file);
  } catch (e) {
    return { error: e instanceof Error ? e.message : "Upload failed." };
  }

  const [existing] = await db.select().from(cardTemplates).where(eq(cardTemplates.eventId, eventId));
  const nextSlots = slots ?? (existing?.width === width && existing.height === height && existing.slots.length
    ? existing.slots
    : defaultSlots(width, height));
  if (existing) {
    await db
      .update(cardTemplates)
      .set({ imageBlobId: blobId, width, height, slots: nextSlots, stressCheckedAt: null })
      .where(eq(cardTemplates.id, existing.id));
    await deleteBlob(db, existing.imageBlobId);
  } else {
    await db.insert(cardTemplates).values({ eventId, imageBlobId: blobId, width, height, slots: nextSlots });
  }
  revalidatePath(`/events/${eventId}`, "layout");
  return {};
}

export async function saveCardSlots(eventId: string, input: CardSlot[]): Promise<{ error?: string }> {
  const { db } = await requireEvent(eventId);
  const parsed = z.array(Slot).max(4).safeParse(input);
  if (!parsed.success) return { error: "Check the text box settings." };
  if (!parsed.data.some((s) => s.kind === "name")) return { error: "The card needs a name box." };
  if (parsed.data.some((s) => s.minSize > s.maxSize)) {
    return { error: "Smallest size must be below the largest size." };
  }
  await db
    .update(cardTemplates)
    .set({ slots: parsed.data as CardSlot[], stressCheckedAt: null })
    .where(eq(cardTemplates.eventId, eventId));
  revalidatePath(`/events/${eventId}`, "layout");
  return {};
}

export async function markStressChecked(eventId: string): Promise<void> {
  const { db } = await requireEvent(eventId);
  await db
    .update(cardTemplates)
    .set({ stressCheckedAt: new Date() })
    .where(eq(cardTemplates.eventId, eventId));
  revalidatePath(`/events/${eventId}`, "layout");
}
