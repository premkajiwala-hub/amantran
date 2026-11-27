// Checks the hosted-Postgres code path (node-postgres driver) that production uses.
// Runs only when TEST_DATABASE_URL points at an empty, migrated database:
//   TEST_DATABASE_URL=postgres://… npx vitest run src/db/postgres.integration.test.ts
import { afterAll, describe, expect, it, vi } from "vitest";
import pg from "pg";
import { drizzle } from "drizzle-orm/node-postgres";
import { eq } from "drizzle-orm";
import * as schema from "./schema";

vi.mock("server-only", () => ({}));

const url = process.env.TEST_DATABASE_URL;

describe.skipIf(!url)("hosted Postgres", () => {
  const pool = new pg.Pool({ connectionString: url, max: 2 });
  const db = drizzle(pool, { schema });
  afterAll(() => pool.end());

  it("round-trips the data types the app relies on", async () => {
    const [user] = await db.insert(schema.users).values({ email: `it-${Date.now()}@test.local` }).returning();
    const [event] = await db
      .insert(schema.events)
      .values({ ownerId: user.id, coupleNames: "Rita & Parth", localized: { gu: { coupleNames: "રીટા અને પાર્થ" } } })
      .returning();
    expect(event.localized.gu?.coupleNames).toBe("રીટા અને પાર્થ");

    // bytea: card images
    const bytes = Buffer.from([0xff, 0xd8, 0xff, 0x00, 0x7f, 0x80]);
    const [blob] = await db
      .insert(schema.blobs)
      .values({ eventId: event.id, contentType: "image/jpeg", size: bytes.length, bytes })
      .returning();
    const [readBack] = await db.select().from(schema.blobs).where(eq(schema.blobs.id, blob.id));
    expect(Buffer.isBuffer(readBack.bytes)).toBe(true);
    expect(readBack.bytes.equals(bytes)).toBe(true);

    // jsonb arrays, transactions and upserts: imports and RSVPs
    const [fn] = await db
      .insert(schema.eventFunctions)
      .values({ eventId: event.id, name: "Wedding", date: "2026-12-20" })
      .returning();
    const household = await db.transaction(async (tx) => {
      const [h] = await tx
        .insert(schema.households)
        .values({ eventId: event.id, rawName: "Prem", flags: ["single_word"], inviteToken: `t${Date.now()}abcdefghijk` })
        .returning();
      await tx.insert(schema.invitations).values({ householdId: h.id, functionId: fn.id });
      return h;
    });
    expect(household.flags).toEqual(["single_word"]);
    expect(fn.date).toBe("2026-12-20");

    for (const response of ["yes", "no"] as const) {
      await db
        .insert(schema.rsvps)
        .values({ householdId: household.id, functionId: fn.id, response, adults: 2 })
        .onConflictDoUpdate({
          target: [schema.rsvps.householdId, schema.rsvps.functionId],
          set: { response, updatedAt: new Date() },
        });
    }
    const answers = await db.select().from(schema.rsvps).where(eq(schema.rsvps.householdId, household.id));
    expect(answers).toHaveLength(1);
    expect(answers[0].response).toBe("no");

    // Deleting an event removes everything under it.
    await db.delete(schema.events).where(eq(schema.events.id, event.id));
    expect(await db.select().from(schema.households).where(eq(schema.households.id, household.id))).toHaveLength(0);
    expect(await db.select().from(schema.blobs).where(eq(schema.blobs.id, blob.id))).toHaveLength(0);
  });
});
