import type { CardSlot } from "@/db/schema";
import { fontByKey, scriptOf } from "./card-fonts";
import { canvasToBlob } from "./card-render";
import { fitText } from "./fit";
import type { Lang } from "./langs";

const W = 1200;
const H = 1600;

const HEADINGS: Record<Lang, { title: string; invite: string }> = {
  en: { title: "Wedding Invitation", invite: "request the pleasure of your company at the wedding of" },
  hi: { title: "शुभ विवाह", invite: "के शुभ विवाह में आप सादर आमंत्रित हैं" },
  gu: { title: "શુભ લગ્ન", invite: "ના શુભ લગ્ન પ્રસંગે આપને સહપરિવાર આમંત્રણ છે" },
};

export type StarterInput = {
  lang: Lang;
  coupleNames: string;
  dateText: string;
  hostLine: string;
  palette: "maroon" | "green";
};

const PALETTES = {
  maroon: { bg: "#fff8ec", main: "#7a1626", accent: "#b8862b" },
  green: { bg: "#f6f8ef", main: "#21533a", accent: "#b8862b" },
};

async function drawText(
  ctx: CanvasRenderingContext2D,
  text: string,
  y: number,
  boxH: number,
  maxSize: number,
  color: string,
) {
  if (!text) return;
  const script = scriptOf(text);
  const font = fontByKey(undefined, script);
  try {
    await document.fonts.load(`${font.weight} 40px ${font.family}`, text);
  } catch {}
  const measure = (t: string, size: number) => {
    ctx.font = `${font.weight} ${size}px ${font.family}`;
    return ctx.measureText(t).width;
  };
  const fit = fitText(text, { width: W - 320, height: boxH }, { minSize: 18, maxSize, maxLines: 2 }, measure);
  ctx.font = `${font.weight} ${fit.size}px ${font.family}`;
  ctx.fillStyle = color;
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  const lh = fit.size * 1.25;
  const top = y + boxH / 2 - (fit.lines.length * lh) / 2 + lh / 2;
  fit.lines.forEach((line, i) => ctx.fillText(line, W / 2, top + i * lh));
}

/** Draws a simple, elegant card with a blank band for each guest's name. */
export async function makeStarterCard(input: StarterInput): Promise<{ blob: Blob; width: number; height: number; slots: CardSlot[] }> {
  const p = PALETTES[input.palette];
  const canvas = document.createElement("canvas");
  canvas.width = W;
  canvas.height = H;
  const ctx = canvas.getContext("2d")!;
  ctx.fillStyle = p.bg;
  ctx.fillRect(0, 0, W, H);
  ctx.strokeStyle = p.main;
  ctx.lineWidth = 18;
  ctx.strokeRect(40, 40, W - 80, H - 80);
  ctx.strokeStyle = p.accent;
  ctx.lineWidth = 3;
  ctx.strokeRect(78, 78, W - 156, H - 156);

  // Small ornaments in the corners.
  ctx.fillStyle = p.accent;
  for (const [cx, cy] of [
    [78, 78],
    [W - 78, 78],
    [78, H - 78],
    [W - 78, H - 78],
  ]) {
    ctx.beginPath();
    ctx.moveTo(cx, cy - 16);
    ctx.lineTo(cx + 16, cy);
    ctx.lineTo(cx, cy + 16);
    ctx.lineTo(cx - 16, cy);
    ctx.closePath();
    ctx.fill();
  }

  const h = HEADINGS[input.lang];
  await drawText(ctx, h.title, 170, 120, 86, p.accent);

  // Divider under the name band.
  ctx.strokeStyle = p.accent;
  ctx.lineWidth = 2;
  ctx.beginPath();
  ctx.moveTo(300, 520);
  ctx.lineTo(W - 300, 520);
  ctx.stroke();

  if (input.lang === "en") {
    await drawText(ctx, input.hostLine, 560, 90, 40, p.main);
    await drawText(ctx, h.invite, 660, 90, 36, p.main);
    await drawText(ctx, input.coupleNames, 770, 200, 110, p.main);
  } else {
    await drawText(ctx, input.hostLine, 560, 90, 40, p.main);
    await drawText(ctx, input.coupleNames, 660, 200, 110, p.main);
    await drawText(ctx, h.invite, 870, 100, 40, p.main);
  }
  await drawText(ctx, input.dateText, 1010, 90, 46, p.accent);

  const slots: CardSlot[] = [
    {
      id: "name",
      kind: "name",
      x: 160,
      y: 330,
      width: W - 320,
      height: 170,
      fonts: { en: "playfair", hi: "tiro-deva", gu: "noto-serif-gu" },
      color: p.main,
      align: "center",
      maxLines: 2,
      minSize: 26,
      maxSize: 76,
      prefix: {},
    },
    {
      id: "functions",
      kind: "functions",
      x: 160,
      y: 1170,
      width: W - 320,
      height: 150,
      fonts: { en: "cormorant", hi: "mukta", gu: "rasa" },
      color: p.main,
      align: "center",
      maxLines: 2,
      minSize: 22,
      maxSize: 48,
      prefix: {},
    },
  ];
  return { blob: await canvasToBlob(canvas, 0.92), width: W, height: H, slots };
}
