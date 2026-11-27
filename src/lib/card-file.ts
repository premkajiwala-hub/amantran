import { canvasToBlob, loadImage } from "./card-render";

/** Longest side the AI sees; Claude Opus 5.5 reads up to 2576 px and returns pixel coordinates. */
const AI_MAX_SIDE = 2000;
/** Longest side kept for drawing cards; plenty for WhatsApp, which compresses photos anyway. */
const CARD_MAX_SIDE = 2400;

async function drawToCanvas(source: CanvasImageSource, width: number, height: number, maxSide: number) {
  const scale = Math.min(1, maxSide / Math.max(width, height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(width * scale);
  canvas.height = Math.round(height * scale);
  const ctx = canvas.getContext("2d");
  if (!ctx) throw new Error("Canvas isn't available");
  ctx.fillStyle = "#ffffff";
  ctx.fillRect(0, 0, canvas.width, canvas.height);
  ctx.drawImage(source, 0, 0, canvas.width, canvas.height);
  return canvas;
}

/** Renders the first page of a PDF card. pdf.js is loaded only when a PDF is chosen. */
async function pdfFirstPage(file: File): Promise<HTMLCanvasElement> {
  const pdfjs = await import("pdfjs-dist");
  const worker = await import("pdfjs-dist/build/pdf.worker.min.mjs?url");
  pdfjs.GlobalWorkerOptions.workerSrc = worker.default;
  const pdf = await pdfjs.getDocument({ data: new Uint8Array(await file.arrayBuffer()) }).promise;
  const page = await pdf.getPage(1);
  const base = page.getViewport({ scale: 1 });
  const viewport = page.getViewport({ scale: CARD_MAX_SIDE / Math.max(base.width, base.height) });
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(viewport.width);
  canvas.height = Math.round(viewport.height);
  await page.render({ canvas, viewport }).promise;
  return canvas;
}

/** Turns the chosen photo or PDF into the card image stored on the phone. */
export async function importCardFile(file: File): Promise<{ blob: Blob; width: number; height: number }> {
  let canvas: HTMLCanvasElement;
  if (file.type === "application/pdf" || file.name.toLowerCase().endsWith(".pdf")) {
    canvas = await pdfFirstPage(file);
  } else {
    const url = URL.createObjectURL(file);
    try {
      const img = await loadImage(url);
      canvas = await drawToCanvas(img, img.naturalWidth, img.naturalHeight, CARD_MAX_SIDE);
    } finally {
      URL.revokeObjectURL(url);
    }
  }
  return { blob: await canvasToBlob(canvas, 0.92), width: canvas.width, height: canvas.height };
}

/** A smaller copy of the card for the AI, as base64 JPEG. */
export async function cardForAi(img: HTMLImageElement): Promise<{ data: string; width: number; height: number }> {
  const canvas = await drawToCanvas(img, img.naturalWidth, img.naturalHeight, AI_MAX_SIDE);
  const dataUrl = canvas.toDataURL("image/jpeg", 0.88);
  return { data: dataUrl.slice(dataUrl.indexOf(",") + 1), width: canvas.width, height: canvas.height };
}
