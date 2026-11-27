"use client";

import { useState, useTransition } from "react";
import type { CardSlot } from "@/db/schema";
import { Button } from "@/components/ui";
import { CARD_FONTS } from "@/lib/card-fonts";
import { canvasToBlob, drawCard, drawLinkPreview, loadImage } from "@/lib/card-render";
import { slotTexts } from "@/lib/card-text";
import type { Lang } from "@/lib/langs";

export type CardJob = {
  householdId: string;
  formalLine: string;
  functionNames: string[];
  lang: Lang;
  cardHash: string | null;
};

type TemplateInfo = { imageUrl: string; width: number; height: number; slots: CardSlot[]; version: string };

async function sha256(text: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export function Approver({
  template,
  jobs,
  disabledReason,
  saveCards,
  approve,
}: {
  template: TemplateInfo | null;
  jobs: CardJob[];
  disabledReason: string | null;
  saveCards: (householdId: string, hash: string, formData: FormData) => Promise<{ error?: string }>;
  approve: () => Promise<{ error?: string; added?: number; updated?: number }>;
}) {
  const [progress, setProgress] = useState<{ done: number; total: number } | null>(null);
  const [message, setMessage] = useState<{ tone: "good" | "bad"; text: string } | null>(null);
  const [pending, startTransition] = useTransition();

  async function prepareCards(): Promise<string | null> {
    if (!template) return null;
    const img = await loadImage(template.imageUrl);
    const card = { source: img, width: template.width, height: template.height };
    const canvas = document.createElement("canvas");
    const preview = document.createElement("canvas");
    let done = 0;
    setProgress({ done, total: jobs.length });
    const failures: string[] = [];
    for (const job of jobs) {
      const hash = await sha256(
        JSON.stringify([template.version, template.imageUrl, template.slots, job.formalLine, job.functionNames, job.lang]),
      );
      if (hash !== job.cardHash) {
        const overflow = await drawCard(canvas, card, template.slots, slotTexts(template.slots, job));
        if (overflow.length) failures.push(job.formalLine);
        drawLinkPreview(preview, canvas);
        const fd = new FormData();
        fd.set("card", new File([await canvasToBlob(canvas, 0.86)], "card.jpg", { type: "image/jpeg" }));
        fd.set("preview", new File([await canvasToBlob(preview, 0.8)], "preview.jpg", { type: "image/jpeg" }));
        const r = await saveCards(job.householdId, hash, fd);
        if (r.error) return r.error;
      }
      done++;
      setProgress({ done, total: jobs.length });
    }
    if (failures.length) {
      return `These names don't fit the card: ${failures.slice(0, 3).join("; ")}. Shorten them in Names or enlarge the name box.`;
    }
    return null;
  }

  function run() {
    setMessage(null);
    startTransition(async () => {
      try {
        const error = await prepareCards();
        if (error) {
          setMessage({ tone: "bad", text: error });
          return;
        }
        const r = await approve();
        if (r.error) setMessage({ tone: "bad", text: r.error });
        else
          setMessage({
            tone: "good",
            text: `Approved. ${r.added ?? 0} added to the send queue${r.updated ? `, ${r.updated} updated` : ""}.`,
          });
      } catch {
        setMessage({ tone: "bad", text: "Something went wrong while preparing cards. Try again." });
      } finally {
        setProgress(null);
      }
    });
  }

  return (
    <div className="flex flex-col gap-3">
      <div aria-hidden className="pointer-events-none fixed -left-[9999px] top-0 opacity-0">
        {CARD_FONTS.map((f) => (
          <span key={f.key} className={f.className}>
            Aa अआ અઆ
          </span>
        ))}
      </div>
      <div className="flex flex-wrap items-center gap-3">
        <Button onClick={run} disabled={pending || !!disabledReason || jobs.length === 0}>
          {pending ? "Preparing…" : `Prepare ${jobs.length} cards and approve`}
        </Button>
        {disabledReason ? <span className="text-sm text-alert">{disabledReason}</span> : null}
      </div>
      {progress ? (
        <div className="flex flex-col gap-1">
          <div className="h-2 overflow-hidden rounded-full bg-line">
            <div
              className="h-full bg-maroon transition-all"
              style={{ width: `${(progress.done / Math.max(1, progress.total)) * 100}%` }}
            />
          </div>
          <p className="text-xs text-muted">
            Card {progress.done} of {progress.total}
          </p>
        </div>
      ) : null}
      {message ? (
        <p
          className={`rounded-lg px-3 py-2 text-sm ${
            message.tone === "good" ? "bg-leaf-soft text-leaf" : "bg-alert-soft text-alert"
          }`}
        >
          {message.text}
        </p>
      ) : null}
    </div>
  );
}
