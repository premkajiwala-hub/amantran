import { describe, expect, it } from "vitest";
import { hasFamily, hasHonorific, hasTitle, toggleFamily, toggleHonorific, toggleTitle } from "./name-chips";

describe("name chips", () => {
  it("toggles titles and swaps one title for another", () => {
    expect(toggleTitle("Rajesh Patel", "Shri")).toBe("Shri Rajesh Patel");
    expect(toggleTitle("Shri Rajesh Patel", "Shri")).toBe("Rajesh Patel");
    expect(toggleTitle("Shri Kokila Shah", "Smt.")).toBe("Smt. Kokila Shah");
    expect(hasTitle("Smt. Kokila Shah", "Smt.")).toBe(true);
  });

  it("toggles bhai and ben on the first name, after any title", () => {
    expect(toggleHonorific("Shri Rajesh Patel", "bhai")).toBe("Shri Rajeshbhai Patel");
    expect(toggleHonorific("Shri Rajeshbhai Patel", "bhai")).toBe("Shri Rajesh Patel");
    expect(toggleHonorific("Mitabhai Shah", "ben")).toBe("Mitaben Shah");
    expect(hasHonorific("Mitaben Shah", "ben")).toBe(true);
    expect(hasHonorific("Ben Shah", "ben")).toBe(false);
  });

  it("toggles & Family", () => {
    expect(toggleFamily("Rajesh Patel")).toBe("Rajesh Patel & Family");
    expect(toggleFamily("Rajesh Patel & Family")).toBe("Rajesh Patel");
    expect(hasFamily("Rajesh Patel and family")).toBe(true);
  });
});
