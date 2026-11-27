"use client";

import { useMemo, useState, useTransition } from "react";
import Papa from "papaparse";
import writeXlsxFile from "write-excel-file/browser";
import { Button, Card, inputClass } from "@/components/ui";

type Response = "yes" | "no" | "maybe";
type Answer = { response: Response; adults: number; children: number; source: "page" | "host" };

export type RsvpRow = {
  id: string;
  label: string;
  masked: string;
  group: string;
  invited: string[];
  answers: Record<string, Answer>;
  note: string;
};

const RESPONSE_LABEL: Record<Response, string> = { yes: "Coming", no: "Not coming", maybe: "Maybe" };

export function RsvpTable({
  rows,
  functions,
  record,
  fileName,
}: {
  rows: RsvpRow[];
  functions: { id: string; name: string }[];
  record: (
    householdId: string,
    functionId: string,
    response: Response | "none",
    adults: number,
    children: number,
  ) => Promise<void>;
  fileName: string;
}) {
  const [fnFilter, setFnFilter] = useState<string>("");
  const [respFilter, setRespFilter] = useState<Response | "none" | "">("");
  const [, startTransition] = useTransition();

  const summary = functions.map((f) => {
    const invited = rows.filter((r) => r.invited.includes(f.id));
    const answers = invited.map((r) => r.answers[f.id]).filter(Boolean);
    const sum = (resp: Response, key: "adults" | "children") =>
      answers.filter((a) => a.response === resp).reduce((n, a) => n + a[key], 0);
    return {
      ...f,
      invited: invited.length,
      yes: answers.filter((a) => a.response === "yes").length,
      no: answers.filter((a) => a.response === "no").length,
      maybe: answers.filter((a) => a.response === "maybe").length,
      none: invited.length - answers.length,
      adults: sum("yes", "adults"),
      children: sum("yes", "children"),
      maybeHeads: sum("maybe", "adults") + sum("maybe", "children"),
    };
  });

  const visible = useMemo(
    () =>
      rows.filter((r) => {
        const fns = fnFilter ? [fnFilter] : r.invited;
        if (fnFilter && !r.invited.includes(fnFilter)) return false;
        if (!respFilter) return true;
        return fns.some((f) => (respFilter === "none" ? !r.answers[f] : r.answers[f]?.response === respFilter));
      }),
    [rows, fnFilter, respFilter],
  );

  function table(): (string | number)[][] {
    const header = ["Household", "Phone", "Group"];
    for (const f of functions) header.push(`${f.name}: reply`, `${f.name}: adults`, `${f.name}: children`);
    header.push("Note");
    const body = rows.map((r) => {
      const line: (string | number)[] = [r.label, r.masked, r.group];
      for (const f of functions) {
        if (!r.invited.includes(f.id)) line.push("Not invited", "", "");
        else {
          const a = r.answers[f.id];
          line.push(a ? RESPONSE_LABEL[a.response] : "No reply", a?.adults ?? "", a?.children ?? "");
        }
      }
      line.push(r.note);
      return line;
    });
    return [header, ...body];
  }

  function download(blob: Blob, name: string) {
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = name;
    a.click();
    URL.revokeObjectURL(url);
  }

  const safeName = fileName.replace(/[^\p{L}\p{N}]+/gu, "-").replace(/^-|-$/g, "") || "rsvps";

  return (
    <div className="flex flex-col gap-6">
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        {summary.map((s) => (
          <Card key={s.id}>
            <p className="font-semibold">{s.name}</p>
            <p className="mt-2 text-3xl font-semibold text-leaf">
              {s.adults + s.children}
              <span className="ml-1 text-sm font-normal text-muted">
                people coming ({s.adults} adults, {s.children} children)
              </span>
            </p>
            <p className="mt-1 text-sm text-muted">
              {s.yes} coming · {s.maybe} maybe ({s.maybeHeads} people) · {s.no} not coming · {s.none} no reply, of{" "}
              {s.invited} households
            </p>
          </Card>
        ))}
      </div>

      <Card>
        <div className="mb-3 flex flex-wrap items-center gap-2">
          <select
            aria-label="Function"
            value={fnFilter}
            onChange={(e) => setFnFilter(e.target.value)}
            className={`${inputClass} max-w-56`}
          >
            <option value="">All functions</option>
            {functions.map((f) => (
              <option key={f.id} value={f.id}>
                {f.name}
              </option>
            ))}
          </select>
          <select
            aria-label="Reply"
            value={respFilter}
            onChange={(e) => setRespFilter(e.target.value as Response | "none" | "")}
            className={`${inputClass} max-w-48`}
          >
            <option value="">Any reply</option>
            <option value="yes">Coming</option>
            <option value="maybe">Maybe</option>
            <option value="no">Not coming</option>
            <option value="none">No reply yet</option>
          </select>
          <div className="ml-auto flex gap-2">
            <Button
              variant="secondary"
              onClick={() =>
                download(new Blob(["﻿" + Papa.unparse(table())], { type: "text/csv;charset=utf-8" }), `${safeName}-rsvps.csv`)
              }
            >
              Download CSV
            </Button>
            <Button
              variant="secondary"
              onClick={async () => {
                const data = table().map((row, i) =>
                  row.map((value) => (i === 0 ? { value: String(value), fontWeight: "bold" as const } : value === "" ? null : value)),
                );
                await writeXlsxFile(data).toFile(`${safeName}-rsvps.xlsx`);
              }}
            >
              Download Excel
            </Button>
          </div>
        </div>
        <div className="overflow-x-auto rounded-lg border border-line">
          <table className="w-full min-w-[640px] text-sm">
            <thead className="bg-paper text-left text-xs text-muted">
              <tr>
                <th className="p-2">Household</th>
                {functions
                  .filter((f) => !fnFilter || f.id === fnFilter)
                  .map((f) => (
                    <th key={f.id} className="p-2">
                      {f.name}
                    </th>
                  ))}
                <th className="p-2">Note</th>
              </tr>
            </thead>
            <tbody>
              {visible.map((r) => (
                <tr key={r.id} className="border-t border-line align-top">
                  <td className="p-2">
                    <p className="font-medium">{r.label}</p>
                    <p className="text-xs text-muted">
                      {r.masked}
                      {r.group ? ` · ${r.group}` : ""}
                    </p>
                  </td>
                  {functions
                    .filter((f) => !fnFilter || f.id === fnFilter)
                    .map((f) => (
                      <td key={f.id} className="p-2">
                        {r.invited.includes(f.id) ? (
                          <ReplyCell
                            answer={r.answers[f.id]}
                            onSave={(resp, adults, children) =>
                              startTransition(() => record(r.id, f.id, resp, adults, children))
                            }
                          />
                        ) : (
                          <span className="text-xs text-muted">Not invited</span>
                        )}
                      </td>
                    ))}
                  <td className="max-w-56 p-2 text-xs text-muted">{r.note}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>
    </div>
  );
}

function ReplyCell({
  answer,
  onSave,
}: {
  answer?: Answer;
  onSave: (response: Response | "none", adults: number, children: number) => void;
}) {
  const [adults, setAdults] = useState(answer?.adults ?? 2);
  const [children, setChildren] = useState(answer?.children ?? 0);
  const response = answer?.response ?? "none";
  const tone =
    response === "yes" ? "text-leaf" : response === "no" ? "text-alert" : response === "maybe" ? "text-[#8a5a12]" : "text-muted";
  return (
    <div className="flex flex-col gap-1">
      <select
        aria-label="Reply"
        value={response}
        onChange={(e) => onSave(e.target.value as Response | "none", adults, children)}
        className={`${inputClass} min-h-8 px-2 py-1 text-xs ${tone}`}
      >
        <option value="none">No reply</option>
        <option value="yes">Coming</option>
        <option value="maybe">Maybe</option>
        <option value="no">Not coming</option>
      </select>
      {response === "yes" || response === "maybe" ? (
        <div className="flex items-center gap-1 text-xs text-muted">
          <input
            aria-label="Adults"
            type="number"
            min={0}
            max={50}
            value={adults}
            onChange={(e) => setAdults(Number(e.target.value))}
            onBlur={() => onSave(response, adults, children)}
            className="w-12 rounded border border-line px-1"
          />
          adults
          <input
            aria-label="Children"
            type="number"
            min={0}
            max={50}
            value={children}
            onChange={(e) => setChildren(Number(e.target.value))}
            onBlur={() => onSave(response, adults, children)}
            className="w-12 rounded border border-line px-1"
          />
          kids
        </div>
      ) : null}
      {answer?.source === "host" ? <span className="text-[10px] text-muted">recorded by you</span> : null}
    </div>
  );
}
