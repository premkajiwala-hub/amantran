import { useMemo, useState } from "react";
import Papa from "papaparse";
import { BottomBar, Badge, Button, Card, Directions, Notice, inputClass } from "@/components/ui";
import { detectColumns, parsePastedList, parseVcard, rowsFromTable, type ImportRow } from "@/lib/import";
import { checkPhone } from "@/lib/phone";
import { makeGuest } from "@/lib/project";
import type { Guest } from "@/lib/types";
import { Amantran, errorCode, isNativeApp, type NativeContact } from "@/native/amantran";
import { useProject } from "@/state";

const SHOW_MAX = 300;

/** The number to use for a contact: their WhatsApp number when known, else the first. */
function bestPhone(c: NativeContact) {
  return c.phones.find((p) => p.whatsapp) ?? c.phones[0];
}

export function ContactsScreen({ onNext }: { onNext: () => void }) {
  const { project, update } = useProject();
  const [contacts, setContacts] = useState<NativeContact[] | null>(null);
  const [waInfo, setWaInfo] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [query, setQuery] = useState("");
  const [onlyWa, setOnlyWa] = useState(true);
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [message, setMessage] = useState<string | null>(null);

  const invited = useMemo(() => new Set(project.guests.map((g) => g.e164).filter(Boolean)), [project.guests]);

  async function loadContacts() {
    setLoading(true);
    setError(null);
    try {
      const r = await Amantran.getContacts();
      setContacts(r.contacts);
      setWaInfo(r.whatsappInfoAvailable);
      setOnlyWa(r.whatsappInfoAvailable);
    } catch (e) {
      setError(
        errorCode(e) === "permission_denied"
          ? "Amantran needs permission to read contacts. Allow it in your phone's settings, or add guests by hand below."
          : "Couldn't read your contacts.",
      );
    } finally {
      setLoading(false);
    }
  }

  const visible = useMemo(() => {
    if (!contacts) return [];
    const q = query.trim().toLowerCase();
    const digits = q.replace(/\D/g, "");
    return contacts.filter((c) => {
      if (onlyWa && waInfo && !c.whatsapp) return false;
      if (!q) return true;
      return c.name.toLowerCase().includes(q) || (digits.length > 2 && c.phones.some((p) => p.number.replace(/\D/g, "").includes(digits)));
    });
  }, [contacts, query, onlyWa, waInfo]);

  function addGuests(rows: { contactName: string; phone: string; onWhatsApp: boolean | null; source: Guest["source"] }[]) {
    const seen = new Set(project.guests.map((g) => g.e164).filter(Boolean));
    const fresh: Guest[] = [];
    let duplicates = 0;
    for (const row of rows) {
      const g = makeGuest(row, project);
      if (g.e164 && seen.has(g.e164)) {
        duplicates++;
        continue;
      }
      if (g.e164) seen.add(g.e164);
      fresh.push(g);
    }
    update((p) => {
      const existing = new Set(p.guests.map((g) => g.e164).filter(Boolean));
      return { ...p, guests: [...p.guests, ...fresh.filter((g) => !g.e164 || !existing.has(g.e164))] };
    });
    setMessage(
      `Added ${fresh.length} ${fresh.length === 1 ? "guest" : "guests"}${
        duplicates ? `; ${duplicates} already in the list ${duplicates === 1 ? "was" : "were"} skipped` : ""
      }.`,
    );
  }

  function addSelected() {
    if (!contacts) return;
    const rows = contacts
      .filter((c) => selected.has(c.id))
      .map((c) => {
        const phone = bestPhone(c);
        return {
          contactName: c.name,
          phone: phone.number,
          onWhatsApp: waInfo ? phone.whatsapp || c.whatsapp : null,
          source: "contacts" as const,
        };
      });
    addGuests(rows);
    setSelected(new Set());
  }

  function fromRows(rows: ImportRow[]) {
    addGuests(rows.map((r) => ({ contactName: r.name, phone: r.phone, onWhatsApp: null, source: "file" as const })));
  }

  async function onFile(file: File) {
    const text = await file.text();
    if (file.name.toLowerCase().endsWith(".vcf")) return fromRows(parseVcard(text));
    const data = Papa.parse<string[]>(text, { skipEmptyLines: true }).data;
    if (data.length > 1) fromRows(rowsFromTable(data.slice(1), detectColumns(data[0])));
  }

  return (
    <>
      <Directions title="Choose your guests">
        Load your phone's contacts and tick everyone you're inviting. People on WhatsApp are marked. You can also add
        someone by name and number.
      </Directions>

      {message ? (
        <div className="mb-3">
          <Notice tone="good">{message}</Notice>
        </div>
      ) : null}

      {!contacts ? (
        <Card className="mb-4 flex flex-col items-center gap-3 py-8 text-center">
          <p className="text-sm text-muted">
            Your contacts stay on this phone. Amantran only keeps the guests you pick.
          </p>
          <Button onClick={loadContacts} disabled={loading} className="w-full max-w-xs">
            {loading ? "Loading…" : "Load my contacts"}
          </Button>
          {!isNativeApp ? <p className="text-xs text-muted">In a browser this shows sample contacts.</p> : null}
          {error ? <Notice tone="bad">{error}</Notice> : null}
        </Card>
      ) : (
        <Card className="mb-4 flex flex-col gap-3">
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search name or number"
            className={inputClass}
          />
          <div className="flex flex-wrap items-center justify-between gap-2 text-sm">
            {waInfo ? (
              <label className="flex items-center gap-2">
                <input type="checkbox" checked={onlyWa} onChange={(e) => setOnlyWa(e.target.checked)} />
                Only people on WhatsApp
              </label>
            ) : (
              <span className="text-xs text-muted">This phone doesn't show who's on WhatsApp.</span>
            )}
            <button
              className="text-maroon"
              onClick={() => {
                const next = new Set(selected);
                const all = visible.every((c) => next.has(c.id));
                for (const c of visible) {
                  if (all) next.delete(c.id);
                  else if (!invited.has(checkPhone(bestPhone(c).number).e164 ?? "")) next.add(c.id);
                }
                setSelected(next);
              }}
            >
              {visible.length && visible.every((c) => selected.has(c.id)) ? "Clear" : `Select all ${visible.length}`}
            </button>
          </div>
          <ul className="max-h-[50vh] divide-y divide-line overflow-y-auto rounded-xl border border-line">
            {visible.slice(0, SHOW_MAX).map((c) => {
              const phone = bestPhone(c);
              const already = invited.has(checkPhone(phone.number).e164 ?? "");
              return (
                <li key={c.id}>
                  <label className={`flex items-center gap-3 px-3 py-2.5 ${already ? "opacity-50" : ""}`}>
                    <input
                      type="checkbox"
                      className="h-5 w-5 accent-maroon"
                      disabled={already}
                      checked={selected.has(c.id)}
                      onChange={(e) => {
                        const next = new Set(selected);
                        if (e.target.checked) next.add(c.id);
                        else next.delete(c.id);
                        setSelected(next);
                      }}
                    />
                    <span className="min-w-0 flex-1">
                      <span className="block truncate font-medium">{c.name || "No name"}</span>
                      <span className="block text-xs text-muted">{phone.number}</span>
                    </span>
                    {already ? <Badge tone="good">Added</Badge> : c.whatsapp ? <Badge tone="good">WhatsApp</Badge> : null}
                  </label>
                </li>
              );
            })}
            {visible.length > SHOW_MAX ? (
              <li className="px-3 py-2 text-xs text-muted">Showing {SHOW_MAX} of {visible.length}. Search to find others.</li>
            ) : null}
            {visible.length === 0 ? <li className="px-3 py-4 text-center text-sm text-muted">No contacts match.</li> : null}
          </ul>
          <Button onClick={addSelected} disabled={selected.size === 0}>
            Add {selected.size || ""} to my guest list
          </Button>
        </Card>
      )}

      <ManualAdd onAdd={(name, phone) => addGuests([{ contactName: name, phone, onWhatsApp: null, source: "manual" }])} />

      <details className="mt-4 rounded-2xl border border-line bg-card p-4 text-sm">
        <summary className="cursor-pointer font-medium">Other ways to add guests</summary>
        <div className="mt-3 flex flex-col gap-3">
          <label className="flex flex-col gap-1">
            <span>A contacts file (.vcf) or a spreadsheet saved as .csv</span>
            <input
              type="file"
              accept=".vcf,.csv,text/vcard,text/csv"
              onChange={(e) => {
                const f = e.target.files?.[0];
                e.target.value = "";
                if (f) void onFile(f);
              }}
            />
          </label>
          <PasteList onAdd={(rows) => fromRows(rows)} />
        </div>
      </details>

      <BottomBar>
        <Button className="w-full" disabled={project.guests.length === 0} onClick={onNext}>
          {project.guests.length
            ? `Next: check ${project.guests.length} ${project.guests.length === 1 ? "name" : "names"}`
            : "Add guests to continue"}
        </Button>
      </BottomBar>
    </>
  );
}

function ManualAdd({ onAdd }: { onAdd: (name: string, phone: string) => void }) {
  const [name, setName] = useState("");
  const [phone, setPhone] = useState("");
  const check = phone ? checkPhone(phone) : null;
  return (
    <Card>
      <h2 className="mb-2 font-semibold">Add someone by hand</h2>
      <form
        className="flex flex-col gap-2"
        onSubmit={(e) => {
          e.preventDefault();
          if (!name.trim() || !check?.e164) return;
          onAdd(name, phone);
          setName("");
          setPhone("");
        }}
      >
        <input value={name} onChange={(e) => setName(e.target.value)} placeholder="Name, e.g. Rajeshbhai Patel" className={inputClass} />
        <input
          value={phone}
          onChange={(e) => setPhone(e.target.value)}
          placeholder="WhatsApp number"
          inputMode="tel"
          className={inputClass}
        />
        {phone && !check?.e164 ? <p className="text-xs text-alert">This number doesn't look right yet.</p> : null}
        <Button type="submit" variant="secondary" disabled={!name.trim() || !check?.e164}>
          Add guest
        </Button>
      </form>
    </Card>
  );
}

function PasteList({ onAdd }: { onAdd: (rows: ImportRow[]) => void }) {
  const [text, setText] = useState("");
  return (
    <div className="flex flex-col gap-2">
      <span>Or paste a list, one guest per line:</span>
      <textarea
        value={text}
        onChange={(e) => setText(e.target.value)}
        rows={4}
        placeholder={"Rajesh Patel, 98765 43210\nMeet Shah +91 99887 76655"}
        className={inputClass}
      />
      <Button
        variant="secondary"
        disabled={!text.trim()}
        onClick={() => {
          onAdd(parsePastedList(text).filter((r) => r.phone));
          setText("");
        }}
      >
        Add these
      </Button>
    </div>
  );
}
