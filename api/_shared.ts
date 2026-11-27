// Helpers shared by the server functions. Files starting with "_" aren't deployed as endpoints.
import { timingSafeEqual } from "node:crypto";

/** Origins allowed to call the API: the Android app's WebView and local development. */
const ALLOWED_ORIGINS = ["https://localhost", "http://localhost", "http://localhost:3000"];

export function corsHeaders(request: Request): Record<string, string> {
  const origin = request.headers.get("origin") ?? "";
  return {
    "Access-Control-Allow-Origin": ALLOWED_ORIGINS.includes(origin) ? origin : ALLOWED_ORIGINS[0],
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Allow-Headers": "content-type, x-amantran-code",
    "Access-Control-Max-Age": "86400",
    Vary: "Origin",
  };
}

export function json(request: Request, body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", ...corsHeaders(request) },
  });
}

export function preflight(request: Request): Response {
  return new Response(null, { status: 204, headers: corsHeaders(request) });
}

/** The pilot code keeps strangers from spending the Claude budget. */
export function checkPilotCode(request: Request): Response | null {
  const expected = process.env.PILOT_CODE;
  if (!expected) return json(request, { error: "server_not_configured", message: "PILOT_CODE isn't set on the server." }, 500);
  const given = request.headers.get("x-amantran-code") ?? "";
  const a = Buffer.from(given);
  const b = Buffer.from(expected);
  if (a.length !== b.length || !timingSafeEqual(a, b)) {
    return json(request, { error: "bad_code", message: "The pilot code is wrong." }, 401);
  }
  if (!process.env.ANTHROPIC_API_KEY) {
    return json(request, { error: "server_not_configured", message: "ANTHROPIC_API_KEY isn't set on the server." }, 500);
  }
  return null;
}
