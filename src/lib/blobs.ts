import "server-only";
import { eq } from "drizzle-orm";
import type { Db } from "@/db";
import { blobs } from "@/db/schema";

export const MAX_BLOB_BYTES = 4 * 1024 * 1024;
const IMAGE_TYPES = ["image/jpeg", "image/png", "image/webp"];

export async function storeImage(db: Db, eventId: string, file: File): Promise<string> {
  if (!IMAGE_TYPES.includes(file.type)) throw new Error("Use a JPG, PNG or WebP image.");
  if (file.size > MAX_BLOB_BYTES) throw new Error("The image is larger than 4 MB.");
  const bytes = Buffer.from(await file.arrayBuffer());
  const [row] = await db
    .insert(blobs)
    .values({ eventId, contentType: file.type, size: bytes.length, bytes })
    .returning({ id: blobs.id });
  return row.id;
}

export function imageResponse(blob: { bytes: Buffer; contentType: string }, maxAge = 3600): Response {
  return new Response(new Uint8Array(blob.bytes), {
    headers: {
      "Content-Type": blob.contentType,
      "Cache-Control": `private, max-age=${maxAge}`,
      "X-Content-Type-Options": "nosniff",
    },
  });
}

export async function deleteBlob(db: Db, id: string | null | undefined): Promise<void> {
  if (id) await db.delete(blobs).where(eq(blobs.id, id));
}
