import type { CardSlot } from "@/db/schema";
import { fontByKey, scriptOf } from "./card-fonts";
import { fitText, LINE_HEIGHT } from "./fit";

export type CardImage = { source: CanvasImageSource; width: number; height: number };

export function loadImage(url: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.onload = () => resolve(img);
    img.onerror = () => reject(new Error("Couldn't load the card image"));
    img.src = url;
  });
}

async function ensureFont(family: string, weight: number, sample: string) {
  try {
    await document.fonts.load(`${weight} 40px ${family}`, sample);
  } catch {
    // Drawing falls back to a system font; the stress previews make this visible.
  }
}

/** Draws the card with each slot's text. Returns the ids of slots whose text didn't fit. */
export async function drawCard(
  canvas: HTMLCanvasElement,
  card: CardImage,
  slots: CardSlot[],
  texts: Record<string, string>,
  scale = 1,
): Promise<string[]> {
  canvas.width = Math.round(card.width * scale);
  canvas.height = Math.round(card.height * scale);
  const ctx = canvas.getContext("2d");
  if (!ctx) throw new Error("Canvas isn't available");
  ctx.setTransform(scale, 0, 0, scale, 0, 0);
  ctx.drawImage(card.source, 0, 0, card.width, card.height);

  const overflowed: string[] = [];
  for (const slot of slots) {
    const text = (texts[slot.id] ?? "").trim();
    if (!text) continue;
    const font = fontByKey(slot.fonts[scriptOf(text)], scriptOf(text));
    await ensureFont(font.family, font.weight, text);
    const measure = (t: string, size: number) => {
      ctx.font = `${font.weight} ${size}px ${font.family}`;
      return ctx.measureText(t).width;
    };
    const fit = fitText(text, slot, slot, measure);
    if (fit.overflow) overflowed.push(slot.id);

    ctx.font = `${font.weight} ${fit.size}px ${font.family}`;
    ctx.fillStyle = slot.color;
    ctx.textAlign = slot.align;
    ctx.textBaseline = "middle";
    const x =
      slot.align === "left" ? slot.x : slot.align === "right" ? slot.x + slot.width : slot.x + slot.width / 2;
    const lineHeight = fit.size * LINE_HEIGHT;
    const top = slot.y + slot.height / 2 - (fit.lines.length * lineHeight) / 2 + lineHeight / 2;
    fit.lines.forEach((line, i) => ctx.fillText(line, x, top + i * lineHeight, slot.width));
  }
  return overflowed;
}

export function canvasToBlob(canvas: HTMLCanvasElement, quality = 0.86): Promise<Blob> {
  return new Promise((resolve, reject) =>
    canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("Couldn't encode image"))), "image/jpeg", quality),
  );
}

/** A 1200×630 link-preview image: the card centred on a soft background. */
export function drawLinkPreview(target: HTMLCanvasElement, card: HTMLCanvasElement): void {
  const W = 1200;
  const H = 630;
  target.width = W;
  target.height = H;
  const ctx = target.getContext("2d");
  if (!ctx) return;
  ctx.fillStyle = "#3b1018";
  ctx.fillRect(0, 0, W, H);
  try {
    ctx.filter = "blur(28px) brightness(0.6)";
    const cover = Math.max(W / card.width, H / card.height);
    ctx.drawImage(card, (W - card.width * cover) / 2, (H - card.height * cover) / 2, card.width * cover, card.height * cover);
  } finally {
    ctx.filter = "none";
  }
  const fitScale = Math.min((W - 80) / card.width, (H - 40) / card.height);
  const w = card.width * fitScale;
  const h = card.height * fitScale;
  ctx.drawImage(card, (W - w) / 2, (H - h) / 2, w, h);
}

/** Downscales an uploaded card so it stays under the upload limit. */
export async function prepareUpload(file: File, maxWidth = 2000): Promise<{ blob: Blob; width: number; height: number }> {
  const url = URL.createObjectURL(file);
  try {
    const img = await loadImage(url);
    const scale = Math.min(1, maxWidth / img.naturalWidth);
    const width = Math.round(img.naturalWidth * scale);
    const height = Math.round(img.naturalHeight * scale);
    const canvas = document.createElement("canvas");
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext("2d");
    if (!ctx) throw new Error("Canvas isn't available");
    ctx.drawImage(img, 0, 0, width, height);
    return { blob: await canvasToBlob(canvas, 0.92), width, height };
  } finally {
    URL.revokeObjectURL(url);
  }
}
