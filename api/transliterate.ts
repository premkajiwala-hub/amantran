import Anthropic from "@anthropic-ai/sdk";
import { betaZodOutputFormat } from "@anthropic-ai/sdk/helpers/beta/zod";
import { z } from "zod";
import { checkPilotCode, json, preflight } from "./_shared.js";

const Body = z.object({
  target: z.enum(["gu", "hi"]),
  names: z.array(z.string().max(120)).min(1).max(300),
});

const Output = z.object({
  names: z.array(z.string()).describe("The converted names, in the same order as the input."),
});

const LANGUAGE = { gu: "Gujarati", hi: "Hindi (Devanagari)" } as const;

export function OPTIONS(request: Request) {
  return preflight(request);
}

/** Writes guests' names in Gujarati or Hindi letters, the way Indian families write them on cards. */
export async function POST(request: Request) {
  const denied = checkPilotCode(request);
  if (denied) return denied;

  const parsed = Body.safeParse(await request.json().catch(() => null));
  if (!parsed.success) return json(request, { error: "bad_request", message: "Send up to 300 names." }, 400);
  const { target, names } = parsed.data;

  const client = new Anthropic();
  try {
    const response = await client.beta.messages.parse({
      model: "claude-opus-5-5",
      max_tokens: 16000,
      betas: ["server-side-fallback-2026-07-01"],
      fallbacks: "default",
      output_config: { effort: "low", format: betaZodOutputFormat(Output) },
      system: `You write Indian personal names in ${LANGUAGE[target]} script, as a family would write them on a wedding invitation. Keep honorifics in their usual ${LANGUAGE[target]} form (Shri → ${target === "gu" ? "શ્રી" : "श्री"}, bhai → ${target === "gu" ? "ભાઈ" : "भाई"}, ben → ${target === "gu" ? "બેન" : "बेन"}, & Family → ${target === "gu" ? "અને પરિવાર" : "एवं परिवार"}). Names already in that script stay as they are. Return exactly one output per input, in order.`,
      messages: [{ role: "user", content: JSON.stringify(names) }],
    });
    const out = response.parsed_output?.names;
    if (response.stop_reason === "refusal" || !out || out.length !== names.length) {
      return json(request, { error: "unreadable", message: "Couldn't convert the names. Try again." }, 422);
    }
    return json(request, { names: out });
  } catch (error) {
    if (error instanceof Anthropic.RateLimitError) {
      return json(request, { error: "busy", message: "Busy. Try again in a minute." }, 429);
    }
    if (error instanceof Anthropic.APIError) {
      return json(request, { error: "ai_error", message: `Conversion failed (${error.status}).` }, 502);
    }
    return json(request, { error: "ai_error", message: "Conversion failed." }, 502);
  }
}
