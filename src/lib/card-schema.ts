import { z } from "zod";

/** What Claude returns after reading an invitation card. Shared by the server and the app. */
export const CardReadingSchema = z.object({
  is_invitation: z.boolean().describe("False if the image is not an invitation card."),
  language: z
    .enum(["en", "hi", "gu", "other"])
    .describe("Main language of the card's text: English, Hindi, Gujarati or other."),
  couple_names: z.string().describe("The couple's names exactly as written on the card, e.g. 'Rita & Parth'. Empty if not found."),
  couple_names_english: z.string().describe("The couple's names in English letters."),
  host_line: z
    .string()
    .describe("Who is inviting, as written on the card (e.g. 'Shri Ramesh & Smt. Kokila Shah'). Empty if not found."),
  functions: z
    .array(
      z.object({
        name: z.string().describe("Function name as written, e.g. 'Mehendi', 'શુભ લગ્ન'."),
        date: z.string().describe("ISO date YYYY-MM-DD when day, month and year are all known; otherwise empty."),
        date_text: z.string().describe("The date exactly as written on the card."),
        time: z.string().describe("Start time as HH:MM (24-hour) if written; otherwise empty."),
        venue: z.string().describe("Venue name as written; empty if not given."),
        address: z.string().describe("Address or place as written; empty if not given."),
      }),
    )
    .describe("Every function or ceremony on the card, in the order they happen."),
  guest_blanks: z
    .array(
      z.object({
        kind: z
          .enum(["name", "guest_count", "other"])
          .describe("name = where the guest's name is written; guest_count = number of persons or 'family'; other = any other per-guest blank."),
        label: z.string().describe("Short English label, e.g. 'Guest name', 'No. of persons'."),
        x: z.number().describe("Left edge of the empty writing area, in image pixels."),
        y: z.number().describe("Top edge of the empty writing area, in image pixels."),
        width: z.number().describe("Width of the empty writing area, in image pixels."),
        height: z.number().describe("Height of the empty writing area, in image pixels."),
        text_color: z.string().describe("Hex colour of the card's text near this blank, e.g. '#7a1626'."),
      }),
    )
    .describe("Places on the card meant to be filled in differently for each guest."),
  name_blank_found: z
    .boolean()
    .describe("True if the card has a clear blank for the guest's name; false if the name area is a best guess."),
});

export type CardReading = z.infer<typeof CardReadingSchema>;

export const CARD_READING_PROMPT = `You read Indian wedding invitation cards (often called kankotri or patrika) so an app can write each guest's name on the card.

The card may be in Gujarati, Hindi, English or a mix.

1. Extract the couple's names, who is inviting, and every function (for example Ganesh Sthapana, Mehendi, Haldi/Pithi, Mameru, Sangeet, Garba, Wedding/Shubh Lagna, Reception) with its date, time, venue and address exactly as printed. Don't invent details that aren't on the card.

2. Find where each guest's name should be written. Look for an empty line, dotted line or empty band after words like "Shri", "Smt.", "To", "Dear", "શ્રી", "સ્નેહી", "આદરણીય", "श्री", "प्रिय", "आदरणीय", or an empty space near the top meant for the guest. Return the empty area itself, not the printed word before it, and never a box that overlaps printed text. If there is no clear blank, choose the best empty space near the top or near the greeting where a name fits without covering anything, and set name_blank_found to false. Always return exactly one blank of kind "name".

3. Also return other blanks meant to be filled per guest, such as the number of persons invited.

Coordinates are in the pixels of the image you are given, with (0, 0) at the top-left.`;

/** Converts a blank's box from the image that was sent to the card's own pixel size, clamped to the card. */
export function scaleBox(
  blank: { x: number; y: number; width: number; height: number },
  sentSize: { width: number; height: number },
  cardSize: { width: number; height: number },
) {
  const kx = cardSize.width / sentSize.width;
  const ky = cardSize.height / sentSize.height;
  const x = Math.max(0, Math.min(cardSize.width - 10, Math.round(blank.x * kx)));
  const y = Math.max(0, Math.min(cardSize.height - 10, Math.round(blank.y * ky)));
  const width = Math.max(10, Math.min(cardSize.width - x, Math.round(blank.width * kx)));
  const height = Math.max(10, Math.min(cardSize.height - y, Math.round(blank.height * ky)));
  return { x, y, width, height };
}
