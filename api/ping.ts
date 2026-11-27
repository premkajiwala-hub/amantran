import { checkPilotCode, json, preflight } from "./_shared.js";

export function OPTIONS(request: Request) {
  return preflight(request);
}

/** Lets the app check its server address and pilot code (Settings → Save and test). */
export function POST(request: Request) {
  return checkPilotCode(request) ?? json(request, { ok: true });
}
