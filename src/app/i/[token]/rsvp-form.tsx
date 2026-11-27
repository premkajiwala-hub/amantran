"use client";

import { useState, useTransition } from "react";
import type { GuestStrings } from "@/lib/guest-i18n";

type Fn = { id: string; name: string };
type Answer = { response: "yes" | "no" | "maybe" | null; adults: number; children: number };

export function RsvpForm({
  functions,
  initial,
  initialNote,
  defaultAdults,
  t,
  lang,
  submit,
}: {
  functions: Fn[];
  initial: Record<string, Answer>;
  initialNote: string;
  defaultAdults: number;
  t: GuestStrings;
  lang: string;
  submit: (input: {
    answers: { functionId: string; response: "yes" | "no" | "maybe"; adults: number; children: number }[];
    note: string;
  }) => Promise<{ ok: boolean; error?: string }>;
}) {
  const [answers, setAnswers] = useState<Record<string, Answer>>(() =>
    Object.fromEntries(
      functions.map((f) => [f.id, initial[f.id] ?? { response: null, adults: defaultAdults, children: 0 }]),
    ),
  );
  const [note, setNote] = useState(initialNote);
  const [status, setStatus] = useState<"idle" | "saved" | "error" | "pick">("idle");
  const [pending, startTransition] = useTransition();

  const set = (id: string, patch: Partial<Answer>) => {
    setAnswers((a) => ({ ...a, [id]: { ...a[id], ...patch } }));
    setStatus("idle");
  };

  function send() {
    const list = functions.map((f) => ({ functionId: f.id, ...answers[f.id] }));
    if (list.some((a) => !a.response)) {
      setStatus("pick");
      return;
    }
    startTransition(async () => {
      const r = await submit({
        answers: list.map((a) => ({
          functionId: a.functionId,
          response: a.response!,
          adults: a.adults,
          children: a.children,
        })),
        note,
      });
      setStatus(r.ok ? "saved" : "error");
    });
  }

  const choices: { value: "yes" | "no" | "maybe"; label: string }[] = [
    { value: "yes", label: t.yes },
    { value: "no", label: t.no },
    { value: "maybe", label: t.maybe },
  ];

  return (
    <div lang={lang} className="flex flex-col gap-4">
      {functions.map((f) => {
        const a = answers[f.id];
        return (
          <fieldset key={f.id} className="rounded-xl border border-line bg-card p-4">
            <legend className="px-1 font-semibold">{f.name}</legend>
            <div className="mt-1 grid grid-cols-3 gap-2">
              {choices.map((c) => (
                <label
                  key={c.value}
                  className={`flex min-h-11 cursor-pointer items-center justify-center rounded-lg border px-2 text-center text-sm ${
                    a.response === c.value
                      ? "border-maroon bg-maroon text-white"
                      : "border-line bg-paper text-ink"
                  }`}
                >
                  <input
                    type="radio"
                    name={`r-${f.id}`}
                    value={c.value}
                    checked={a.response === c.value}
                    onChange={() => set(f.id, { response: c.value })}
                    className="sr-only"
                  />
                  {c.label}
                </label>
              ))}
            </div>
            {a.response === "yes" || a.response === "maybe" ? (
              <div className="mt-3 grid grid-cols-2 gap-3 text-sm">
                <Counter label={t.adults} value={a.adults} onChange={(v) => set(f.id, { adults: v })} />
                <Counter label={t.children} value={a.children} onChange={(v) => set(f.id, { children: v })} />
              </div>
            ) : null}
          </fieldset>
        );
      })}
      <label className="flex flex-col gap-1 text-sm">
        <span className="font-medium">{t.note}</span>
        <textarea
          value={note}
          onChange={(e) => setNote(e.target.value)}
          maxLength={500}
          rows={3}
          placeholder={t.notePlaceholder}
          className="rounded-lg border border-line bg-card px-3 py-2"
        />
      </label>
      <button
        onClick={send}
        disabled={pending}
        className="min-h-12 rounded-lg bg-maroon px-4 font-medium text-white disabled:opacity-60"
      >
        {pending ? t.sending : t.send}
      </button>
      {status === "saved" ? <p className="rounded-lg bg-leaf-soft p-3 text-sm text-leaf">{t.thanks}</p> : null}
      {status === "pick" ? <p className="text-sm text-alert">{t.pickAnswer}</p> : null}
      {status === "error" ? <p className="text-sm text-alert">{t.closed}</p> : null}
    </div>
  );
}

function Counter({ label, value, onChange }: { label: string; value: number; onChange: (v: number) => void }) {
  return (
    <div className="flex items-center justify-between gap-2 rounded-lg border border-line px-2 py-1">
      <span>{label}</span>
      <div className="flex items-center gap-2">
        <button
          type="button"
          aria-label={`${label} −`}
          onClick={() => onChange(Math.max(0, value - 1))}
          className="h-9 w-9 rounded-full border border-line text-lg"
        >
          −
        </button>
        <span className="w-5 text-center font-semibold">{value}</span>
        <button
          type="button"
          aria-label={`${label} +`}
          onClick={() => onChange(Math.min(50, value + 1))}
          className="h-9 w-9 rounded-full border border-line text-lg"
        >
          +
        </button>
      </div>
    </div>
  );
}
