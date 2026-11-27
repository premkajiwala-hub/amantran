export type IcsEvent = {
  uid: string;
  title: string;
  date: string; // YYYY-MM-DD
  startTime: string | null; // HH:MM
  endTime: string | null;
  location: string;
  description: string;
};

const escape = (s: string) => s.replace(/\\/g, "\\\\").replace(/;/g, "\\;").replace(/,/g, "\\,").replace(/\r?\n/g, "\\n");

/** Folds lines at 75 octets as RFC 5545 requires, without splitting a UTF-8 character. */
function fold(line: string): string {
  const enc = new TextEncoder();
  const out: string[] = [];
  let current = "";
  for (const ch of line) {
    if (enc.encode(current + ch).length > (out.length ? 74 : 75)) {
      out.push(current);
      current = ch;
    } else current += ch;
  }
  out.push(current);
  return out.join("\r\n ");
}

const compact = (d: string) => d.replace(/-/g, "");
const time = (t: string) => `${t.replace(":", "")}00`;

function nextDay(date: string): string {
  const [y, m, d] = date.split("-").map(Number);
  return new Date(Date.UTC(y, m - 1, d + 1)).toISOString().slice(0, 10);
}

/** A calendar file. Times are written in India Standard Time when the event uses it. */
export function buildIcs(events: IcsEvent[], timezone: string, stamp: Date): string {
  const kolkata = timezone === "Asia/Kolkata";
  const dtstamp = stamp.toISOString().replace(/[-:]/g, "").replace(/\.\d{3}/, "");
  const lines = ["BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Amantran//Invitations//EN", "CALSCALE:GREGORIAN"];
  if (kolkata) {
    lines.push(
      "BEGIN:VTIMEZONE",
      "TZID:Asia/Kolkata",
      "BEGIN:STANDARD",
      "DTSTART:19700101T000000",
      "TZOFFSETFROM:+0530",
      "TZOFFSETTO:+0530",
      "TZNAME:IST",
      "END:STANDARD",
      "END:VTIMEZONE",
    );
  }
  const tz = kolkata ? ";TZID=Asia/Kolkata" : "";
  for (const e of events) {
    lines.push("BEGIN:VEVENT", `UID:${e.uid}`, `DTSTAMP:${dtstamp}`);
    if (e.startTime) {
      lines.push(`DTSTART${tz}:${compact(e.date)}T${time(e.startTime)}`);
      const end = e.endTime ?? `${String(Math.min(23, Number(e.startTime.slice(0, 2)) + 3)).padStart(2, "0")}${e.startTime.slice(2)}`;
      lines.push(`DTEND${tz}:${compact(e.date)}T${time(end)}`);
    } else {
      lines.push(`DTSTART;VALUE=DATE:${compact(e.date)}`, `DTEND;VALUE=DATE:${compact(nextDay(e.date))}`);
    }
    lines.push(`SUMMARY:${escape(e.title)}`);
    if (e.location) lines.push(`LOCATION:${escape(e.location)}`);
    if (e.description) lines.push(`DESCRIPTION:${escape(e.description)}`);
    lines.push("END:VEVENT");
  }
  lines.push("END:VCALENDAR");
  return lines.map(fold).join("\r\n") + "\r\n";
}
