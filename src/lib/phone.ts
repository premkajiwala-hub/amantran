import { parsePhoneNumberFromString, type CountryCode } from "libphonenumber-js/max";
import type { NumberStatus } from "./types";

export type PhoneCheck = {
  status: NumberStatus;
  /** International form, e.g. +919876543210. Absent when the number can't be used. */
  e164?: string;
  country?: string;
  /** Display form with middle digits hidden, e.g. +91 98•••••210. */
  masked: string;
  /** Full display form, e.g. +91 98765 43210. */
  display?: string;
};

/** Statuses that can be sent to. Numbers without a country code from an Indian phone get +91. */
export const SENDABLE: NumberStatus[] = ["valid", "assumed_cc", "landline", "us"];

export const NUMBER_STATUS_LABELS: Record<NumberStatus, string> = {
  valid: "Valid",
  assumed_cc: "+91 added",
  needs_cc: "Needs country code",
  invalid: "Invalid",
  landline: "Landline",
  us: "US number",
};

export function maskE164(e164: string, countryCallingCode?: string): string {
  const cc = countryCallingCode ?? "";
  const national = e164.slice(1 + cc.length);
  if (national.length <= 5) return `+${cc} ${national}`;
  const head = national.slice(0, 2);
  const tail = national.slice(-3);
  return `+${cc} ${head}${"•".repeat(national.length - 5)}${tail}`;
}

function maskRaw(raw: string): string {
  const s = raw.trim();
  if (s.length <= 5) return s;
  return `${s.slice(0, 3)}${"•".repeat(Math.max(0, s.length - 6))}${s.slice(-3)}`;
}

function classify(
  _raw: string,
  candidate: string,
  defaultCountry: CountryCode | undefined,
  assumed: boolean,
): PhoneCheck | null {
  const parsed = parsePhoneNumberFromString(candidate, defaultCountry);
  if (!parsed || !parsed.isValid()) return null;
  const e164 = parsed.number;
  const masked = maskE164(e164, parsed.countryCallingCode);
  const type = parsed.getType();
  let status: NumberStatus = assumed ? "assumed_cc" : "valid";
  if (parsed.country === "US") status = "us";
  else if (type === "FIXED_LINE") status = "landline";
  return { status, e164, country: parsed.country, masked, display: parsed.formatInternational() };
}

/**
 * Normalizes a phone number as typed in a contact list.
 * Numbers without a country code are only accepted when they look like Indian mobiles
 * (10 digits starting with 6-9), and are marked "+91 assumed" for the host to confirm.
 */
export function checkPhone(raw: string, defaultCountry: CountryCode = "IN"): PhoneCheck {
  const trimmed = (raw ?? "").trim();
  const compact = trimmed.replace(/[\s\-().]/g, "");
  if (!compact || !/\d/.test(compact)) return { status: "invalid", masked: maskRaw(trimmed) };

  const international = compact.startsWith("+")
    ? compact
    : compact.startsWith("00")
      ? `+${compact.slice(2)}`
      : null;
  if (international) {
    return classify(trimmed, international, undefined, false) ?? {
      status: "invalid",
      masked: maskRaw(trimmed),
    };
  }

  const digits = compact.replace(/\D/g, "");
  if (defaultCountry === "IN") {
    if (/^[6-9]\d{9}$/.test(digits)) {
      return classify(trimmed, digits, "IN", true) ?? { status: "invalid", masked: maskRaw(trimmed) };
    }
    if (/^0[6-9]\d{9}$/.test(digits)) {
      return classify(trimmed, digits.slice(1), "IN", true) ?? {
        status: "invalid",
        masked: maskRaw(trimmed),
      };
    }
    if (/^91[6-9]\d{9}$/.test(digits)) {
      return classify(trimmed, `+${digits}`, undefined, false) ?? {
        status: "invalid",
        masked: maskRaw(trimmed),
      };
    }
  }

  // A national landline written with its trunk 0, e.g. 0261 222 3344.
  if (digits.startsWith("0")) {
    const national = classify(trimmed, digits, defaultCountry, false);
    if (national?.status === "landline") return national;
  }
  if (digits.length >= 8 && digits.length <= 15) {
    return { status: "needs_cc", masked: maskRaw(trimmed) };
  }
  return { status: "invalid", masked: maskRaw(trimmed) };
}

/** WhatsApp click-to-chat link with the message typed in. */
export function whatsappLink(e164: string, text: string, target: "app" | "web" = "app"): string {
  const digits = e164.replace(/\D/g, "");
  const encoded = encodeURIComponent(text);
  return target === "web"
    ? `https://web.whatsapp.com/send?phone=${digits}&text=${encoded}`
    : `https://wa.me/${digits}?text=${encoded}`;
}
