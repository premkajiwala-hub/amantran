"use client";

import { useMemo, useRef, useState, useTransition } from "react";
import type { Lang, NameStyle, ReviewState } from "@/db/schema";
import { Badge, Button, inputClass } from "@/components/ui";
import {
  effectiveLanguage,
  formalLineFor,
  greetingFor,
  missingNativeName,
  type GroupStyle,
} from "@/lib/household-text";
import { LANGS } from "@/lib/langs";
import { LANGUAGE_NAMES } from "@/lib/i18n";
import {
  FAMILY_SUFFIX_OPTIONS,
  FLAG_LABELS,
  HONORIFIC_OPTIONS,
  SALUTATION_OPTIONS,
  type NameFlag,
} from "@/lib/names";
import type { HouseholdPatchInput } from "./actions";

export type NameRow = {
  id: string;
  rawName: string;
  masked: string;
  flags: string[];
  reviewState: ReviewState;
  salutation: string;
  firstName: string;
  honorific: string;
  lastName: string;
  familySuffix: string;
  overrideLine: string | null;
  greetingOverride: string | null;
  nativeLine: string | null;
  nativeGreeting: string | null;
  language: Lang | null;
  groupId: string | null;
};

type Group = { id: string; name: string; nameStyle: NameStyle; customPattern: string | null; language: Lang | null };
type BulkPatch = {
  salutation?: string;
  honorific?: string;
  familySuffix?: string;
  language?: Lang | null;
  groupId?: string | null;
  approve?: true;
};
type Filter = "review" | "all" | "native";

const small = `${inputClass} min-h-9 px-2 py-1`;

export function NameGrid({
  rows: initial,
  groups,
  defaultLanguage,
  save,
  bulk,
  merge,
}: {
  rows: NameRow[];
  groups: Group[];
  defaultLanguage: Lang;
  save: (id: string, patch: HouseholdPatchInput) => Promise<{ error?: string }>;
  bulk: (ids: string[], patch: BulkPatch) => Promise<{ error?: string }>;
  merge: (ids: string[]) => Promise<{ error?: string }>;
}) {
  const [rows, setRows] = useState(initial);
  const [syncedFrom, setSyncedFrom] = useState(initial);
  if (syncedFrom !== initial) {
    // The server re-rendered (after a bulk action or merge): take its rows.
    setSyncedFrom(initial);
    setRows(initial);
  }
  const [filter, setFilter] = useState<Filter>(
    initial.some((r) => r.reviewState !== "approved") ? "review" : "all",
  );
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [pending, startTransition] = useTransition();
  const firstInputs = useRef(new Map<string, HTMLInputElement>());

  const groupOf = (r: NameRow): GroupStyle => groups.find((g) => g.id === r.groupId) ?? null;
  const langOf = (r: NameRow) => effectiveLanguage(r, groupOf(r), defaultLanguage);

  const counts = {
    review: rows.filter((r) => r.reviewState !== "approved").length,
    native: rows.filter((r) => missingNativeName(r, langOf(r))).length,
  };

  // Keep rows visible while the host edits them, even if they no longer match the filter.
  const [stickyIds, setStickyIds] = useState<Set<string>>(new Set());
  const visible = useMemo(
    () =>
      rows.filter((r) => {
        if (stickyIds.has(r.id)) return true;
        if (filter === "review") return r.reviewState !== "approved";
        if (filter === "native") return missingNativeName(r, effectiveLanguage(r, groups.find((g) => g.id === r.groupId) ?? null, defaultLanguage));
        return true;
      }),
    [rows, filter, stickyIds, groups, defaultLanguage],
  );

  function update(id: string, patch: Partial<NameRow>) {
    setRows((rs) => rs.map((r) => (r.id === id ? { ...r, ...patch } : r)));
    setStickyIds((s) => (s.has(id) ? s : new Set(s).add(id)));
  }

  function persist(row: NameRow, approve: boolean, focusNext: boolean) {
    const idx = visible.findIndex((r) => r.id === row.id);
    const next = visible[idx + 1];
    startTransition(async () => {
      const result = await save(row.id, {
        salutation: row.salutation,
        firstName: row.firstName,
        honorific: row.honorific,
        lastName: row.lastName,
        familySuffix: row.familySuffix,
        overrideLine: row.overrideLine,
        greetingOverride: row.greetingOverride,
        nativeLine: row.nativeLine,
        nativeGreeting: row.nativeGreeting,
        language: row.language,
        approve,
      });
      setErrors((e) => {
        const copy = { ...e };
        if (result.error) copy[row.id] = result.error;
        else delete copy[row.id];
        return copy;
      });
      if (!result.error && approve) {
        setRows((rs) => rs.map((r) => (r.id === row.id ? { ...r, reviewState: "approved" } : r)));
      }
    });
    if (focusNext && next) firstInputs.current.get(next.id)?.focus();
  }

  function runBulk(patch: BulkPatch) {
    const ids = [...selected];
    startTransition(async () => {
      await bulk(ids, patch);
      setSelected(new Set());
      setStickyIds(new Set());
    });
  }

  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-wrap items-center gap-2">
        {(
          [
            ["review", `Needs review (${counts.review})`],
            ["native", `Missing Hindi/Gujarati name (${counts.native})`],
            ["all", `All (${rows.length})`],
          ] as [Filter, string][]
        ).map(([id, label]) => (
          <button
            key={id}
            onClick={() => {
              setFilter(id);
              setStickyIds(new Set());
            }}
            className={`rounded-full border px-3 py-1 text-sm ${
              filter === id ? "border-maroon bg-maroon-soft text-maroon" : "border-line text-muted"
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {selected.size ? (
        <BulkBar
          count={selected.size}
          groups={groups}
          pending={pending}
          onApply={runBulk}
          onMerge={() =>
            startTransition(async () => {
              const result = await merge([...selected]);
              if (result.error) alert(result.error);
              setSelected(new Set());
            })
          }
          onClear={() => setSelected(new Set())}
        />
      ) : null}

      <div className="overflow-x-auto rounded-xl border border-line bg-card">
        <table className="w-full min-w-[980px] text-sm">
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
              <th className="p-2">Saved as</th>
              <th className="p-2">Shri / Smt.</th>
              <th className="p-2">First name</th>
              <th className="p-2">bhai / ben</th>
              <th className="p-2">Surname</th>
              <th className="p-2">Family</th>
              <th className="p-2">Language</th>
              <th className="p-2">How it reads</th>
              <th className="p-2" />
            </tr>
          </thead>
          <tbody>
            {visible.map((r) => {
              const group = groupOf(r);
              const lang = langOf(r);
              const approved = r.reviewState === "approved";
              const onKeyDown = (e: React.KeyboardEvent) => {
                if (e.key === "Enter") {
                  e.preventDefault();
                  persist(r, true, true);
                }
              };
              const blurSave = () => persist(r, false, false);
              return (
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
                  <td className="max-w-48 p-2">
                    <p className="font-medium">{r.rawName || "—"}</p>
                    <p className="text-xs text-muted">{r.masked}</p>
                    <div className="mt-1 flex flex-wrap gap-1">
                      {r.flags.map((f) => (
                        <Badge key={f} tone="warn">
                          {FLAG_LABELS[f as NameFlag] ?? f}
                        </Badge>
                      ))}
                    </div>
                  </td>
                  <td className="p-2">
                    <select
                      aria-label="Salutation"
                      value={r.salutation}
                      onChange={(e) => update(r.id, { salutation: e.target.value })}
                      onBlur={blurSave}
                      onKeyDown={onKeyDown}
                      className={small}
                    >
                      {SALUTATION_OPTIONS.map((s) => (
                        <option key={s} value={s}>
                          {s || "—"}
                        </option>
                      ))}
                    </select>
                  </td>
                  <td className="p-2">
                    <input
                      ref={(el) => {
                        if (el) firstInputs.current.set(r.id, el);
                        else firstInputs.current.delete(r.id);
                      }}
                      aria-label="First name"
                      value={r.firstName}
                      onChange={(e) => update(r.id, { firstName: e.target.value })}
                      onBlur={blurSave}
                      onKeyDown={onKeyDown}
                      className={small}
                    />
                  </td>
                  <td className="p-2">
                    <select
                      aria-label="Honorific"
                      value={r.honorific}
                      onChange={(e) => update(r.id, { honorific: e.target.value })}
                      onBlur={blurSave}
                      onKeyDown={onKeyDown}
                      className={small}
                    >
                      {HONORIFIC_OPTIONS.map((s) => (
                        <option key={s} value={s}>
                          {s || "—"}
                        </option>
                      ))}
                    </select>
                  </td>
                  <td className="p-2">
                    <input
                      aria-label="Surname"
                      value={r.lastName}
                      onChange={(e) => update(r.id, { lastName: e.target.value })}
                      onBlur={blurSave}
                      onKeyDown={onKeyDown}
                      className={small}
                    />
                  </td>
                  <td className="p-2">
                    <select
                      aria-label="Family suffix"
                      value={r.familySuffix}
                      onChange={(e) => update(r.id, { familySuffix: e.target.value })}
                      onBlur={blurSave}
                      onKeyDown={onKeyDown}
                      className={small}
                    >
                      {FAMILY_SUFFIX_OPTIONS.map((s) => (
                        <option key={s} value={s}>
                          {s || "—"}
                        </option>
                      ))}
                    </select>
                  </td>
                  <td className="p-2">
                    <select
                      aria-label="Language"
                      value={r.language ?? ""}
                      onChange={(e) => update(r.id, { language: (e.target.value || null) as Lang | null })}
                      onBlur={blurSave}
                      onKeyDown={onKeyDown}
                      className={small}
                    >
                      <option value="">Group ({LANGUAGE_NAMES[group?.language ?? defaultLanguage].english})</option>
                      {LANGS.map((l) => (
                        <option key={l} value={l}>
                          {LANGUAGE_NAMES[l].english}
                        </option>
                      ))}
                    </select>
                  </td>
                  <td className="min-w-56 p-2">
                    <p className="font-medium text-maroon" lang={lang}>
                      {formalLineFor(r, group, lang) || <span className="text-alert">No name</span>}
                    </p>
                    <p className="text-xs text-muted" lang={lang}>
                      Message: “{greetingFor(r, group, lang) || "…"}”
                    </p>
                    {lang !== "en" ? (
                      <div className="mt-2 flex flex-col gap-1">
                        <input
                          aria-label="Name line in Hindi or Gujarati script"
                          lang={lang}
                          placeholder={lang === "gu" ? "શ્રી રાજેશભાઈ પટેલ અને પરિવાર" : "श्री राजेशभाई पटेल एवं परिवार"}
                          value={r.nativeLine ?? ""}
                          onChange={(e) => update(r.id, { nativeLine: e.target.value || null })}
                          onBlur={blurSave}
                          onKeyDown={onKeyDown}
                          className={small}
                        />
                        <input
                          aria-label="Greeting in Hindi or Gujarati script"
                          lang={lang}
                          placeholder={lang === "gu" ? "રાજેશભાઈ" : "राजेशभाई"}
                          value={r.nativeGreeting ?? ""}
                          onChange={(e) => update(r.id, { nativeGreeting: e.target.value || null })}
                          onBlur={blurSave}
                          onKeyDown={onKeyDown}
                          className={small}
                        />
                      </div>
                    ) : null}
                    <details className="mt-1">
                      <summary className="cursor-pointer text-xs text-maroon">Write it differently</summary>
                      <div className="mt-1 flex flex-col gap-1">
                        <input
                          aria-label="Custom name line"
                          placeholder="Custom line for the card"
                          value={r.overrideLine ?? ""}
                          onChange={(e) => update(r.id, { overrideLine: e.target.value || null })}
                          onBlur={blurSave}
                          onKeyDown={onKeyDown}
                          className={small}
                        />
                        <input
                          aria-label="Custom greeting"
                          placeholder="Custom greeting for the message"
                          value={r.greetingOverride ?? ""}
                          onChange={(e) => update(r.id, { greetingOverride: e.target.value || null })}
                          onBlur={blurSave}
                          onKeyDown={onKeyDown}
                          className={small}
                        />
                      </div>
                    </details>
                    {errors[r.id] ? <p className="mt-1 text-xs text-alert">{errors[r.id]}</p> : null}
                  </td>
                  <td className="p-2">
                    {approved ? (
                      <Badge tone="good">Approved</Badge>
                    ) : (
                      <Button variant="secondary" onClick={() => persist(r, true, true)} disabled={pending}>
                        Approve
                      </Button>
                    )}
                  </td>
                </tr>
              );
            })}
            {visible.length === 0 ? (
              <tr>
                <td colSpan={10} className="p-6 text-center text-muted">
                  {filter === "review" ? "All names are approved." : "Nothing to show."}
                </td>
              </tr>
            ) : null}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function BulkBar({
  count,
  groups,
  pending,
  onApply,
  onMerge,
  onClear,
}: {
  count: number;
  groups: Group[];
  pending: boolean;
  onApply: (patch: BulkPatch) => void;
  onMerge: () => void;
  onClear: () => void;
}) {
  const choose = (label: string, options: { value: string; label: string }[], apply: (v: string) => void) => (
    <select
      aria-label={label}
      value=""
      disabled={pending}
      onChange={(e) => {
        if (e.target.value !== "") apply(e.target.value === "__none" ? "" : e.target.value);
      }}
      className={`${small} w-auto`}
    >
      <option value="">{label}…</option>
      {options.map((o) => (
        <option key={o.value || "__none"} value={o.value || "__none"}>
          {o.label}
        </option>
      ))}
    </select>
  );
  return (
    <div className="sticky top-0 z-10 flex flex-wrap items-center gap-2 rounded-xl border border-maroon/30 bg-maroon-soft p-3 text-sm">
      <span className="font-medium">{count} selected</span>
      {choose(
        "Set Shri / Smt.",
        SALUTATION_OPTIONS.map((s) => ({ value: s, label: s || "None" })),
        (v) => onApply({ salutation: v }),
      )}
      {choose(
        "Set bhai / ben",
        HONORIFIC_OPTIONS.map((s) => ({ value: s, label: s || "None" })),
        (v) => onApply({ honorific: v }),
      )}
      {choose(
        "Set family",
        FAMILY_SUFFIX_OPTIONS.map((s) => ({ value: s, label: s || "None" })),
        (v) => onApply({ familySuffix: v }),
      )}
      {choose(
        "Set language",
        [{ value: "", label: "Use group's language" }, ...LANGS.map((l) => ({ value: l, label: LANGUAGE_NAMES[l].english }))],
        (v) => onApply({ language: (v || null) as Lang | null }),
      )}
      {choose(
        "Move to group",
        [{ value: "", label: "No group" }, ...groups.map((g) => ({ value: g.id, label: g.name }))],
        (v) => onApply({ groupId: v || null }),
      )}
      <Button variant="secondary" disabled={pending} onClick={() => onApply({ approve: true })}>
        Approve
      </Button>
      {count > 1 ? (
        <Button
          variant="secondary"
          disabled={pending}
          onClick={() => {
            if (confirm(`Merge ${count} guests into one household? The first one's name is kept.`)) onMerge();
          }}
        >
          Merge into one household
        </Button>
      ) : null}
      <Button variant="ghost" onClick={onClear}>
        Clear
      </Button>
    </div>
  );
}
