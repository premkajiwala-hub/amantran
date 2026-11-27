import "server-only";
import { cache } from "react";
import { notFound, redirect } from "next/navigation";
import { and, eq } from "drizzle-orm";
import { getDb } from "@/db";
import { events, users } from "@/db/schema";
import { readSessionUserId } from "./session";

export type CurrentUser = typeof users.$inferSelect;
export type EventRow = typeof events.$inferSelect;

export const getCurrentUser = cache(async (): Promise<CurrentUser | null> => {
  const userId = await readSessionUserId();
  if (!userId) return null;
  const db = await getDb();
  const [user] = await db.select().from(users).where(eq(users.id, userId)).limit(1);
  return user ?? null;
});

export async function requireUser(): Promise<CurrentUser> {
  const user = await getCurrentUser();
  if (!user) redirect("/login");
  return user;
}

/** Loads an event owned by the signed-in user, or responds 404. */
export const requireEvent = cache(async (eventId: string) => {
  const user = await requireUser();
  const db = await getDb();
  const [event] = await db
    .select()
    .from(events)
    .where(and(eq(events.id, eventId), eq(events.ownerId, user.id)))
    .limit(1);
  if (!event) notFound();
  return { user, event, db };
});

/** Finds or creates the user for a verified email address. */
export async function upsertUser(email: string, name: string | null): Promise<CurrentUser> {
  const db = await getDb();
  const normalized = email.trim().toLowerCase();
  const [existing] = await db.select().from(users).where(eq(users.email, normalized)).limit(1);
  if (existing) return existing;
  const [created] = await db.insert(users).values({ email: normalized, name }).returning();
  return created;
}

export function isEmailAllowed(email: string): boolean {
  const list = (process.env.ALLOWED_EMAILS ?? "")
    .split(",")
    .map((e) => e.trim().toLowerCase())
    .filter(Boolean);
  return list.length === 0 || list.includes(email.trim().toLowerCase());
}
