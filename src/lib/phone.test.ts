import { describe, expect, it } from "vitest";
import { checkPhone, maskE164, whatsappLink } from "./phone";

describe("checkPhone", () => {
  it("assumes +91 for 10-digit Indian mobiles", () => {
    const r = checkPhone("98765 43210");
    expect(r.status).toBe("assumed_cc");
    expect(r.e164).toBe("+919876543210");
    expect(r.masked).toBe("+91 98•••••210");
  });

  it("strips a leading 0 from Indian mobiles", () => {
    expect(checkPhone("09876543210").e164).toBe("+919876543210");
  });

  it("accepts 91-prefixed numbers without a plus as valid", () => {
    const r = checkPhone("919876543210");
    expect(r.status).toBe("valid");
    expect(r.e164).toBe("+919876543210");
  });

  it("accepts international numbers", () => {
    const r = checkPhone("+971 50 123 4567");
    expect(r.status).toBe("valid");
    expect(r.country).toBe("AE");
  });

  it("converts a 00 prefix to +", () => {
    expect(checkPhone("00971 50 123 4567").e164).toBe("+971501234567");
  });

  it("flags US numbers", () => {
    expect(checkPhone("+1 415 555 2671").status).toBe("us");
  });

  it("flags Indian landlines", () => {
    expect(checkPhone("+91 261 222 3344").status).toBe("landline");
    expect(checkPhone("0261 222 3344").status).toBe("landline");
  });

  it("asks for a country code when a long number isn't an Indian mobile", () => {
    expect(checkPhone("4155552671").status).toBe("needs_cc");
  });

  it("rejects junk", () => {
    expect(checkPhone("").status).toBe("invalid");
    expect(checkPhone("abc").status).toBe("invalid");
    expect(checkPhone("12345").status).toBe("invalid");
    expect(checkPhone("+91 12345").status).toBe("invalid");
  });
});

describe("maskE164", () => {
  it("keeps the country code, two leading and three trailing digits", () => {
    expect(maskE164("+971501234567", "971")).toBe("+971 50••••567");
  });
});

describe("whatsappLink", () => {
  it("builds a wa.me link with an encoded message", () => {
    expect(whatsappLink("+919876543210", "Hi Raj & family")).toBe(
      "https://wa.me/919876543210?text=Hi%20Raj%20%26%20family",
    );
  });
  it("builds a WhatsApp Web link", () => {
    expect(whatsappLink("+919876543210", "Hi", "web")).toBe(
      "https://web.whatsapp.com/send?phone=919876543210&text=Hi",
    );
  });
});
