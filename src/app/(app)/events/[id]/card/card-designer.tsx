"use client";

import { useEffect, useRef, useState, useTransition } from "react";
import type { CardSlot } from "@/db/schema";
import { Badge, Button, Card, Field, inputClass } from "@/components/ui";
import { CARD_FONTS, DEFAULT_FONTS } from "@/lib/card-fonts";
import { drawCard, loadImage, prepareUpload } from "@/lib/card-render";
import { slotTexts, STRESS_SAMPLES, type CardHousehold } from "@/lib/card-text";
import { LANGS, type Lang } from "@/lib/langs";
import { LANGUAGE_NAMES } from "@/lib/i18n";
import { makeStarterCard, type StarterInput } from "@/lib/starter-card";

type Template = {
  imageUrl: string;
  width: number;
  height: number;
  slots: CardSlot[];
  stressChecked: boolean;
};
type Preview = CardHousehold & { id: string; label: string };
type UploadFn = (formData: FormData, slots?: CardSlot[]) => Promise<{ error?: string }>;

const SAMPLE: CardHousehold = {
  formalLine: "Shri Rajeshbhai Patel & Family",
  functionNames: ["Mehendi", "Wedding"],
  lang: "en",
};

export function CardDesigner(props: {
  template: Template | null;
  previews: Preview[];
  longest: Preview | null;
  starter: Omit<StarterInput, "palette">;
  upload: UploadFn;
  save: (slots: CardSlot[]) => Promise<{ error?: string }>;
  markChecked: () => Promise<void>;
}) {
  return (
    <div className="flex flex-col gap-6">
      {/* Loads every card font so the canvas can draw with it. */}
      <div aria-hidden className="pointer-events-none fixed -left-[9999px] top-0 opacity-0">
        {CARD_FONTS.map((f) => (
          <span key={f.key} className={f.className}>
            Aa अआ અઆ
          </span>
        ))}
      </div>
      <UploadBar hasTemplate={!!props.template} starter={props.starter} upload={props.upload} />
      {props.template ? (
        <Editor key={props.template.imageUrl + JSON.stringify(props.template.slots)} {...props} template={props.template} />
      ) : null}
    </div>
  );
}

function UploadBar({
  hasTemplate,
  starter,
  upload,
}: {
  hasTemplate: boolean;
  starter: Omit<StarterInput, "palette">;
  upload: UploadFn;
}) {
  const [error, setError] = useState<string | null>(null);
  const [pending, startTransition] = useTransition();

  function send(blob: Blob, width: number, height: number, slots?: CardSlot[]) {
    const fd = new FormData();
    fd.set("file", new File([blob], "card.jpg", { type: "image/jpeg" }));
    fd.set("width", String(width));
    fd.set("height", String(height));
    startTransition(async () => {
      const result = await upload(fd, slots);
      setError(result.error ?? null);
    });
  }

  return (
    <Card className="flex flex-wrap items-center gap-3">
      <label className="flex flex-col gap-1 text-sm">
        <span className="font-medium">{hasTemplate ? "Replace the card image" : "Upload your card"}</span>
        <input
          type="file"
          accept="image/jpeg,image/png,image/webp"
          disabled={pending}
          onChange={async (e) => {
            const file = e.target.files?.[0];
            if (!file) return;
            try {
              const { blob, width, height } = await prepareUpload(file);
              send(blob, width, height);
            } catch {
              setError("Couldn't read that image.");
            }
          }}
        />
      </label>
      <span className="text-sm text-muted">or</span>
      {(["maroon", "green"] as const).map((palette) => (
        <Button
          key={palette}
          variant="secondary"
          disabled={pending}
          onClick={async () => {
            const card = await makeStarterCard({ ...starter, palette });
            send(card.blob, card.width, card.height, card.slots);
          }}
        >
          Use a simple {palette} card
        </Button>
      ))}
      {pending ? <span className="text-sm text-muted">Uploading…</span> : null}
      {error ? <span className="text-sm text-alert">{error}</span> : null}
    </Card>
  );
}

function Editor({
  template,
  previews,
  longest,
  save,
  markChecked,
}: {
  template: Template;
  previews: Preview[];
  longest: Preview | null;
  save: (slots: CardSlot[]) => Promise<{ error?: string }>;
  markChecked: () => Promise<void>;
}) {
  const [img, setImg] = useState<HTMLImageElement | null>(null);
  const [slots, setSlots] = useState<CardSlot[]>(template.slots);
  const [selectedId, setSelectedId] = useState<string>(template.slots[0]?.id ?? "name");
  const [previewId, setPreviewId] = useState<string>(longest?.id ?? "");
  const [overflow, setOverflow] = useState<string[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [pending, startTransition] = useTransition();
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const boxRef = useRef<HTMLDivElement>(null);
  const dirty = JSON.stringify(slots) !== JSON.stringify(template.slots);

  useEffect(() => {
    let alive = true;
    loadImage(template.imageUrl).then((i) => alive && setImg(i), () => alive && setError("Couldn't load the card image."));
    return () => {
      alive = false;
    };
  }, [template.imageUrl]);

  const household = previews.find((p) => p.id === previewId) ?? SAMPLE;

  useEffect(() => {
    if (!img || !canvasRef.current) return;
    let alive = true;
    drawCard(canvasRef.current, { source: img, width: template.width, height: template.height }, slots, slotTexts(slots, household)).then(
      (o) => alive && setOverflow(o),
    );
    return () => {
      alive = false;
    };
  }, [img, slots, household, template.width, template.height]);

  const selected = slots.find((s) => s.id === selectedId);
  const patch = (id: string, p: Partial<CardSlot>) =>
    setSlots((ss) => ss.map((s) => (s.id === id ? { ...s, ...p } : s)));

  function startDrag(e: React.PointerEvent, slot: CardSlot, mode: "move" | "resize") {
    e.preventDefault();
    e.stopPropagation();
    setSelectedId(slot.id);
    const rect = boxRef.current?.getBoundingClientRect();
    if (!rect) return;
    const k = template.width / rect.width;
    const start = { x: e.clientX, y: e.clientY, slot };
    const onMove = (ev: PointerEvent) => {
      const dx = (ev.clientX - start.x) * k;
      const dy = (ev.clientY - start.y) * k;
      const s = start.slot;
      if (mode === "move") {
        patch(s.id, {
          x: Math.round(Math.min(Math.max(0, s.x + dx), template.width - s.width)),
          y: Math.round(Math.min(Math.max(0, s.y + dy), template.height - s.height)),
        });
      } else {
        patch(s.id, {
          width: Math.round(Math.min(Math.max(40, s.width + dx), template.width - s.x)),
          height: Math.round(Math.min(Math.max(20, s.height + dy), template.height - s.y)),
        });
      }
    };
    const onUp = () => {
      window.removeEventListener("pointermove", onMove);
      window.removeEventListener("pointerup", onUp);
    };
    window.addEventListener("pointermove", onMove);
    window.addEventListener("pointerup", onUp);
  }

  const hasFunctionsSlot = slots.some((s) => s.kind === "functions");

  return (
    <>
      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_340px]">
        <Card>
          <div className="mb-3 flex flex-wrap items-center gap-2">
            <select
              aria-label="Preview for"
              value={previewId}
              onChange={(e) => setPreviewId(e.target.value)}
              className={`${inputClass} max-w-sm`}
            >
              <option value="">Sample: {SAMPLE.formalLine}</option>
              {previews.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.label}
                </option>
              ))}
            </select>
            {overflow.length ? <Badge tone="bad">Name doesn&apos;t fit: make the box bigger</Badge> : null}
          </div>
          <div ref={boxRef} className="relative mx-auto w-full max-w-xl touch-none select-none">
            <canvas ref={canvasRef} className="block h-auto w-full rounded-lg border border-line" />
            {slots.map((s) => (
              <div
                key={s.id}
                onPointerDown={(e) => startDrag(e, s, "move")}
                className={`absolute cursor-move rounded border-2 border-dashed ${
                  s.id === selectedId ? "border-maroon bg-maroon/5" : "border-saffron/70"
                }`}
                style={{
                  left: `${(s.x / template.width) * 100}%`,
                  top: `${(s.y / template.height) * 100}%`,
                  width: `${(s.width / template.width) * 100}%`,
                  height: `${(s.height / template.height) * 100}%`,
                }}
              >
                <span className="absolute -top-5 left-0 rounded bg-maroon px-1 text-[10px] text-white">
                  {s.kind === "name" ? "Guest name" : "Functions"}
                </span>
                <span
                  onPointerDown={(e) => startDrag(e, s, "resize")}
                  className="absolute -bottom-2 -right-2 h-4 w-4 cursor-nwse-resize rounded-full border-2 border-white bg-maroon"
                />
              </div>
            ))}
          </div>
          <p className="mt-2 text-center text-xs text-muted">Drag a box to move it; drag its corner to resize.</p>
        </Card>

        <Card className="flex flex-col gap-3">
          <div className="flex flex-wrap gap-2">
            {slots.map((s) => (
              <button
                key={s.id}
                onClick={() => setSelectedId(s.id)}
                className={`rounded-full border px-3 py-1 text-sm ${
                  s.id === selectedId ? "border-maroon bg-maroon-soft text-maroon" : "border-line text-muted"
                }`}
              >
                {s.kind === "name" ? "Guest name" : "Functions"}
              </button>
            ))}
            {!hasFunctionsSlot ? (
              <button
                onClick={() => {
                  const base = slots[0];
                  const slot: CardSlot = {
                    ...base,
                    id: "functions",
                    kind: "functions",
                    y: Math.min(template.height - base.height, base.y + base.height + 40),
                    maxSize: Math.round(base.maxSize * 0.6),
                    prefix: {},
                  };
                  setSlots([...slots, slot]);
                  setSelectedId("functions");
                }}
                className="rounded-full border border-dashed border-line px-3 py-1 text-sm text-muted hover:text-ink"
              >
                + Functions box
              </button>
            ) : null}
          </div>

          {selected ? (
            <SlotSettings slot={selected} onChange={(p) => patch(selected.id, p)} onDelete={
              selected.kind === "functions"
                ? () => {
                    setSlots(slots.filter((s) => s.id !== selected.id));
                    setSelectedId("name");
                  }
                : undefined
            } />
          ) : null}

          <div className="flex items-center gap-3 border-t border-line pt-3">
            <Button
              disabled={!dirty || pending}
              onClick={() =>
                startTransition(async () => {
                  const r = await save(slots);
                  setError(r.error ?? null);
                })
              }
            >
              {pending ? "Saving…" : dirty ? "Save card" : "Saved"}
            </Button>
            {error ? <span className="text-sm text-alert">{error}</span> : null}
          </div>
        </Card>
      </div>

      {img ? (
        <StressPanel
          img={img}
          template={template}
          slots={slots}
          longest={longest}
          dirty={dirty}
          markChecked={markChecked}
        />
      ) : null}
    </>
  );
}

function SlotSettings({
  slot,
  onChange,
  onDelete,
}: {
  slot: CardSlot;
  onChange: (p: Partial<CardSlot>) => void;
  onDelete?: () => void;
}) {
  return (
    <div className="flex flex-col gap-3 text-sm">
      {LANGS.map((script) => (
        <Field key={script} label={`Font for ${LANGUAGE_NAMES[script].english} text`}>
          <select
            value={slot.fonts[script] ?? DEFAULT_FONTS[script]}
            onChange={(e) => onChange({ fonts: { ...slot.fonts, [script]: e.target.value } })}
            className={inputClass}
          >
            {CARD_FONTS.filter((f) => f.script === script || (script === "en" && f.key === "rasa")).map((f) => (
              <option key={f.key} value={f.key}>
                {f.label}
              </option>
            ))}
          </select>
        </Field>
      ))}
      <div className="grid grid-cols-2 gap-3">
        <Field label="Colour">
          <input
            type="color"
            value={slot.color}
            onChange={(e) => onChange({ color: e.target.value })}
            className="h-10 w-full cursor-pointer rounded-lg border border-line"
          />
        </Field>
        <Field label="Align">
          <select
            value={slot.align}
            onChange={(e) => onChange({ align: e.target.value as CardSlot["align"] })}
            className={inputClass}
          >
            <option value="left">Left</option>
            <option value="center">Centre</option>
            <option value="right">Right</option>
          </select>
        </Field>
        <Field label="Largest size (px)">
          <input
            type="number"
            min={6}
            max={600}
            value={slot.maxSize}
            onChange={(e) => onChange({ maxSize: Number(e.target.value) })}
            className={inputClass}
          />
        </Field>
        <Field label="Smallest size (px)">
          <input
            type="number"
            min={6}
            max={400}
            value={slot.minSize}
            onChange={(e) => onChange({ minSize: Number(e.target.value) })}
            className={inputClass}
          />
        </Field>
      </div>
      <label className="flex items-center gap-2">
        <input
          type="checkbox"
          checked={slot.maxLines === 2}
          onChange={(e) => onChange({ maxLines: e.target.checked ? 2 : 1 })}
        />
        Allow two lines for long names
      </label>
      {slot.kind === "name" ? (
        <fieldset className="flex flex-col gap-2">
          <legend className="mb-1 font-medium">Words before the name (optional)</legend>
          {LANGS.map((l: Lang) => (
            <input
              key={l}
              lang={l}
              aria-label={`Words before the name in ${LANGUAGE_NAMES[l].english}`}
              placeholder={l === "en" ? "e.g. Dear" : l === "hi" ? "जैसे: प्रिय" : "દા.ત. સ્નેહી"}
              value={slot.prefix[l] ?? ""}
              onChange={(e) => onChange({ prefix: { ...slot.prefix, [l]: e.target.value } })}
              className={inputClass}
            />
          ))}
        </fieldset>
      ) : null}
      {onDelete ? (
        <Button variant="ghost" onClick={onDelete}>
          Remove functions box
        </Button>
      ) : null}
    </div>
  );
}

function StressPanel({
  img,
  template,
  slots,
  longest,
  dirty,
  markChecked,
}: {
  img: HTMLImageElement;
  template: Template;
  slots: CardSlot[];
  longest: Preview | null;
  dirty: boolean;
  markChecked: () => Promise<void>;
}) {
  const samples = [
    ...(longest ? [{ label: "Your longest name", household: longest }] : []),
    ...STRESS_SAMPLES,
  ];
  const [problems, setProblems] = useState<Record<string, boolean>>({});
  const [pending, startTransition] = useTransition();
  const anyProblem = Object.values(problems).some(Boolean);

  return (
    <Card>
      <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="font-semibold">Check the hard cases</h2>
          <p className="text-sm text-muted">Long names, short names, Gujarati and Hindi. Fix anything that looks wrong.</p>
        </div>
        {template.stressChecked && !dirty ? (
          <Badge tone="good">Checked</Badge>
        ) : (
          <Button
            disabled={dirty || anyProblem || pending}
            onClick={() => startTransition(() => markChecked())}
            title={dirty ? "Save the card first" : anyProblem ? "Fix the names that don't fit" : undefined}
          >
            These all look right
          </Button>
        )}
      </div>
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
        {samples.map((s) => (
          <StressThumb
            key={s.label}
            label={s.label}
            img={img}
            template={template}
            slots={slots}
            household={s.household}
            onResult={(bad) => setProblems((p) => (p[s.label] === bad ? p : { ...p, [s.label]: bad }))}
          />
        ))}
      </div>
    </Card>
  );
}

function StressThumb({
  label,
  img,
  template,
  slots,
  household,
  onResult,
}: {
  label: string;
  img: HTMLImageElement;
  template: Template;
  slots: CardSlot[];
  household: CardHousehold;
  onResult: (bad: boolean) => void;
}) {
  const ref = useRef<HTMLCanvasElement>(null);
  const [bad, setBad] = useState(false);
  useEffect(() => {
    if (!ref.current) return;
    let alive = true;
    const scale = Math.min(1, 400 / template.width);
    drawCard(ref.current, { source: img, width: template.width, height: template.height }, slots, slotTexts(slots, household), scale).then(
      (o) => {
        if (!alive) return;
        setBad(o.length > 0);
        onResult(o.length > 0);
      },
    );
    return () => {
      alive = false;
    };
  }, [img, slots, household, template.width, template.height, onResult]);
  return (
    <figure className="flex flex-col gap-1">
      <canvas ref={ref} className={`h-auto w-full rounded border ${bad ? "border-alert" : "border-line"}`} />
      <figcaption className="flex items-center justify-between gap-1 text-xs text-muted">
        {label}
        {bad ? <Badge tone="bad">Too long</Badge> : null}
      </figcaption>
    </figure>
  );
}
