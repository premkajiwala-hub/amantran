import { describe, expect, it } from "vitest";
import { buildIcs } from "./ics";

describe("buildIcs", () => {
  const stamp = new Date("2026-11-27T10:00:00Z");

  it("writes timed events in India Standard Time", () => {
    const ics = buildIcs(
      [
        {
          uid: "a@amantran",
          title: "Wedding · Rita & Parth",
          date: "2026-12-20",
          startTime: "18:30",
          endTime: null,
          location: "Shubh Banquet, Surat",
          description: "https://x.test/i/abc",
        },
      ],
      "Asia/Kolkata",
      stamp,
    );
    expect(ics).toContain("TZID:Asia/Kolkata");
    expect(ics).toContain("DTSTART;TZID=Asia/Kolkata:20261220T183000");
    expect(ics).toContain("DTEND;TZID=Asia/Kolkata:20261220T213000");
    expect(ics).toContain("LOCATION:Shubh Banquet\\, Surat");
    expect(ics.endsWith("END:VCALENDAR\r\n")).toBe(true);
  });

  it("writes all-day events when there's no time", () => {
    const ics = buildIcs(
      [{ uid: "b", title: "Mehendi", date: "2026-12-31", startTime: null, endTime: null, location: "", description: "" }],
      "Asia/Kolkata",
      stamp,
    );
    expect(ics).toContain("DTSTART;VALUE=DATE:20261231");
    expect(ics).toContain("DTEND;VALUE=DATE:20270101");
  });

  it("folds long lines without breaking Gujarati characters", () => {
    const title = "શુભ લગ્ન · ".repeat(20);
    const ics = buildIcs(
      [{ uid: "c", title, date: "2026-12-20", startTime: null, endTime: null, location: "", description: "" }],
      "Asia/Kolkata",
      stamp,
    );
    const unfolded = ics.replace(/\r\n /g, "");
    expect(unfolded).toContain(`SUMMARY:${title}`);
    for (const line of ics.split("\r\n")) expect(new TextEncoder().encode(line).length).toBeLessThanOrEqual(75);
  });
});
