import { describe, expect, it } from "vitest";
import { DEFAULT_TEMPLATES, renderMessage, unknownPlaceholders } from "./templates";

const vars = {
  name: "Rajeshbhai Patel",
  couple: "Rita & Parth",
  functions: "Mehendi, Wedding",
  date: "20 December 2026",
  venue: "Shubh Banquet, Surat",
  host: "Shah family",
};

describe("renderMessage", () => {
  it("fills every placeholder in the default templates", () => {
    for (const t of Object.values(DEFAULT_TEMPLATES)) {
      const out = renderMessage(t, vars);
      expect(out).not.toMatch(/\{[a-z_]+\}/);
      expect(out).toContain("Rajeshbhai Patel");
      expect(out).toContain("Rita & Parth");
    }
  });

  it("drops a sign-off line when there's no host", () => {
    const out = renderMessage(DEFAULT_TEMPLATES.en, { ...vars, host: "" });
    expect(out).not.toContain("—");
    expect(out.endsWith("🙏")).toBe(true);
  });

  it("leaves unknown placeholders visible so the host notices", () => {
    expect(renderMessage("Hi {nmae}", vars)).toBe("Hi {nmae}");
  });

  it("collapses extra blank lines", () => {
    expect(renderMessage("A\n\n\n\nB", vars)).toBe("A\n\nB");
  });
});

describe("unknownPlaceholders", () => {
  it("finds typos", () => {
    expect(unknownPlaceholders("Dear {nam} {couple}")).toEqual(["nam"]);
  });
});
