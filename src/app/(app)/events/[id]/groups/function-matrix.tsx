"use client";

import { useMemo, useState, useTransition } from "react";
import { inputClass } from "@/components/ui";

export type MatrixRow = { id: string; label: string; groupId: string | null; invited: string[] };

export function FunctionMatrix({
  rows: initial,
  functions,
  groups,
  setInvitations,
}: {
  rows: MatrixRow[];
  functions: { id: string; name: string }[];
  groups: { id: string; name: string }[];
  setInvitations: (householdIds: string[], functionId: string, invited: boolean) => Promise<void>;
}) {
  const [rows, setRows] = useState(initial);
  const [syncedFrom, setSyncedFrom] = useState(initial);
  if (syncedFrom !== initial) {
    setSyncedFrom(initial);
    setRows(initial);
  }
  const [groupFilter, setGroupFilter] = useState("");
  const [, startTransition] = useTransition();

  const visible = useMemo(
    () =>
      rows.filter((r) =>
        groupFilter === "" ? true : groupFilter === "__none" ? !r.groupId : r.groupId === groupFilter,
      ),
    [rows, groupFilter],
  );

  function toggle(ids: string[], functionId: string, invited: boolean) {
    const set = new Set(ids);
    setRows((rs) =>
      rs.map((r) =>
        set.has(r.id)
          ? {
              ...r,
              invited: invited
                ? [...new Set([...r.invited, functionId])]
                : r.invited.filter((f) => f !== functionId),
            }
          : r,
      ),
    );
    startTransition(() => setInvitations(ids, functionId, invited));
  }

  if (functions.length === 0) {
    return <p className="text-sm text-muted">Add functions in step 1 first.</p>;
  }

  return (
    <div className="flex flex-col gap-3">
      <select
        aria-label="Show group"
        value={groupFilter}
        onChange={(e) => setGroupFilter(e.target.value)}
        className={`${inputClass} max-w-64`}
      >
        <option value="">All groups</option>
        {groups.map((g) => (
          <option key={g.id} value={g.id}>
            {g.name}
          </option>
        ))}
        <option value="__none">No group</option>
      </select>
      <div className="max-h-[32rem] overflow-auto rounded-xl border border-line bg-card">
        <table className="w-full text-sm">
          <thead className="sticky top-0 bg-paper text-xs text-muted">
            <tr>
              <th className="p-2 text-left">Household</th>
              {functions.map((f) => {
                const all = visible.length > 0 && visible.every((r) => r.invited.includes(f.id));
                return (
                  <th key={f.id} className="p-2 text-center">
                    <div>{f.name}</div>
                    <label className="mt-1 inline-flex items-center gap-1 font-normal">
                      <input
                        type="checkbox"
                        checked={all}
                        onChange={(e) =>
                          toggle(
                            visible.map((r) => r.id),
                            f.id,
                            e.target.checked,
                          )
                        }
                      />
                      all shown
                    </label>
                  </th>
                );
              })}
            </tr>
          </thead>
          <tbody>
            {visible.map((r) => (
              <tr key={r.id} className="border-t border-line">
                <td className="p-2">{r.label}</td>
                {functions.map((f) => (
                  <td key={f.id} className="p-2 text-center">
                    <input
                      type="checkbox"
                      aria-label={`${r.label}: ${f.name}`}
                      checked={r.invited.includes(f.id)}
                      onChange={(e) => toggle([r.id], f.id, e.target.checked)}
                    />
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
