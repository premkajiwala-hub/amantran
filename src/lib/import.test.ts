import { describe, expect, it } from "vitest";
import { detectColumns, parsePastedList, parseVcard, rowsFromTable } from "./import";

describe("parsePastedList", () => {
  it("reads name-then-number in several formats", () => {
    expect(
      parsePastedList(
        "Rajesh Patel, 98765 43210\nMeet Shah\t+91 99887 76655\nKokila Masi - 9123456789\n",
      ),
    ).toEqual([
      { name: "Rajesh Patel", phone: "98765 43210" },
      { name: "Meet Shah", phone: "+91 99887 76655" },
      { name: "Kokila Masi", phone: "9123456789" },
    ]);
  });

  it("reads number-then-name", () => {
    expect(parsePastedList("9876543210 Raj")).toEqual([{ name: "Raj", phone: "9876543210" }]);
  });

  it("keeps lines without a number so the host can fix them", () => {
    expect(parsePastedList("Prem Kajiwala")).toEqual([{ name: "Prem Kajiwala", phone: "" }]);
  });
});

describe("parseVcard", () => {
  it("prefers the mobile number and the formatted name", () => {
    const vcf = [
      "BEGIN:VCARD",
      "VERSION:3.0",
      "FN:Rajesh Patel",
      "N:Patel;Rajesh;;;",
      "TEL;TYPE=HOME:0261 222 3344",
      "TEL;TYPE=CELL:+91 98765 43210",
      "END:VCARD",
    ].join("\r\n");
    expect(parseVcard(vcf)).toEqual([{ name: "Rajesh Patel", phone: "+91 98765 43210" }]);
  });

  it("falls back to N and decodes quoted-printable Gujarati names", () => {
    const vcf = [
      "BEGIN:VCARD",
      "VERSION:2.1",
      "N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:;=E0=AA=B0=E0=AA=BE=E0=AA=9C;;;",
      "TEL;CELL:9876543210",
      "END:VCARD",
    ].join("\n");
    expect(parseVcard(vcf)).toEqual([{ name: "રાજ", phone: "9876543210" }]);
  });

  it("unfolds long lines", () => {
    const vcf = "BEGIN:VCARD\nFN:Rajesh\n  Patel\nTEL:9876543210\nEND:VCARD";
    expect(parseVcard(vcf)[0].name).toBe("Rajesh Patel");
  });
});

describe("detectColumns and rowsFromTable", () => {
  it("handles a simple sheet", () => {
    const m = detectColumns(["Name", "Mobile Number", "Relation"]);
    expect(m).toMatchObject({ name: 0, phone: 1, group: 2 });
    expect(rowsFromTable([["Raj", 9876543210, "Friends"]], m)).toEqual([
      { name: "Raj", phone: "9876543210", group: "Friends" },
    ]);
  });

  it("handles a Google Contacts export", () => {
    const headers = ["First Name", "Middle Name", "Last Name", "Phone 1 - Label", "Phone 1 - Value"];
    const m = detectColumns(headers);
    expect(m).toMatchObject({ first: 0, middle: 1, last: 2, phone: 4 });
    expect(
      rowsFromTable([["Rajesh", "", "Patel", "Mobile", "+91 98765 43210 ::: +91 99999 11111"]], m),
    ).toEqual([{ name: "Rajesh Patel", phone: "+91 98765 43210", group: undefined }]);
  });
});
