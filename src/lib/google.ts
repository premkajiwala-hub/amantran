import "server-only";
import { Google } from "arctic";
import { appUrl } from "./url";

export function isGoogleConfigured(): boolean {
  return Boolean(process.env.GOOGLE_CLIENT_ID && process.env.GOOGLE_CLIENT_SECRET);
}

export async function googleClient(): Promise<Google> {
  const id = process.env.GOOGLE_CLIENT_ID;
  const secret = process.env.GOOGLE_CLIENT_SECRET;
  if (!id || !secret) throw new Error("Google sign-in is not configured.");
  return new Google(id, secret, `${await appUrl()}/auth/google/callback`);
}

export function isDevLoginEnabled(): boolean {
  return process.env.NODE_ENV !== "production";
}
