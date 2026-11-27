import { eq } from "drizzle-orm";
import { getDb } from "@/db";
import { blobs, households } from "@/db/schema";
import { imageResponse } from "@/lib/blobs";

/** The household's personalized card. Anyone with the invitation link can open it. */
export async function GET(_request: Request, { params }: RouteContext<"/i/[token]/card.jpg">) {
  const { token } = await params;
  const db = await getDb();
  const [row] = await db
    .select({ bytes: blobs.bytes, contentType: blobs.contentType })
    .from(households)
    .innerJoin(blobs, eq(blobs.id, households.cardBlobId))
    .where(eq(households.inviteToken, token))
    .limit(1);
  if (!row) return new Response("Not found", { status: 404 });
  return imageResponse(row, 3600);
}
