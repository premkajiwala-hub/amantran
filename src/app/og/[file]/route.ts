import { eq } from "drizzle-orm";
import { getDb } from "@/db";
import { blobs, households } from "@/db/schema";

/** Link-preview image for /i/<token>, requested by WhatsApp as /og/<token>.jpg. */
export async function GET(_request: Request, { params }: RouteContext<"/og/[file]">) {
  const { file } = await params;
  const token = file.replace(/\.jpg$/, "");
  const db = await getDb();
  const [h] = await db
    .select({ previewBlobId: households.previewBlobId, cardBlobId: households.cardBlobId })
    .from(households)
    .where(eq(households.inviteToken, token))
    .limit(1);
  const blobId = h?.previewBlobId ?? h?.cardBlobId;
  if (!blobId) return new Response("Not found", { status: 404 });
  const [row] = await db.select().from(blobs).where(eq(blobs.id, blobId)).limit(1);
  if (!row) return new Response("Not found", { status: 404 });
  return new Response(new Uint8Array(row.bytes), {
    headers: {
      "Content-Type": row.contentType,
      // Link-preview crawlers don't send cookies; the token in the URL is the secret.
      "Cache-Control": "public, max-age=3600",
      "X-Content-Type-Options": "nosniff",
    },
  });
}
