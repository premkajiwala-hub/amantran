import { getDb } from "@/db";
import { purgeExpiredEvents } from "@/lib/purge";

/** Daily clean-up (Vercel Cron sends `Authorization: Bearer $CRON_SECRET`). */
export async function GET(request: Request) {
  const secret = process.env.CRON_SECRET;
  if (!secret || request.headers.get("authorization") !== `Bearer ${secret}`) {
    return new Response("Unauthorized", { status: 401 });
  }
  const deleted = await purgeExpiredEvents(await getDb());
  return Response.json({ deleted });
}
