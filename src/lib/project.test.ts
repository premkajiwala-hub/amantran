import { describe, expect, it } from "vitest";
import type { CardReading } from "./card-schema";
import { scaleBox } from "./card-schema";
import { applyReading, cleanName, guestIssues, makeGuest, newProject } from "./project";

const reading: CardReading = {
  is_invitation: true,
  language: "gu",
  couple_names: "રીટા અને પાર્થ",
  couple_names_english: "Rita & Parth",
  host_line: "શ્રી રમેશભાઈ શાહ",
  functions: [
    { name: "મહેંદી", date: "2026-12-19", date_text: "૧૯ ડિસેમ્બર ૨૦૨૬", time: "16:00", venue: "ઘરે", address: "" },
    { name: "શુભ લગ્ન", date: "", date_text: "માગશર સુદ ૧૦", time: "evening", venue: "શુભ બેન્ક્વેટ", address: "સુરત" },
  ],
  guest_blanks: [
    { kind: "name", label: "Guest name", x: 100, y: 200, width: 800, height: 100, text_color: "#7a1626" },
    { kind: "guest_count", label: "No. of persons", x: 100, y: 1500, width: 300, height: 60, text_color: "bad" },
  ],
  name_blank_found: true,
};

function projectWithCard() {
  return { ...newProject(), card: { imageKey: "k", width: 2000, height: 3000, fileName: "card.jpg" } };
}

describe("applyReading", () => {
  it("maps functions, the name box and per-guest blanks", () => {
    const p = applyReading(projectWithCard(), reading, { width: 1000, height: 1500 });
    expect(p.cardRead).toBe(true);
    expect(p.cardLanguage).toBe("gu");
    expect(p.coupleNamesEnglish).toBe("Rita & Parth");
    expect(p.functions).toHaveLength(2);
    expect(p.functions[0]).toMatchObject({ date: "2026-12-19", time: "16:00" });
    // Unclear dates and times are kept as written, not guessed.
    expect(p.functions[1]).toMatchObject({ date: null, dateText: "માગશર સુદ ૧૦", time: "" });

    const name = p.slots.find((s) => s.kind === "name")!;
    // The AI saw a half-size image, so the box doubles on the real card.
    expect(name).toMatchObject({ x: 200, y: 400, width: 1600, height: 200, color: "#7a1626" });
    const extra = p.slots.find((s) => s.kind === "extra")!;
    expect(extra).toMatchObject({ label: "No. of persons", defaultValue: "સહપરિવાર", color: "#7a1626" });
    expect(p.message.language).toBe("gu");
  });

  it("adds a name box when the AI found none", () => {
    const p = applyReading(projectWithCard(), { ...reading, guest_blanks: [] }, { width: 1000, height: 1500 });
    expect(p.slots.filter((s) => s.kind === "name")).toHaveLength(1);
  });

  it("keeps a message the host already edited", () => {
    const start = { ...projectWithCard(), message: { language: "en" as const, body: "Mine", edited: true } };
    expect(applyReading(start, reading, { width: 1000, height: 1500 }).message.body).toBe("Mine");
  });
});

describe("scaleBox", () => {
  it("keeps boxes inside the card", () => {
    expect(scaleBox({ x: -50, y: 1400, width: 5000, height: 500 }, { width: 1000, height: 1500 }, { width: 1000, height: 1500 })).toEqual({
      x: 0,
      y: 1400,
      width: 1000,
      height: 100,
    });
  });
});

describe("guests", () => {
  it("cleans contact names", () => {
    expect(cleanName("Prem College")).toMatchObject({ name: "Prem" });
    expect(cleanName("Rajeshbhai Patel")).toMatchObject({ name: "Rajeshbhai Patel", flags: [] });
  });

  it("flags duplicates and missing numbers", () => {
    const p = projectWithCard();
    const a = makeGuest({ contactName: "Raj Shah", phone: "98765 43210", onWhatsApp: true, source: "contacts" }, p);
    const b = makeGuest({ contactName: "Raj Shah", phone: "+91 98765 43210", onWhatsApp: true, source: "contacts" }, p);
    const c = makeGuest({ contactName: "Raj Shah", phone: "99887 76655", onWhatsApp: false, source: "contacts" }, p);
    const d = makeGuest({ contactName: "Nobody", phone: "123", onWhatsApp: null, source: "manual" }, p);
    const all = [a, b, c, d];
    expect(guestIssues(a, all)).toContain("Same number twice");
    expect(guestIssues(c, all)).toEqual(expect.arrayContaining(["Same name, different number", "Not on WhatsApp"]));
    expect(guestIssues(d, all)).toContain("Number needs fixing");
  });
});
