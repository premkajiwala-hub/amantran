"use server";

import { z } from "zod";
import { appUrl } from "@/lib/url";
import { loadInvitation, rsvpOpen, saveRsvps } from "@/lib/invitation";

const Answers = z.object({
  answers: z
    .array(
      z.object({
        functionId: z.string().max(64),
        response: z.enum(["yes", "no", "maybe"]),
        adults: z.number().int().min(0).max(50),
        children: z.number().int().min(0).max(50),
      }),
    )
    .min(1)
    .max(30),
  note: z
    .string()
    .trim()
    .max(500)
    .transform((v) => v || null),
});

// A light brake on repeated submissions from one link.
const recent = new Map<string, number[]>();
function tooMany(token: string): boolean {
  const now = Date.now();
  const hits = (recent.get(token) ?? []).filter((t) => now - t < 60_000);
  hits.push(now);
  recent.set(token, hits);
  return hits.length > 10;
}

export async function submitRsvp(
  token: string,
  input: z.input<typeof Answers>,
): Promise<{ ok: boolean; error?: string }> {
  if (tooMany(token)) return { ok: false, error: "Please wait a minute and try again." };
  const parsed = Answers.safeParse(input);
  if (!parsed.success) return { ok: false, error: "invalid" };
  const inv = await loadInvitation(token, await appUrl());
  if (!inv) return { ok: false, error: "invalid" };
  if (!rsvpOpen(inv.event)) return { ok: false, error: "closed" };
  await saveRsvps(
    inv.household.id,
    inv.functions.map((f) => f.id),
    parsed.data.answers,
    parsed.data.note,
    "page",
  );
  return { ok: true };
}
