import { isDevLoginEnabled } from "@/lib/google";
import { createSession } from "@/lib/session";
import { upsertUser } from "@/lib/dal";

/** Local development only: signs in as a test host without Google. */
export async function POST(request: Request) {
  if (!isDevLoginEnabled()) return new Response("Not found", { status: 404 });
  const user = await upsertUser("host@amantran.local", "Test Host");
  await createSession(user.id);
  return Response.redirect(new URL("/events", request.url), 303);
}
