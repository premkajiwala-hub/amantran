import { describe, expect, it } from "vitest";
import { buildFormalLine, buildGreetingName, parseContactName } from "./names";

const p = (raw: string) => parseContactName(raw);

describe("parseContactName", () => {
  it("splits a clean name", () => {
    expect(p("Rajesh Patel")).toMatchObject({ firstName: "Rajesh", lastName: "Patel", flags: [] });
  });

  it("drops the middle (father's) name", () => {
    expect(p("Rajesh Mahendrabhai Patel")).toMatchObject({ firstName: "Rajesh", lastName: "Patel" });
  });

  it("detects attached and separate honorifics", () => {
    expect(p("Rajeshbhai Patel")).toMatchObject({ firstName: "Rajesh", honorific: "bhai" });
    expect(p("Mita ben Shah")).toMatchObject({ firstName: "Mita", honorific: "ben", lastName: "Shah" });
  });

  it("keeps short names that merely end like an honorific", () => {
    expect(p("Ben Shah").firstName).toBe("Ben");
  });

  it("reads salutations", () => {
    expect(p("Dr. Anil Mehta")).toMatchObject({ salutation: "Dr.", firstName: "Anil", lastName: "Mehta" });
    expect(p("smt kokila shah")).toMatchObject({ salutation: "Smt.", firstName: "Kokila" });
  });

  it("removes qualifiers and flags them", () => {
    const r = p("Prem College");
    expect(r).toMatchObject({ firstName: "Prem", lastName: "" });
    expect(r.flags).toContain("qualifier");
    expect(r.flags).toContain("single_word");
    expect(p("Prem Sir").flags).toContain("qualifier");
    expect(p("Raj Patel (Office)").flags).toContain("qualifier");
  });

  it("flags initials", () => {
    expect(p("PK").flags).toContain("initials");
    expect(p("PK").firstName).toBe("PK");
    expect(p("R.K.").flags).toContain("initials");
  });

  it("flags relationship-only names", () => {
    const r = p("Mummy");
    expect(r.firstName).toBe("");
    expect(r.flags).toContain("relationship");
    expect(p("Kokila Masi").flags).toContain("relationship");
  });

  it("flags businesses", () => {
    expect(p("Ramesh Plumber").flags).toContain("business");
  });

  it("flags emoji and digits", () => {
    const r = p("Meet 😎 2");
    expect(r.firstName).toBe("Meet");
    expect(r.flags).toContain("emoji_digits");
  });

  it("reads family suffixes", () => {
    expect(p("Rajesh Patel & Family").familySuffix).toBe("& Family");
    expect(p("Shah Parivar").familySuffix).toBe("Parivar");
  });

  it("fixes all-caps and all-lowercase names", () => {
    expect(p("RAJESH PATEL")).toMatchObject({ firstName: "Rajesh", lastName: "Patel" });
    expect(p("meet shah")).toMatchObject({ firstName: "Meet", lastName: "Shah" });
  });

  it("flags names written in Gujarati or Hindi script", () => {
    expect(p("રાજેશ પટેલ").flags).toContain("native_script");
  });

  it("flags empty names", () => {
    expect(p("  ").flags).toContain("empty");
  });
});

describe("buildFormalLine and buildGreetingName", () => {
  const parts = {
    salutation: "Shri",
    firstName: "Rajesh",
    honorific: "bhai",
    lastName: "Patel",
    familySuffix: "& Family",
  };

  it("builds a formal line", () => {
    expect(buildFormalLine(parts, "formal")).toBe("Shri Rajeshbhai Patel & Family");
    expect(buildGreetingName(parts, "formal")).toBe("Rajeshbhai");
  });

  it("builds a friendly line", () => {
    expect(buildFormalLine(parts, "friendly")).toBe("Rajesh");
    expect(buildGreetingName(parts, "friendly")).toBe("Rajesh");
  });

  it("applies a custom pattern", () => {
    expect(buildFormalLine(parts, "custom", "{first}{honorific} {last} Parivar")).toBe(
      "Rajeshbhai Patel Parivar",
    );
  });

  it("falls back to salutation and surname for the greeting", () => {
    expect(
      buildGreetingName({ ...parts, firstName: "", honorific: "" }, "formal"),
    ).toBe("Shri Patel");
  });
});
