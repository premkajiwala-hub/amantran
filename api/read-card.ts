import Anthropic from "@anthropic-ai/sdk";
import { betaZodOutputFormat } from "@anthropic-ai/sdk/helpers/beta/zod";
import { z } from "zod";
import { CARD_READING_PROMPT, CardReadingSchema } from "../src/lib/card-schema.js";
import { checkPilotCode, json, preflight } from "./_shared.js";

const Body = z.object({
  /** JPEG or PNG, base64 without the data: prefix. At most 2576 px on the long edge. */
  image: z.string().min(100).max(6_000_000),
  mediaType: z.enum(["image/jpeg", "image/png"]),
  width: z.number().int().positive(),
  height: z.number().int().positive(),
});

export function OPTIONS(request: Request) {
  return preflight(request);
}

/** Reads an invitation card: couple, functions, and where each guest's name goes. */
export async function POST(request: Request) {
  const denied = checkPilotCode(request);
  if (denied) return denied;

  const parsed = Body.safeParse(await request.json().catch(() => null));
  if (!parsed.success) return json(request, { error: "bad_request", message: "Send the card image." }, 400);
  const { image, mediaType, width, height } = parsed.data;

  const client = new Anthropic();
  try {
    const response = await client.beta.messages.parse({
      model: "claude-opus-5-5",
      max_tokens: 16000,
      // If the request is declined by a safety classifier, retry on the fallback model automatically.
      betas: ["server-side-fallback-2026-07-01"],
      fallbacks: "default",
      output_config: { effort: "medium", format: betaZodOutputFormat(CardReadingSchema) },
      system: CARD_READING_PROMPT,
      messages: [
        {
          role: "user",
          content: [
            { type: "image", source: { type: "base64", media_type: mediaType, data: image } },
            { type: "text", text: `This card image is ${width} × ${height} pixels. Read it.` },
          ],
        },
      ],
    });

    if (response.stop_reason === "refusal") {
      return json(request, { error: "declined", message: "The card couldn't be read. Fill in the details by hand." }, 422);
    }
    if (!response.parsed_output) {
      return json(request, { error: "unreadable", message: "The card couldn't be read. Try a clearer image." }, 422);
    }
    return json(request, { reading: response.parsed_output, sentSize: { width, height } });
  } catch (error) {
    if (error instanceof Anthropic.RateLimitError) {
      return json(request, { error: "busy", message: "Too many cards at once. Try again in a minute." }, 429);
    }
    if (error instanceof Anthropic.AuthenticationError) {
      return json(request, { error: "server_not_configured", message: "The server's Claude API key is invalid." }, 500);
    }
    if (error instanceof Anthropic.APIError) {
      return json(request, { error: "ai_error", message: `Card reading failed (${error.status}). Try again.` }, 502);
    }
    return json(request, { error: "ai_error", message: "Card reading failed. Try again." }, 502);
  }
}
