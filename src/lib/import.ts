/** One guest row from any import source, before validation. */
export type ImportRow = { name: string; phone: string; group?: string };

const PHONE_RUN = /(\+|00)?\d[\d\s\-().]{5,}\d/;

/**
 * Parses a pasted list: one guest per line, name and number in either order,
 * separated by a comma, tab, dash, colon or spaces.
 */
export function parsePastedList(text: string): ImportRow[] {
  const rows: ImportRow[] = [];
  for (const rawLine of text.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line) continue;
    const match = line.match(PHONE_RUN);
    if (!match) {
      rows.push({ name: line, phone: "" });
      continue;
    }
    const phone = match[0].trim();
    const name = (line.slice(0, match.index) + " " + line.slice((match.index ?? 0) + match[0].length))
      .replace(/[,\t:;|]+/g, " ")
      .replace(/\s[-–]\s/g, " ")
      .replace(/^[-–\s]+|[-–\s]+$/g, "")
      .replace(/\s+/g, " ")
      .trim();
    rows.push({ name, phone });
  }
  return rows;
}

// ---------- vCard ----------

function decodeQuotedPrintable(value: string): string {
  const bytes: number[] = [];
  const text = value.replace(/=\r?\n/g, "");
  for (let i = 0; i < text.length; i++) {
    if (text[i] === "=" && /^[0-9A-F]{2}$/i.test(text.slice(i + 1, i + 3))) {
      bytes.push(parseInt(text.slice(i + 1, i + 3), 16));
      i += 2;
    } else {
      bytes.push(...new TextEncoder().encode(text[i]));
    }
  }
  return new TextDecoder().decode(new Uint8Array(bytes));
}

function unescapeVcard(value: string): string {
  return value.replace(/\\n/gi, " ").replace(/\\([,;\\])/g, "$1");
}

/** Parses a .vcf export (Android, iPhone, Google Contacts). Takes the first mobile number. */
export function parseVcard(text: string): ImportRow[] {
  // Unfold continuation lines (RFC 6350) and quoted-printable soft line breaks.
  const unfolded = text.replace(/\r?\n[ \t]/g, "").replace(/=\r?\n/g, "");
  const rows: ImportRow[] = [];
  let fn = "";
  let n = "";
  let phones: { value: string; mobile: boolean }[] = [];

  for (const line of unfolded.split(/\r?\n/)) {
    const upper = line.toUpperCase();
    if (upper.startsWith("BEGIN:VCARD")) {
      fn = "";
      n = "";
      phones = [];
      continue;
    }
    if (upper.startsWith("END:VCARD")) {
      const name = fn || n;
      const mobile = phones.find((p) => p.mobile) ?? phones[0];
      if (name || mobile) rows.push({ name: name.trim(), phone: mobile?.value.trim() ?? "" });
      continue;
    }
    const colon = line.indexOf(":");
    if (colon < 0) continue;
    const head = line.slice(0, colon);
    let value = line.slice(colon + 1);
    const [prop, ...params] = head.split(";");
    const key = prop.replace(/^item\d+\./i, "").toUpperCase();
    const paramText = params.join(";").toUpperCase();
    if (paramText.includes("QUOTED-PRINTABLE")) value = decodeQuotedPrintable(value);
    value = unescapeVcard(value);

    if (key === "FN") fn = value;
    else if (key === "N" && !fn) {
      const [family, given, middle, prefix] = value.split(";");
      n = [prefix, given, middle, family].filter(Boolean).join(" ");
    } else if (key === "TEL") {
      phones.push({
        value: value.replace(/^tel:/i, ""),
        mobile: /CELL|MOBILE|IPHONE|WHATSAPP/.test(paramText),
      });
    }
  }
  return rows;
}

// ---------- CSV / Excel ----------

export type ColumnMapping = {
  name?: number;
  first?: number;
  middle?: number;
  last?: number;
  phone?: number;
  group?: number;
};

const norm = (h: string) => h.toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();

/** Guesses which columns hold the name, phone number and group from the header row. */
export function detectColumns(headers: string[]): ColumnMapping {
  const mapping: ColumnMapping = {};
  const hs = headers.map((h) => norm(String(h ?? "")));
  const find = (test: (h: string) => boolean) => {
    const i = hs.findIndex(test);
    return i >= 0 ? i : undefined;
  };

  mapping.name = find((h) => ["name", "full name", "guest", "guest name", "display name", "contact name"].includes(h));
  mapping.first = find((h) => ["first name", "given name", "firstname"].includes(h));
  mapping.middle = find((h) => ["middle name", "additional name"].includes(h));
  mapping.last = find((h) => ["last name", "family name", "surname", "lastname"].includes(h));
  mapping.phone =
    find((h) => /^phone 1 value$|^mobile phone$/.test(h)) ??
    find((h) => /(whatsapp|mobile|phone|number|contact no|cell)/.test(h) && !/label|type/.test(h));
  mapping.group = find((h) => ["group", "groups", "relation", "relationship", "category", "side"].includes(h));
  if (mapping.name === undefined && mapping.first === undefined) {
    mapping.name = find((h) => h.includes("name"));
  }
  return mapping;
}

/** Turns table rows (header row excluded) into guest rows using a column mapping. */
export function rowsFromTable(rows: unknown[][], mapping: ColumnMapping): ImportRow[] {
  const cell = (row: unknown[], i?: number) =>
    i === undefined || row[i] === null || row[i] === undefined ? "" : String(row[i]).trim();
  return rows
    .map((row) => {
      const name =
        cell(row, mapping.name) ||
        [cell(row, mapping.first), cell(row, mapping.middle), cell(row, mapping.last)]
          .filter(Boolean)
          .join(" ");
      // Google Contacts joins several numbers with " ::: ".
      const phone = cell(row, mapping.phone).split(":::")[0].trim();
      const group = cell(row, mapping.group) || undefined;
      return { name, phone, group };
    })
    .filter((r) => r.name || r.phone);
}
