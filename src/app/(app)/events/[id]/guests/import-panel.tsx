"use client";

import { useMemo, useState, useTransition } from "react";
import Papa from "papaparse";
import { readSheet } from "read-excel-file/browser";
import { Badge, Button, Card, Field, inputClass } from "@/components/ui";
import {
  detectColumns,
  parsePastedList,
  parseVcard,
  rowsFromTable,
  type ColumnMapping,
  type ImportRow,
} from "@/lib/import";
import { checkPhone, NUMBER_STATUS_LABELS, SENDABLE } from "@/lib/phone";
import type { ImportResult } from "./actions";

type Source = "paste" | "file" | "contacts" | "manual";
type Group = { id: string; name: string };

type ContactsManager = {
  select: (
    props: string[],
    opts: { multiple: boolean },
  ) => Promise<{ name?: string[]; tel?: string[] }[]>;
};

export function ImportPanel({
  groups,
  importAction,
}: {
  groups: Group[];
  importAction: (
    rows: ImportRow[],
    defaultGroupId: string | null,
  ) => Promise<ImportResult>;
}) {
  const [source, setSource] = useState<Source>("paste");
  const [rows, setRows] = useState<ImportRow[]>([]);
  const [selected, setSelected] = useState<Set<number>>(new Set());
  const [table, setTable] = useState<{ headers: string[]; body: unknown[][] } | null>(null);
  const [mapping, setMapping] = useState<ColumnMapping>({});
  const [defaultGroup, setDefaultGroup] = useState<string>("");
  const [paste, setPaste] = useState("");
  const [message, setMessage] = useState<{ tone: "good" | "bad"; text: string } | null>(null);
  const [pending, startTransition] = useTransition();

  const hasContactPicker =
    typeof navigator !== "undefined" && "contacts" in navigator && "ContactsManager" in window;

  function load(newRows: ImportRow[]) {
    setRows(newRows);
    setSelected(new Set(newRows.map((_, i) => i)));
    setMessage(null);
  }

  function applyMapping(t: { headers: string[]; body: unknown[][] }, m: ColumnMapping) {
    setMapping(m);
    load(rowsFromTable(t.body, m));
  }

  async function onFile(file: File) {
    setMessage(null);
    const lower = file.name.toLowerCase();
    try {
      if (lower.endsWith(".vcf")) {
        setTable(null);
        load(parseVcard(await file.text()));
        return;
      }
      let data: unknown[][];
      if (lower.endsWith(".xlsx")) {
        data = (await readSheet(file)) as unknown[][];
      } else if (lower.endsWith(".csv") || lower.endsWith(".txt")) {
        const parsed = Papa.parse<string[]>(await file.text(), { skipEmptyLines: true });
        data = parsed.data;
      } else {
        setMessage({ tone: "bad", text: "Use a .csv, .xlsx or .vcf file. Save .xls files as .xlsx first." });
        return;
      }
      if (data.length < 2) {
        setMessage({ tone: "bad", text: "The file has no guest rows under the header row." });
        return;
      }
      const t = { headers: data[0].map((h) => String(h ?? "")), body: data.slice(1) };
      setTable(t);
      applyMapping(t, detectColumns(t.headers));
    } catch {
      setMessage({ tone: "bad", text: "Couldn't read that file." });
    }
  }

  async function pickContacts() {
    try {
      const contacts = await (navigator as unknown as { contacts: ContactsManager }).contacts.select(
        ["name", "tel"],
        { multiple: true },
      );
      load(contacts.map((c) => ({ name: c.name?.[0] ?? "", phone: c.tel?.[0] ?? "" })));
    } catch {
      setMessage({ tone: "bad", text: "Contacts weren't shared." });
    }
  }

  const checks = useMemo(() => rows.map((r) => checkPhone(r.phone)), [rows]);
  const selectedRows = rows.filter((_, i) => selected.has(i));

  function submit() {
    startTransition(async () => {
      const result = await importAction(selectedRows, defaultGroup || null);
      if (!result.ok) {
        setMessage({ tone: "bad", text: result.error });
        return;
      }
      const parts = [`Added ${result.added} ${result.added === 1 ? "household" : "households"}.`];
      if (result.duplicates.length) {
        parts.push(
          `Skipped ${result.duplicates.length} duplicate number${result.duplicates.length === 1 ? "" : "s"} (${result.duplicates
            .slice(0, 3)
            .map((d) => `${d.name} = ${d.existing}`)
            .join("; ")}${result.duplicates.length > 3 ? "…" : ""}).`,
        );
      }
      if (result.toFix) {
        parts.push(
          `${result.toFix} ${result.toFix === 1 ? "number needs" : "numbers need"} fixing in the list below.`,
        );
      }
      setMessage({ tone: "good", text: parts.join(" ") });
      setRows([]);
      setSelected(new Set());
      setTable(null);
      setPaste("");
    });
  }

  const tabs: { id: Source; label: string; show: boolean }[] = [
    { id: "paste", label: "Paste a list", show: true },
    { id: "file", label: "CSV, Excel or vCard", show: true },
    { id: "contacts", label: "Phone contacts", show: hasContactPicker },
    { id: "manual", label: "Add one", show: true },
  ];

  return (
    <Card>
      <h2 className="mb-3 font-semibold">Add guests</h2>
      <div className="mb-4 flex flex-wrap gap-2" role="tablist">
        {tabs
          .filter((t) => t.show)
          .map((t) => (
            <button
              key={t.id}
              role="tab"
              aria-selected={source === t.id}
              onClick={() => setSource(t.id)}
              className={`rounded-full border px-3 py-1 text-sm ${
                source === t.id ? "border-maroon bg-maroon-soft text-maroon" : "border-line text-muted"
              }`}
            >
              {t.label}
            </button>
          ))}
      </div>

      {source === "paste" ? (
        <div className="flex flex-col gap-2">
          <textarea
            value={paste}
            onChange={(e) => setPaste(e.target.value)}
            rows={6}
            placeholder={"One guest per line, for example:\nRajesh Patel, 98765 43210\nMeet Shah  +91 99887 76655"}
            className={inputClass}
          />
          <div>
            <Button variant="secondary" onClick={() => load(parsePastedList(paste))} disabled={!paste.trim()}>
              Read list
            </Button>
          </div>
        </div>
      ) : null}

      {source === "file" ? (
        <div className="flex flex-col gap-2 text-sm">
          <input
            type="file"
            accept=".csv,.xlsx,.vcf,.txt"
            onChange={(e) => e.target.files?.[0] && onFile(e.target.files[0])}
            className="text-sm"
          />
          <p className="text-xs text-muted">
            The file is read on this device. Only the guests you select are uploaded.
          </p>
          {table ? (
            <div className="grid gap-2 sm:grid-cols-5">
              {(
                [
                  ["name", "Full name"],
                  ["first", "First name"],
                  ["last", "Last name"],
                  ["phone", "Phone"],
                  ["group", "Group"],
                ] as [keyof ColumnMapping, string][]
              ).map(([key, label]) => (
                <Field key={key} label={label}>
                  <select
                    className={inputClass}
                    value={mapping[key] ?? ""}
                    onChange={(e) =>
                      applyMapping(table, {
                        ...mapping,
                        [key]: e.target.value === "" ? undefined : Number(e.target.value),
                      })
                    }
                  >
                    <option value="">—</option>
                    {table.headers.map((h, i) => (
                      <option key={i} value={i}>
                        {h || `Column ${i + 1}`}
                      </option>
                    ))}
                  </select>
                </Field>
              ))}
            </div>
          ) : null}
        </div>
      ) : null}

      {source === "contacts" ? (
        <div className="flex flex-col gap-2 text-sm">
          <p className="text-muted">
            Pick guests from this phone&apos;s contacts. Only the ones you pick are shared with Amantran.
          </p>
          <div>
            <Button variant="secondary" onClick={pickContacts}>
              Choose contacts
            </Button>
          </div>
        </div>
      ) : null}

      {source === "manual" ? <ManualRow onAdd={(r) => load([...rows, r])} /> : null}

      {message ? (
        <p
          className={`mt-4 rounded-lg px-3 py-2 text-sm ${
            message.tone === "good" ? "bg-leaf-soft text-leaf" : "bg-alert-soft text-alert"
          }`}
        >
          {message.text}
        </p>
      ) : null}

      {rows.length ? (
        <div className="mt-4">
          <div className="mb-2 flex flex-wrap items-end justify-between gap-3">
            <p className="text-sm text-muted">
              {selected.size} of {rows.length} selected
            </p>
            <div className="flex flex-wrap items-end gap-2">
              <Field label="Group for guests without one">
                <select
                  value={defaultGroup}
                  onChange={(e) => setDefaultGroup(e.target.value)}
                  className={inputClass}
                >
                  <option value="">No group</option>
                  {groups.map((g) => (
                    <option key={g.id} value={g.id}>
                      {g.name}
                    </option>
                  ))}
                </select>
              </Field>
              <Button onClick={submit} disabled={pending || selected.size === 0}>
                {pending ? "Importing…" : `Import ${selected.size}`}
              </Button>
            </div>
          </div>
          <div className="max-h-96 overflow-auto rounded-lg border border-line">
            <table className="w-full text-sm">
              <thead className="sticky top-0 bg-paper text-left text-xs text-muted">
                <tr>
                  <th className="p-2">
                    <input
                      type="checkbox"
                      aria-label="Select all"
                      checked={selected.size === rows.length}
                      onChange={(e) =>
                        setSelected(e.target.checked ? new Set(rows.map((_, i) => i)) : new Set())
                      }
                    />
                  </th>
                  <th className="p-2">Name</th>
                  <th className="p-2">Number</th>
                  <th className="p-2">Group</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((r, i) => {
                  const c = checks[i];
                  const ok = SENDABLE.includes(c.status);
                  return (
                    <tr key={i} className="border-t border-line">
                      <td className="p-2">
                        <input
                          type="checkbox"
                          aria-label={`Select ${r.name}`}
                          checked={selected.has(i)}
                          onChange={(e) => {
                            const next = new Set(selected);
                            if (e.target.checked) next.add(i);
                            else next.delete(i);
                            setSelected(next);
                          }}
                        />
                      </td>
                      <td className="p-2">{r.name || <span className="text-muted">No name</span>}</td>
                      <td className="p-2">
                        <span className="mr-2">{c.masked || "—"}</span>
                        <Badge tone={c.status === "valid" ? "good" : ok ? "warn" : "bad"}>
                          {NUMBER_STATUS_LABELS[c.status]}
                        </Badge>
                      </td>
                      <td className="p-2 text-muted">{r.group ?? ""}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      ) : null}
    </Card>
  );
}

function ManualRow({ onAdd }: { onAdd: (row: ImportRow) => void }) {
  const [name, setName] = useState("");
  const [phone, setPhone] = useState("");
  return (
    <form
      className="grid gap-2 sm:grid-cols-[1fr_1fr_auto]"
      onSubmit={(e) => {
        e.preventDefault();
        if (!name.trim() && !phone.trim()) return;
        onAdd({ name, phone });
        setName("");
        setPhone("");
      }}
    >
      <input
        value={name}
        onChange={(e) => setName(e.target.value)}
        placeholder="Name, e.g. Rajeshbhai Patel"
        className={inputClass}
      />
      <input
        value={phone}
        onChange={(e) => setPhone(e.target.value)}
        placeholder="WhatsApp number"
        inputMode="tel"
        className={inputClass}
      />
      <Button type="submit" variant="secondary">
        Add to list
      </Button>
    </form>
  );
}
