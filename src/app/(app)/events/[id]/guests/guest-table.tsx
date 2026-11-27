"use client";

import { useMemo, useState, useTransition } from "react";
import type { NumberStatus, WhatsappStatus } from "@/db/schema";
import { Badge, Button, inputClass } from "@/components/ui";
import { NUMBER_STATUS_LABELS, SENDABLE } from "@/lib/phone";

export type GuestRow = {
  id: string;
  rawName: string;
  inviteToken: string;
  groupName: string | null;
  phoneId: string | null;
  masked: string;
  numberStatus: NumberStatus | null;
  whatsappStatus: WhatsappStatus | null;
};

type Filter = "all" | "fix" | "assumed";

export function GuestTable({
  rows,
  updatePhone,
  deleteHouseholds,
}: {
  rows: GuestRow[];
  updatePhone: (phoneId: string, raw: string) => Promise<{ error?: string }>;
  deleteHouseholds: (ids: string[]) => Promise<void>;
}) {
  const [filter, setFilter] = useState<Filter>("all");
  const [query, setQuery] = useState("");
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [pending, startTransition] = useTransition();

  const needsFix = (r: GuestRow) =>
    !r.numberStatus || !SENDABLE.includes(r.numberStatus) || r.whatsappStatus === "unreachable";

  const visible = useMemo(() => {
    const q = query.trim().toLowerCase();
    return rows.filter((r) => {
      if (filter === "fix" && !needsFix(r)) return false;
      if (filter === "assumed" && r.numberStatus !== "assumed_cc") return false;
      return !q || r.rawName.toLowerCase().includes(q) || (r.groupName ?? "").toLowerCase().includes(q);
    });
  }, [rows, filter, query]);

  const fixCount = rows.filter(needsFix).length;

  return (
    <div>
      <div className="mb-3 flex flex-wrap items-center gap-2">
        {(
          [
            ["all", `All (${rows.length})`],
            ["fix", `Needs fixing (${fixCount})`],
            ["assumed", "+91 assumed"],
          ] as [Filter, string][]
        ).map(([id, label]) => (
          <button
            key={id}
            onClick={() => setFilter(id)}
            className={`rounded-full border px-3 py-1 text-sm ${
              filter === id ? "border-maroon bg-maroon-soft text-maroon" : "border-line text-muted"
            }`}
          >
            {label}
          </button>
        ))}
        <input
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Search names or groups"
          className={`${inputClass} max-w-xs`}
        />
        {selected.size ? (
          <Button
            variant="danger"
            disabled={pending}
            onClick={() => {
              if (confirm(`Remove ${selected.size} guests? Their RSVPs are removed too.`)) {
                startTransition(async () => {
                  await deleteHouseholds([...selected]);
                  setSelected(new Set());
                });
              }
            }}
          >
            Remove {selected.size}
          </Button>
        ) : null}
      </div>
      <div className="overflow-x-auto rounded-lg border border-line bg-card">
        <table className="w-full text-sm">
          <thead className="bg-paper text-left text-xs text-muted">
            <tr>
              <th className="w-8 p-2">
                <input
                  type="checkbox"
                  aria-label="Select all shown"
                  checked={visible.length > 0 && visible.every((r) => selected.has(r.id))}
                  onChange={(e) =>
                    setSelected(e.target.checked ? new Set(visible.map((r) => r.id)) : new Set())
                  }
                />
              </th>
              <th className="p-2">Contact name</th>
              <th className="p-2">Number</th>
              <th className="p-2">Group</th>
              <th className="p-2">Invitation</th>
            </tr>
          </thead>
          <tbody>
            {visible.map((r) => (
              <tr key={r.id} className="border-t border-line align-top">
                <td className="p-2">
                  <input
                    type="checkbox"
                    aria-label={`Select ${r.rawName}`}
                    checked={selected.has(r.id)}
                    onChange={(e) => {
                      const next = new Set(selected);
                      if (e.target.checked) next.add(r.id);
                      else next.delete(r.id);
                      setSelected(next);
                    }}
                  />
                </td>
                <td className="p-2">{r.rawName || <span className="text-muted">No name</span>}</td>
                <td className="p-2">
                  <NumberCell row={r} updatePhone={updatePhone} />
                </td>
                <td className="p-2 text-muted">{r.groupName ?? "—"}</td>
                <td className="p-2">
                  <a
                    href={`/i/${r.inviteToken}`}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="text-xs text-maroon hover:underline"
                  >
                    Open
                  </a>
                </td>
              </tr>
            ))}
            {visible.length === 0 ? (
              <tr>
                <td colSpan={5} className="p-4 text-center text-muted">
                  Nothing to show.
                </td>
              </tr>
            ) : null}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function NumberCell({
  row,
  updatePhone,
}: {
  row: GuestRow;
  updatePhone: (phoneId: string, raw: string) => Promise<{ error?: string }>;
}) {
  const [editing, setEditing] = useState(false);
  const [value, setValue] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [pending, startTransition] = useTransition();
  const status = row.numberStatus;
  const ok = status ? SENDABLE.includes(status) : false;

  if (editing && row.phoneId) {
    const phoneId = row.phoneId;
    return (
      <form
        className="flex flex-wrap items-center gap-2"
        onSubmit={(e) => {
          e.preventDefault();
          startTransition(async () => {
            const result = await updatePhone(phoneId, value);
            if (result.error) setError(result.error);
            else {
              setEditing(false);
              setError(null);
            }
          });
        }}
      >
        <input
          autoFocus
          value={value}
          onChange={(e) => setValue(e.target.value)}
          placeholder="+91 98765 43210"
          inputMode="tel"
          className={`${inputClass} max-w-48`}
        />
        <Button type="submit" disabled={pending}>
          Save
        </Button>
        <Button type="button" variant="ghost" onClick={() => setEditing(false)}>
          Cancel
        </Button>
        {error ? <span className="w-full text-xs text-alert">{error}</span> : null}
      </form>
    );
  }

  return (
    <div className="flex flex-wrap items-center gap-2">
      <span>{row.masked}</span>
      {status ? (
        <Badge tone={status === "valid" ? "good" : ok ? "warn" : "bad"}>{NUMBER_STATUS_LABELS[status]}</Badge>
      ) : null}
      {row.whatsappStatus === "unreachable" ? <Badge tone="bad">Not on WhatsApp</Badge> : null}
      {row.phoneId ? (
        <button
          onClick={() => {
            setValue("");
            setEditing(true);
          }}
          className="text-xs text-maroon hover:underline"
        >
          {ok ? "Change" : "Fix"}
        </button>
      ) : null}
    </div>
  );
}
