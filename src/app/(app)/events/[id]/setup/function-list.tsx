"use client";

import { useState, useTransition } from "react";
import { Button } from "@/components/ui";
import { formatDate, formatTime } from "@/lib/i18n";
import type { FormState } from "./actions";
import { FunctionForm } from "./function-form";
import type { FunctionRow } from "./types";

export function FunctionList({
  functions,
  save,
  remove,
}: {
  functions: FunctionRow[];
  save: (prev: FormState, formData: FormData) => Promise<FormState>;
  remove: (functionId: string) => Promise<void>;
}) {
  const [editing, setEditing] = useState<string | null>(null);
  const [pending, startTransition] = useTransition();

  if (functions.length === 0) {
    return <p className="text-sm text-muted">No functions yet. Add the first one below.</p>;
  }

  return (
    <ul className="divide-y divide-line">
      {functions.map((f) => (
        <li key={f.id} className="py-3">
          {editing === f.id ? (
            <FunctionForm fn={f} action={save} onDone={() => setEditing(null)} />
          ) : (
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <p className="font-medium">
                  {f.name}
                  {f.localizedNames.gu ? (
                    <span className="ml-2 text-sm text-muted" lang="gu">
                      {f.localizedNames.gu}
                    </span>
                  ) : null}
                  {f.localizedNames.hi ? (
                    <span className="ml-2 text-sm text-muted" lang="hi">
                      {f.localizedNames.hi}
                    </span>
                  ) : null}
                </p>
                <p className="text-sm text-muted">
                  {formatDate(f.date, "en")}
                  {f.startTime ? ` · ${formatTime(f.startTime, "en")}` : ""}
                  {f.venueName ? ` · ${f.venueName}` : ""}
                </p>
              </div>
              <div className="flex gap-2">
                <Button variant="secondary" onClick={() => setEditing(f.id)}>
                  Edit
                </Button>
                <Button
                  variant="danger"
                  disabled={pending}
                  onClick={() => {
                    if (confirm(`Delete ${f.name}? Guests' RSVPs for it are deleted too.`)) {
                      startTransition(() => remove(f.id));
                    }
                  }}
                >
                  Delete
                </Button>
              </div>
            </div>
          )}
        </li>
      ))}
    </ul>
  );
}
