"use client";

import { useRef, useState } from "react";
import { Button, Field, inputClass } from "@/components/ui";
import { useFormAction } from "@/components/use-form-action";
import { FUNCTION_PRESETS } from "@/lib/i18n";
import type { FormState } from "./actions";
import type { FunctionRow } from "./types";

export function FunctionForm({
  fn,
  action,
  onDone,
}: {
  fn?: FunctionRow;
  action: (prev: FormState, formData: FormData) => Promise<FormState>;
  onDone?: () => void;
}) {
  const [names, setNames] = useState({
    name: fn?.name ?? "",
    hi: fn?.localizedNames.hi ?? "",
    gu: fn?.localizedNames.gu ?? "",
  });
  const formRef = useRef<HTMLFormElement>(null);
  const [state, onSubmit, pending] = useFormAction(async (prev: FormState, formData: FormData) => {
    const result = await action(prev, formData);
    if (result?.ok) {
      if (!fn) {
        formRef.current?.reset();
        setNames({ name: "", hi: "", gu: "" });
      }
      onDone?.();
    }
    return result;
  });

  return (
    <form ref={formRef} onSubmit={onSubmit} className="grid gap-3 sm:grid-cols-3">
      {fn ? <input type="hidden" name="functionId" value={fn.id} /> : null}
      {!fn ? (
        <div className="flex flex-wrap gap-2 sm:col-span-3">
          <span className="self-center text-xs text-muted">Quick pick:</span>
          {FUNCTION_PRESETS.map((p) => (
            <button
              key={p.name}
              type="button"
              onClick={() => setNames({ name: p.name, hi: p.hi, gu: p.gu })}
              className="rounded-full border border-line px-3 py-1 text-xs hover:border-maroon hover:text-maroon"
            >
              {p.name}
            </button>
          ))}
        </div>
      ) : null}
      <Field label="Name">
        <input
          name="name"
          required
          value={names.name}
          onChange={(e) => setNames({ ...names, name: e.target.value })}
          className={inputClass}
        />
      </Field>
      <Field label="Name in Hindi">
        <input
          name="nameHi"
          lang="hi"
          value={names.hi}
          onChange={(e) => setNames({ ...names, hi: e.target.value })}
          className={inputClass}
        />
      </Field>
      <Field label="Name in Gujarati">
        <input
          name="nameGu"
          lang="gu"
          value={names.gu}
          onChange={(e) => setNames({ ...names, gu: e.target.value })}
          className={inputClass}
        />
      </Field>
      <Field label="Date">
        <input type="date" name="date" required defaultValue={fn?.date ?? ""} className={inputClass} />
      </Field>
      <Field label="Starts">
        <input type="time" name="startTime" defaultValue={fn?.startTime ?? ""} className={inputClass} />
      </Field>
      <Field label="Ends">
        <input type="time" name="endTime" defaultValue={fn?.endTime ?? ""} className={inputClass} />
      </Field>
      <Field label="Venue">
        <input name="venueName" defaultValue={fn?.venueName ?? ""} className={inputClass} />
      </Field>
      <Field label="Address">
        <input name="address" defaultValue={fn?.address ?? ""} className={inputClass} />
      </Field>
      <Field label="Google Maps link">
        <input
          name="mapUrl"
          type="url"
          placeholder="https://maps.app.goo.gl/…"
          defaultValue={fn?.mapUrl ?? ""}
          className={inputClass}
        />
      </Field>
      <Field label="Dress code">
        <input name="dressCode" defaultValue={fn?.dressCode ?? ""} className={inputClass} />
      </Field>
      <div className="flex items-end gap-3 sm:col-span-2">
        <Button type="submit" disabled={pending}>
          {pending ? "Saving…" : fn ? "Save function" : "Add function"}
        </Button>
        {state?.error ? <span className="text-sm text-alert">{state.error}</span> : null}
      </div>
    </form>
  );
}
