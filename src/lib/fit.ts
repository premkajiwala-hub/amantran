/** Measures the width of `text` drawn at `size` pixels. */
export type Measure = (text: string, size: number) => number;

export type FitResult = { lines: string[]; size: number; overflow: boolean };

export const LINE_HEIGHT = 1.25;

function largestSize(
  lo: number,
  hi: number,
  fits: (size: number) => boolean,
): number | null {
  if (!fits(lo)) return null;
  while (lo < hi) {
    const mid = Math.ceil((lo + hi) / 2);
    if (fits(mid)) lo = mid;
    else hi = mid - 1;
  }
  return lo;
}

/** Splits text into two lines at the space closest to the middle. */
export function splitInTwo(text: string): [string, string] | null {
  const mid = text.length / 2;
  let best = -1;
  for (let i = 0; i < text.length; i++) {
    if (text[i] === " " && (best < 0 || Math.abs(i - mid) < Math.abs(best - mid))) best = i;
  }
  if (best < 0) return null;
  return [text.slice(0, best).trim(), text.slice(best + 1).trim()];
}

/**
 * Finds the largest font size at which `text` fits the box: first on one line,
 * then (if allowed) on two. If it can't fit even at `minSize`, `overflow` is true
 * and the caller should use a shorter text.
 */
export function fitText(
  text: string,
  box: { width: number; height: number },
  opts: { minSize: number; maxSize: number; maxLines: 1 | 2 },
  measure: Measure,
): FitResult {
  const min = Math.max(1, Math.floor(opts.minSize));
  const max = Math.max(min, Math.floor(opts.maxSize));
  const fitsLines = (lines: string[]) => (size: number) =>
    lines.length * size * LINE_HEIGHT <= box.height &&
    lines.every((line) => measure(line, size) <= box.width);

  const one = largestSize(min, max, fitsLines([text]));
  if (one !== null) return { lines: [text], size: one, overflow: false };

  if (opts.maxLines === 2) {
    const two = splitInTwo(text);
    if (two) {
      const size = largestSize(min, max, fitsLines(two));
      if (size !== null) return { lines: two, size, overflow: false };
    }
  }
  return { lines: [text], size: min, overflow: true };
}
