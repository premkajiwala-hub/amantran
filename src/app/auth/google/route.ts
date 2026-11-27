import { cookies } from "next/headers";
import { generateCodeVerifier, generateState } from "arctic";
import { googleClient, isGoogleConfigured } from "@/lib/google";

export async function GET(request: Request) {
  if (!isGoogleConfigured()) {
    return Response.redirect(new URL("/login?error=google_not_configured", request.url));
  }
  const state = generateState();
  const verifier = generateCodeVerifier();
  const url = (await googleClient()).createAuthorizationURL(state, verifier, [
    "openid",
    "email",
    "profile",
  ]);
  const store = await cookies();
  const options = {
    httpOnly: true,
    secure: process.env.NODE_ENV === "production",
    sameSite: "lax" as const,
    path: "/",
    maxAge: 10 * 60,
  };
  store.set("google_oauth_state", state, options);
  store.set("google_code_verifier", verifier, options);
  return Response.redirect(url);
}
