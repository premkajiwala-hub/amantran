import { describe, expect, it, vi } from "vitest";

vi.mock("server-only", () => ({}));

const { deletionDate } = await import("./purge");

describe("deletionDate", () => {
  it("is 30 days after the last function", () => {
    expect(deletionDate("2026-12-20")).toBe("2027-01-19");
  });
  it("is unknown without functions", () => {
    expect(deletionDate(null)).toBeNull();
  });
});
