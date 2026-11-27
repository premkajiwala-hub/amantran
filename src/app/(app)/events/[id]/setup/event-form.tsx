"use client";

import { Button, Field, inputClass } from "@/components/ui";
import { useFormAction } from "@/components/use-form-action";
import { LANGS, type EventRow } from "./types";
import { languageLabel } from "@/lib/i18n";
import type { FormState } from "./actions";

export function EventForm({
  event,
  action,
}: {
  event: EventRow;
  action: (prev: FormState, formData: FormData) => Promise<FormState>;
}) {
  const [state, onSubmit, pending] = useFormAction(action);
  return (
    <form onSubmit={onSubmit} className="grid gap-4 sm:grid-cols-2">
      <Field label="Couple's names (English)">
        <input name="coupleNames" defaultValue={event.coupleNames} required className={inputClass} />
      </Field>
      <Field label="Main language" hint="Used for guests unless their group or household says otherwise.">
        <select name="defaultLanguage" defaultValue={event.defaultLanguage} className={inputClass}>
          {LANGS.map((l) => (
            <option key={l} value={l}>
              {languageLabel(l)}
            </option>
          ))}
        </select>
      </Field>
      <Field label="Couple's names in Hindi" hint="Optional, e.g. रीटा और पार्थ">
        <input
          name="coupleNamesHi"
          lang="hi"
          defaultValue={event.localized.hi?.coupleNames ?? ""}
          className={inputClass}
        />
      </Field>
      <Field label="Couple's names in Gujarati" hint="Optional, e.g. રીટા અને પાર્થ">
        <input
          name="coupleNamesGu"
          lang="gu"
          defaultValue={event.localized.gu?.coupleNames ?? ""}
          className={inputClass}
        />
      </Field>
      <Field label="Invited by (English)" hint="e.g. Shri Ramesh & Smt. Kokila Shah">
        <input name="hostLine" defaultValue={event.hostLine} className={inputClass} />
      </Field>
      <Field label="Invited by (Hindi)">
        <input
          name="hostLineHi"
          lang="hi"
          defaultValue={event.localized.hi?.hostLine ?? ""}
          className={inputClass}
        />
      </Field>
      <Field label="Invited by (Gujarati)">
        <input
          name="hostLineGu"
          lang="gu"
          defaultValue={event.localized.gu?.hostLine ?? ""}
          className={inputClass}
        />
      </Field>
      <Field label="RSVP by" hint="Optional. Guests can change answers until this date.">
        <input
          type="date"
          name="rsvpDeadline"
          defaultValue={event.rsvpDeadline ?? ""}
          className={inputClass}
        />
      </Field>
      <Field
        label="Host's WhatsApp number"
        hint="Optional. Shown on invitation pages as “Message the family”."
      >
        <input
          name="hostPhone"
          inputMode="tel"
          defaultValue={event.hostPhone ?? ""}
          className={inputClass}
        />
      </Field>
      <div className="flex items-center gap-3 sm:col-span-2">
        <Button type="submit" disabled={pending}>
          {pending ? "Saving…" : "Save details"}
        </Button>
        {state?.error ? <span className="text-sm text-alert">{state.error}</span> : null}
        {state?.ok ? <span className="text-sm text-leaf">Saved</span> : null}
      </div>
    </form>
  );
}
