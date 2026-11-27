"use client";

import { Button, Field, inputClass } from "@/components/ui";
import { useFormAction } from "@/components/use-form-action";
import { LANGS } from "@/lib/langs";
import { languageLabel } from "@/lib/i18n";
import { createEvent } from "./actions";

export function NewEventForm() {
  const [state, onSubmit, pending] = useFormAction(createEvent);
  return (
    <form onSubmit={onSubmit} className="flex flex-col gap-4">
      <Field label="Couple's names" hint="As they should appear on invitations, e.g. Rita & Parth">
        <input name="coupleNames" required maxLength={120} className={inputClass} />
      </Field>
      <Field label="Main language for invitations" hint="You can change it per group or guest later.">
        <select name="defaultLanguage" defaultValue="en" className={inputClass}>
          {LANGS.map((l) => (
            <option key={l} value={l}>
              {languageLabel(l)}
            </option>
          ))}
        </select>
      </Field>
      {state?.error ? <p className="text-sm text-alert">{state.error}</p> : null}
      <Button type="submit" disabled={pending}>
        {pending ? "Creating…" : "Create wedding"}
      </Button>
    </form>
  );
}
