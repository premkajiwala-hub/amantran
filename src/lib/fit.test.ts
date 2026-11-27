import { describe, expect, it } from "vitest";
import { fitText, LINE_HEIGHT, splitInTwo } from "./fit";

// Every character is 0.5em wide.
const measure = (text: string, size: number) => text.length * size * 0.5;

describe("fitText", () => {
  it("uses the largest size that fits on one line", () => {
    const r = fitText("Rajesh", { width: 300, height: 200 }, { minSize: 10, maxSize: 80, maxLines: 1 }, measure);
    expect(r).toEqual({ lines: ["Rajesh"], size: 80, overflow: false });
  });

  it("shrinks long names to fit the width", () => {
    const text = "Shri Rajeshbhai Patel & Family"; // 30 chars -> width 15 * size
    const r = fitText(text, { width: 300, height: 200 }, { minSize: 10, maxSize: 80, maxLines: 1 }, measure);
    expect(r.size).toBe(20);
    expect(r.overflow).toBe(false);
  });

  it("respects the box height", () => {
    const r = fitText("Raj", { width: 1000, height: 50 }, { minSize: 10, maxSize: 80, maxLines: 1 }, measure);
    expect(r.size * LINE_HEIGHT).toBeLessThanOrEqual(50);
    expect(r.size).toBe(40);
  });

  it("wraps to two lines when one line would be too small", () => {
    const text = "Shri Rajeshbhai Mahendrabhai Patel & Family"; // 43 chars
    const r = fitText(text, { width: 300, height: 120 }, { minSize: 16, maxSize: 60, maxLines: 2 }, measure);
    expect(r.lines).toHaveLength(2);
    expect(r.overflow).toBe(false);
    expect(r.size).toBeGreaterThanOrEqual(16);
  });

  it("reports overflow when nothing fits", () => {
    const r = fitText("A very long unbreakable-name-that-never-fits", { width: 50, height: 20 }, { minSize: 12, maxSize: 40, maxLines: 2 }, measure);
    expect(r.overflow).toBe(true);
    expect(r.size).toBe(12);
  });
});

describe("splitInTwo", () => {
  it("splits at the space nearest the middle", () => {
    expect(splitInTwo("Shri Rajeshbhai Patel & Family")).toEqual(["Shri Rajeshbhai", "Patel & Family"]);
  });
  it("returns null for a single word", () => {
    expect(splitInTwo("Rajesh")).toBeNull();
  });
});
