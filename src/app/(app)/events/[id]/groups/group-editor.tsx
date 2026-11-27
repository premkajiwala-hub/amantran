"use client";

import { useState, useTransition } from "react";
import type { Lang, NameStyle } from "@/db/schema";
import { Badge, Button, Card, Field, inputClass } from "@/components/ui";
import { LANGS } from "@/lib/langs";
import { languageLabel, LANGUAGE_NAMES } from "@/lib/i18n";
import { buildFormalLine, buildGreetingName } from "@/lib/names";
import type { GroupInputValue } from "./actions";

export type GroupData = {
  id: string | null;
  name: string;
  nameStyle: NameStyle;
  customPattern: string | null;
  language: Lang | null;
  sendPriority: number;
  defaultFunctionIds: string[];
  members: number;
};

const SAMPLE = {
  salutation: "Shri",
  firstName: "Rajesh",
  honorific: "bhai",
  lastName: "Patel",
  familySuffix: "& Family",
};

export function GroupEditor({
  group,
  functions,
  eventLanguage,
  save,
  remove,
  onDone,
}: {
  group: GroupData;
  functions: { id: string; name: string }[];
  eventLanguage: Lang;
  save: (groupId: string | null, input: GroupInputValue) => Promise<{ error?: string }>;
  remove?: (groupId: string) => Promise<void>;
  onDone?: () => void;
}) {
  const [g, setG] = useState(group);
  const [applyToGuests, setApply] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const [pending, startTransition] = useTransition();
  const dirty = JSON.stringify(g) !== JSON.stringify(group);

  function submit() {
    startTransition(async () => {
      const result = await save(g.id, {
        name: g.name,
        nameStyle: g.nameStyle,
        customPattern: g.customPattern,
        language: g.language,
        sendPriority: g.sendPriority,
        defaultFunctionIds: g.defaultFunctionIds,
        applyToGuests,
      });
      setError(result.error ?? null);
      setSaved(!result.error);
      if (!result.error) onDone?.();
    });
  }

  return (
    <Card className="flex flex-col gap-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <input
          aria-label="Group name"
          value={g.name}
          onChange={(e) => setG({ ...g, name: e.target.value })}
          className={`${inputClass} max-w-56 font-semibold`}
        />
        {g.id ? <Badge>{g.members} households</Badge> : null}
      </div>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="How names are written">
          <select
            value={g.nameStyle}
            onChange={(e) => setG({ ...g, nameStyle: e.target.value as NameStyle })}
            className={inputClass}
          >
            <option value="formal">Formal: {buildFormalLine(SAMPLE, "formal")}</option>
            <option value="friendly">Friendly: {buildFormalLine(SAMPLE, "friendly")}</option>
            <option value="custom">Custom pattern</option>
          </select>
        </Field>
        <Field label="Invitation language">
          <select
            value={g.language ?? ""}
            onChange={(e) => setG({ ...g, language: (e.target.value || null) as Lang | null })}
            className={inputClass}
          >
            <option value="">Event default ({LANGUAGE_NAMES[eventLanguage].english})</option>
            {LANGS.map((l) => (
              <option key={l} value={l}>
                {languageLabel(l)}
              </option>
            ))}
          </select>
        </Field>
        {g.nameStyle === "custom" ? (
          <Field
            label="Custom pattern"
            hint="Use {salutation} {first} {honorific} {last} {family}"
          >
            <input
              value={g.customPattern ?? ""}
              onChange={(e) => setG({ ...g, customPattern: e.target.value })}
              placeholder="{first}{honorific} {last} Parivar"
              className={inputClass}
            />
          </Field>
        ) : null}
        <Field label="Send order" hint="Lower numbers are sent first in the Guided queue.">
          <input
            type="number"
            min={0}
            max={1000}
            value={g.sendPriority}
            onChange={(e) => setG({ ...g, sendPriority: Number(e.target.value) })}
            className={inputClass}
          />
        </Field>
      </div>
      <p className="text-xs text-muted">
        Example: card says “{buildFormalLine(SAMPLE, g.nameStyle, g.customPattern)}”, message says “
        {buildGreetingName(SAMPLE, g.nameStyle)}”.
      </p>
      {functions.length ? (
        <fieldset>
          <legend className="mb-1 text-sm font-medium">Invited to</legend>
          <div className="flex flex-wrap gap-2">
            {functions.map((f) => {
              const on = g.defaultFunctionIds.includes(f.id);
              return (
                <label
                  key={f.id}
                  className={`flex cursor-pointer items-center gap-2 rounded-full border px-3 py-1 text-sm ${
                    on ? "border-maroon bg-maroon-soft text-maroon" : "border-line text-muted"
                  }`}
                >
                  <input
                    type="checkbox"
                    checked={on}
                    onChange={(e) =>
                      setG({
                        ...g,
                        defaultFunctionIds: e.target.checked
                          ? [...g.defaultFunctionIds, f.id]
                          : g.defaultFunctionIds.filter((x) => x !== f.id),
                      })
                    }
                  />
                  {f.name}
                </label>
              );
            })}
          </div>
        </fieldset>
      ) : null}
      <div className="flex flex-wrap items-center gap-3">
        <Button onClick={submit} disabled={pending || (!dirty && !!g.id)}>
          {pending ? "Saving…" : g.id ? "Save group" : "Add group"}
        </Button>
        {g.id ? (
          <label className="flex items-center gap-2 text-sm text-muted">
            <input type="checkbox" checked={applyToGuests} onChange={(e) => setApply(e.target.checked)} />
            Also update “Invited to” for guests already in this group
          </label>
        ) : null}
        {g.id && remove ? (
          <Button
            variant="ghost"
            className="ml-auto"
            onClick={() => {
              if (confirm(`Delete the group ${g.name}? Its guests stay, without a group.`)) {
                startTransition(() => remove(g.id!));
              }
            }}
          >
            Delete group
          </Button>
        ) : null}
        {error ? <span className="text-sm text-alert">{error}</span> : null}
        {saved && !dirty ? <span className="text-sm text-leaf">Saved</span> : null}
      </div>
    </Card>
  );
}
