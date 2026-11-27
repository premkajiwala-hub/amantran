import { and, eq } from "drizzle-orm";
import { getDb } from "@/db";
import { blobs, events } from "@/db/schema";
import { getCurrentUser } from "@/lib/dal";
import { imageResponse } from "@/lib/blobs";

/** Serves an uploaded file to the host who owns its event. */
export async function GET(_request: Request, { params }: RouteContext<"/files/[blobId]">) {
  const { blobId } = await params;
  const user = await getCurrentUser();
  if (!user) return new Response("Not found", { status: 404 });
  const db = await getDb();
  const [row] = await db
    .select({ bytes: blobs.bytes, contentType: blobs.contentType })
    .from(blobs)
    .innerJoin(events, eq(events.id, blobs.eventId))
    .where(and(eq(blobs.id, blobId), eq(events.ownerId, user.id)))
    .limit(1);
  if (!row) return new Response("Not found", { status: 404 });
  return imageResponse(row, 86400);
}
