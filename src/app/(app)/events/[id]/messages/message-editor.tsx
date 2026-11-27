"use client";

import { useRef, useState, useTransition } from "react";
import { Badge, Button, inputClass } from "@/components/ui";
import type { Lang } from "@/lib/langs";
import {
  MAX_ENCODED_LENGTH,
  PLACEHOLDERS,
  renderMessage,
  type MessageVars,
} from "@/lib/templates";

export type PreviewHousehold = { id: string; label: string; vars: MessageVars };

export function MessageEditor({
  title,
  lang,
  custom,
  fallback,
  previews,
  save,
  reset,
}: {
  title: string;
  lang: Lang;
  custom: string | null;
  fallback: string;
  previews: PreviewHousehold[];
  save: (body: string) => Promise<{ error?: string }>;
  reset?: () => Promise<void>;
}) {
  const [body, setBody] = useState(custom ?? fallback);
  const [previewId, setPreviewId] = useState(previews[0]?.id ?? "");
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const [pending, startTransition] = useTransition();
  const ref = useRef<HTMLTextAreaElement>(null);
  const dirty = body !== (custom ?? fallback);

  const sample: MessageVars =
    previews.find((p) => p.id === previewId)?.vars ??
    (Object.fromEntries(PLACEHOLDERS.map((p) => [p.key, p.example])) as MessageVars);
  const rendered = renderMessage(body, sample);
  const encodedLength = encodeURIComponent(rendered).length;

  function insert(key: string) {
    const el = ref.current;
    const token = `{${key}}`;
    if (!el) return setBody(body + token);
    const start = el.selectionStart;
    const end = el.selectionEnd;
    const next = body.slice(0, start) + token + body.slice(end);
    setBody(next);
    requestAnimationFrame(() => {
      el.focus();
      el.setSelectionRange(start + token.length, start + token.length);
    });
  }

  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <div className="flex flex-col gap-2">
        <div className="flex items-center justify-between gap-2">
          <h3 className="font-semibold">{title}</h3>
          {custom === null ? <Badge>Using the default</Badge> : <Badge tone="accent">Customized</Badge>}
        </div>
        <div className="flex flex-wrap gap-1">
          {PLACEHOLDERS.map((p) => (
            <button
              key={p.key}
              type="button"
              onClick={() => insert(p.key)}
              className="rounded-full border border-line px-2 py-0.5 text-xs text-muted hover:border-maroon hover:text-maroon"
              title={`Example: ${p.example}`}
            >
              + {p.label}
            </button>
          ))}
        </div>
        <textarea
          ref={ref}
          lang={lang}
          value={body}
          onChange={(e) => {
            setBody(e.target.value);
            setSaved(false);
          }}
          rows={11}
          className={`${inputClass} font-mono text-[13px] leading-relaxed`}
        />
        <div className="flex flex-wrap items-center gap-2">
          <Button
            disabled={!dirty || pending}
            onClick={() =>
              startTransition(async () => {
                const r = await save(body);
                setError(r.error ?? null);
                setSaved(!r.error);
              })
            }
          >
            {pending ? "Saving…" : "Save message"}
          </Button>
          {custom !== null && reset ? (
            <Button
              variant="ghost"
              disabled={pending}
              onClick={() =>
                startTransition(async () => {
                  await reset();
                  setBody(fallback);
                })
              }
            >
              Go back to default
            </Button>
          ) : null}
          {saved && !dirty ? <span className="text-sm text-leaf">Saved</span> : null}
          {error ? <span className="text-sm text-alert">{error}</span> : null}
        </div>
      </div>
      <div className="flex flex-col gap-2">
        <select
          aria-label="Preview for"
          value={previewId}
          onChange={(e) => setPreviewId(e.target.value)}
          className={inputClass}
        >
          {previews.length === 0 ? <option value="">Sample guest</option> : null}
          {previews.map((p) => (
            <option key={p.id} value={p.id}>
              {p.label}
            </option>
          ))}
        </select>
        <div className="rounded-xl bg-[#e5ddd5] p-4">
          <div
            lang={lang}
            className="ml-auto max-w-[85%] whitespace-pre-wrap rounded-lg rounded-tr-none bg-[#dcf8c6] px-3 py-2 text-sm text-[#111] shadow-sm"
          >
            {rendered}
          </div>
        </div>
        {encodedLength > MAX_ENCODED_LENGTH ? (
          <p className="text-xs text-alert">
            This message is long for a WhatsApp link. Shorten it so it opens reliably on every phone.
          </p>
        ) : null}
      </div>
    </div>
  );
}
