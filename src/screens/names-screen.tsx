import { useMemo, useState } from "react";
import { BottomBar, Badge, Button, Card, Directions, Notice, inputClass } from "@/components/ui";
import { ApiError, callApi } from "@/lib/api";
import { LANGUAGE_NAMES } from "@/lib/i18n";
import { hasFamily, hasHonorific, hasTitle, toggleFamily, toggleHonorific, toggleTitle } from "@/lib/name-chips";
import { FLAG_LABELS, type NameFlag } from "@/lib/names";
import { checkPhone } from "@/lib/phone";
import { guestIssues } from "@/lib/project";
import type { Guest } from "@/lib/types";
import { useProject } from "@/state";

type Filter = "attention" | "all";

/** Problems that stop a guest's invitation from being sent. Others are warnings. */
const BLOCKING = ["No name", "Number needs fixing", "Same number twice"];

export function NamesScreen({ onNext }: { onNext: () => void }) {
  const { project, update } = useProject();
  const [filter, setFilter] = useState<Filter>("attention");
  const [converting, setConverting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const issues = useMemo(
    () => new Map(project.guests.map((g) => [g.id, guestIssues(g, project.guests)])),
    [project.guests],
  );
  const needsLook = (g: Guest) =>
    (issues.get(g.id) ?? []).some((i) => BLOCKING.includes(i)) || !g.reviewed;
  const attention = project.guests.filter(needsLook);
  // Keep a guest on screen while it's being edited, even once it's fixed.
  const [pinned, setPinned] = useState<Set<string>>(new Set());
  const shown = filter === "all" ? project.guests : project.guests.filter((g) => needsLook(g) || pinned.has(g.id));

  const setGuest = (id: string, patch: Partial<Guest>) => {
    setPinned((s) => (s.has(id) ? s : new Set(s).add(id)));
    update((p) => ({ ...p, guests: p.guests.map((g) => (g.id === id ? { ...g, ...patch } : g)) }));
  };

  const nativeLang = project.cardLanguage !== "en" ? project.cardLanguage : null;
  const converted = project.guests.some((g) => g.latinName);

  async function convertNames() {
    if (!nativeLang) return;
    setConverting(true);
    setError(null);
    try {
      const guests = project.guests;
      const out: string[] = [];
      for (let i = 0; i < guests.length; i += 150) {
        const batch = guests.slice(i, i + 150).map((g) => g.name);
        const r = await callApi<{ names: string[] }>("transliterate", { target: nativeLang, names: batch });
        out.push(...r.names);
      }
      const byId = new Map(guests.map((g, i) => [g.id, out[i]]));
      update((p) => ({
        ...p,
        guests: p.guests.map((g) =>
          byId.has(g.id) ? { ...g, latinName: g.latinName ?? g.name, name: byId.get(g.id) || g.name } : g,
        ),
      }));
    } catch (e) {
      setError(e instanceof ApiError ? e.message : "Couldn't convert the names.");
    } finally {
      setConverting(false);
    }
  }

  return (
    <>
      <Directions title="Check the names">
        This is how each name will appear on the card and in the message. Fix anything that looks odd, like "Prem
        College" or "Mummy". Use the buttons to add Shri, Smt., bhai, ben or "& Family".
      </Directions>

      <div className="mb-3 flex gap-2">
        {(
          [
            ["attention", `Needs a look (${attention.length})`],
            ["all", `All (${project.guests.length})`],
          ] as [Filter, string][]
        ).map(([id, label]) => (
          <button
            key={id}
            onClick={() => {
              setFilter(id);
              setPinned(new Set());
            }}
            className={`rounded-full border px-3 py-1.5 text-sm ${
              filter === id ? "border-maroon bg-maroon-soft text-maroon" : "border-line text-muted"
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {nativeLang ? (
        <Card className="mb-3 flex flex-col gap-2">
          <p className="text-sm">
            Your card is in {LANGUAGE_NAMES[nativeLang].english}. Write the names in {LANGUAGE_NAMES[nativeLang].native} letters too?
          </p>
          <div className="flex flex-wrap gap-2">
            <Button variant="secondary" onClick={convertNames} disabled={converting}>
              {converting ? "Converting…" : `Write all names in ${LANGUAGE_NAMES[nativeLang].native}`}
            </Button>
            {converted ? (
              <Button
                variant="ghost"
                onClick={() =>
                  update((p) => ({
                    ...p,
                    guests: p.guests.map((g) => (g.latinName ? { ...g, name: g.latinName, latinName: null } : g)),
                  }))
                }
              >
                Back to English letters
              </Button>
            ) : null}
          </div>
          {converted ? <p className="text-xs text-muted">AI converted these; check each one.</p> : null}
          {error ? <Notice tone="bad">{error}</Notice> : null}
        </Card>
      ) : null}

      {shown.length === 0 ? (
        <Card className="text-center text-sm text-muted">
          {filter === "attention" ? "Every name looks good." : "No guests yet."}
        </Card>
      ) : (
        <ul className="flex flex-col gap-3">
          {shown.map((g) => (
            <GuestRow
              key={g.id}
              guest={g}
              issues={issues.get(g.id) ?? []}
              onChange={(patch) => setGuest(g.id, patch)}
              onRemove={() => update((p) => ({ ...p, guests: p.guests.filter((x) => x.id !== g.id) }))}
            />
          ))}
        </ul>
      )}

      <BottomBar>
        <Button className="w-full" onClick={onNext}>
          {attention.length ? `Next anyway (${attention.length} still marked)` : "Names look right · Next: functions"}
        </Button>
      </BottomBar>
    </>
  );
}

function Chip({ on, onClick, children }: { on: boolean; onClick: () => void; children: string }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={on}
      className={`rounded-full border px-3 py-1 text-xs ${on ? "border-maroon bg-maroon text-white" : "border-line"}`}
    >
      {children}
    </button>
  );
}

function GuestRow({
  guest,
  issues,
  onChange,
  onRemove,
}: {
  guest: Guest;
  issues: string[];
  onChange: (patch: Partial<Guest>) => void;
  onRemove: () => void;
}) {
  const [phone, setPhone] = useState(guest.phone);
  const name = guest.name;
  const flags = guest.reviewed ? [] : guest.flags;
  return (
    <li className="rounded-2xl border border-line bg-card p-3">
      <div className="flex items-start gap-2">
        <input
          aria-label="Name on the card"
          value={name}
          onChange={(e) => onChange({ name: e.target.value, reviewed: true })}
          className={`${inputClass} text-base font-medium`}
        />
        <button onClick={onRemove} aria-label={`Remove ${name}`} className="min-h-11 px-2 text-muted">
          ✕
        </button>
      </div>
      <div className="mt-2 flex flex-wrap gap-1.5">
        <Chip on={hasTitle(name, "Shri")} onClick={() => onChange({ name: toggleTitle(name, "Shri"), reviewed: true })}>
          Shri
        </Chip>
        <Chip on={hasTitle(name, "Smt.")} onClick={() => onChange({ name: toggleTitle(name, "Smt."), reviewed: true })}>
          Smt.
        </Chip>
        <Chip on={hasHonorific(name, "bhai")} onClick={() => onChange({ name: toggleHonorific(name, "bhai"), reviewed: true })}>
          bhai
        </Chip>
        <Chip on={hasHonorific(name, "ben")} onClick={() => onChange({ name: toggleHonorific(name, "ben"), reviewed: true })}>
          ben
        </Chip>
        <Chip on={hasFamily(name)} onClick={() => onChange({ name: toggleFamily(name), reviewed: true })}>
          & Family
        </Chip>
      </div>
      <div className="mt-2 flex items-center gap-2">
        <input
          aria-label="WhatsApp number"
          value={phone}
          inputMode="tel"
          onChange={(e) => setPhone(e.target.value)}
          onBlur={() => {
            const check = checkPhone(phone);
            onChange({ phone: check.display ?? phone, e164: check.e164 ?? null, numberStatus: check.status });
            if (check.display) setPhone(check.display);
          }}
          className={`${inputClass} text-sm`}
        />
        {guest.onWhatsApp ? <Badge tone="good">WhatsApp</Badge> : null}
      </div>
      <p className="mt-1 text-xs text-muted">Saved in your phone as “{guest.contactName || "—"}”</p>
      {issues.length || flags.length ? (
        <div className="mt-2 flex flex-wrap items-center gap-1.5">
          {issues.map((i) => (
            <Badge key={i} tone={i === "Not on WhatsApp" || i.startsWith("Same name") ? "warn" : "bad"}>
              {i}
            </Badge>
          ))}
          {flags.map((f) => (
            <Badge key={f} tone="warn">
              {FLAG_LABELS[f as NameFlag] ?? f}
            </Badge>
          ))}
          {!guest.reviewed ? (
            <button className="ml-auto text-xs font-medium text-maroon" onClick={() => onChange({ reviewed: true })}>
              Looks fine
            </button>
          ) : null}
        </div>
      ) : null}
    </li>
  );
}
