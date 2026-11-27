import { canvasToBlob, drawCard } from "./card-render";
import { formatDate, formatTime } from "./i18n";
import type { Lang } from "./langs";
import { renderMessage, type MessageVars } from "./templates";
import type { EventFunction, Guest, Project } from "./types";

/** The text written in each of the card's blanks for one guest. */
export function guestTexts(project: Project, guest: Pick<Guest, "name" | "extras">): Record<string, string> {
  const texts: Record<string, string> = {};
  for (const slot of project.slots) {
    texts[slot.id] = slot.kind === "name" ? guest.name : (guest.extras[slot.id] ?? slot.defaultValue ?? "");
  }
  return texts;
}

/** Draws one guest's card. Returns the ids of blanks whose text didn't fit. */
export async function renderGuestCard(
  canvas: HTMLCanvasElement,
  image: HTMLImageElement,
  project: Project,
  guest: Pick<Guest, "name" | "extras">,
  scale = 1,
): Promise<string[]> {
  const card = { source: image, width: project.card!.width, height: project.card!.height };
  return drawCard(canvas, card, project.slots, guestTexts(project, guest), scale);
}

/** The guest's card as a base64 JPEG, ready to hand to WhatsApp. */
export async function guestCardJpeg(image: HTMLImageElement, project: Project, guest: Guest): Promise<string> {
  const canvas = document.createElement("canvas");
  await renderGuestCard(canvas, image, project, guest);
  const blob = await canvasToBlob(canvas, 0.88);
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(blob);
  });
}

function dateFor(f: EventFunction | undefined, lang: Lang): string {
  if (!f) return "";
  if (f.date) return formatDate(f.date, lang, { weekday: undefined });
  return f.dateText;
}

export function messageVars(project: Project, guest: Guest): MessageVars {
  const lang = project.message.language;
  const invited = project.functions.filter((f) => guest.functionIds.includes(f.id));
  // The earliest function they're invited to; functions without a full date go last.
  const byDate = (list: EventFunction[]) =>
    [...list].sort((a, b) => (a.date ?? "9999").localeCompare(b.date ?? "9999"));
  const first = byDate(invited)[0] ?? byDate(project.functions)[0];
  const couple =
    lang === "en" ? project.coupleNamesEnglish || project.coupleNames : project.coupleNames || project.coupleNamesEnglish;
  return {
    name: guest.name,
    couple,
    functions: invited.map((f) => f.name).join(", "),
    date: dateFor(first, lang),
    venue: first ? [first.venue, first.address].filter(Boolean).join(", ") : "",
    host: project.hostLine,
  };
}

export function messageFor(project: Project, guest: Guest): string {
  return renderMessage(project.message.body, messageVars(project, guest));
}

export function functionWhen(f: EventFunction, lang: Lang): string {
  const date = f.date ? formatDate(f.date, lang) : f.dateText;
  const time = f.time ? formatTime(f.time, lang) : "";
  return [date, time].filter(Boolean).join(" · ");
}
