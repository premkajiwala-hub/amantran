import { cookies } from "next/headers";
import { decodeIdToken } from "arctic";
import { googleClient } from "@/lib/google";
import { createSession } from "@/lib/session";
import { isEmailAllowed, upsertUser } from "@/lib/dal";

type GoogleClaims = { email?: string; email_verified?: boolean; name?: string };

export async function GET(request: Request) {
  const url = new URL(request.url);
  const fail = (code: string) => Response.redirect(new URL(`/login?error=${code}`, request.url));

  const store = await cookies();
  const expectedState = store.get("google_oauth_state")?.value;
  const verifier = store.get("google_code_verifier")?.value;
  store.delete("google_oauth_state");
  store.delete("google_code_verifier");

  const code = url.searchParams.get("code");
  const state = url.searchParams.get("state");
  if (!code || !state || !expectedState || !verifier || state !== expectedState) {
    return fail("sign_in_failed");
  }

  let claims: GoogleClaims;
  try {
    const tokens = await (await googleClient()).validateAuthorizationCode(code, verifier);
    claims = decodeIdToken(tokens.idToken()) as GoogleClaims;
  } catch {
    return fail("sign_in_failed");
  }

  if (!claims.email || claims.email_verified !== true) return fail("email_not_verified");
  if (!isEmailAllowed(claims.email)) return fail("not_allowed");

  const user = await upsertUser(claims.email, claims.name ?? null);
  await createSession(user.id);
  return Response.redirect(new URL("/events", request.url));
}
