import { describe, expect, it } from "vitest";
import { DEFAULT_TEMPLATES, missingPlaceholders, renderMessage, unknownPlaceholders } from "./templates";

const vars = {
  greeting_name: "Rajeshbhai",
  formal_line: "Shri Rajeshbhai Patel & Family",
  couple: "Rita & Parth",
  hosts: "Shah family",
  functions: "Mehendi, Wedding",
  first_date: "Saturday, 19 December 2026",
  invite_link: "https://x.test/i/abc",
};

describe("renderMessage", () => {
  it("fills every placeholder in the default templates", () => {
    for (const t of Object.values(DEFAULT_TEMPLATES)) {
      const out = renderMessage(t, vars);
      expect(out).not.toMatch(/\{[a-z_]+\}/);
      expect(out).toContain("https://x.test/i/abc");
      expect(out).toContain("Rajeshbhai");
    }
  });

  it("drops a sign-off line when there's no host line", () => {
    const out = renderMessage(DEFAULT_TEMPLATES.en, { ...vars, hosts: "" });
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

describe("template checks", () => {
  it("requires the invitation link", () => {
    expect(missingPlaceholders("Dear {greeting_name}")).toEqual(["invite_link"]);
    expect(missingPlaceholders(DEFAULT_TEMPLATES.gu)).toEqual([]);
  });
  it("finds typos in placeholders", () => {
    expect(unknownPlaceholders("Dear {greting_name} {invite_link}")).toEqual(["greting_name"]);
  });
});
