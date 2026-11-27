import { useState } from "react";
import { BottomBar, Badge, Button, Card, Directions, Field, Notice, inputClass } from "@/components/ui";
import { CardCanvas } from "@/components/card-canvas";
import { ApiError, callApi, setPilotCode } from "@/lib/api";
import { loadImage } from "@/lib/card-render";
import { cardForAi, importCardFile } from "@/lib/card-file";
import type { CardReading } from "@/lib/card-schema";
import { applyReading, defaultNameSlot, newId } from "@/lib/project";
import { saveCardImage } from "@/lib/storage";
import type { EventFunction, Project } from "@/lib/types";
import { useProject } from "@/state";

type ReadState =
  | { kind: "idle" }
  | { kind: "reading" }
  | { kind: "error"; code: string; message: string };

const SAMPLE_GUEST = { name: "Shri Rajeshbhai Patel & Family", extras: {} as Record<string, string> };

export function CardScreen({ onNext }: { onNext: () => void }) {
  const { project, update, cardImage } = useProject();
  const [read, setRead] = useState<ReadState>({ kind: "idle" });
  const [code, setCode] = useState("");
  const [overflow, setOverflow] = useState<string[]>([]);

  async function readCard(image: HTMLImageElement) {
    setRead({ kind: "reading" });
    try {
      const ai = await cardForAi(image);
      const result = await callApi<{ reading: CardReading; sentSize: { width: number; height: number } }>("read-card", {
        image: ai.data,
        mediaType: "image/jpeg",
        width: ai.width,
        height: ai.height,
      });
      if (!result.reading.is_invitation) {
        setRead({ kind: "error", code: "not_invitation", message: "This doesn't look like an invitation card. Check the image, or fill in the details by hand." });
        update((p) => fillByHand(p));
        return;
      }
      update((p) => applyReading(p, result.reading, result.sentSize));
      setRead({ kind: "idle" });
    } catch (e) {
      const err = e instanceof ApiError ? e : new ApiError("unknown", "Card reading failed.");
      setRead({ kind: "error", code: err.code, message: err.message });
    }
  }

  async function onFile(file: File) {
    setRead({ kind: "reading" });
    try {
      const { blob, width, height } = await importCardFile(file);
      const imageKey = `amantran.card.${newId()}`;
      await saveCardImage(imageKey, blob);
      update((p) => ({
        ...p,
        card: { imageKey, width, height, fileName: file.name },
        cardRead: false,
        slots: [],
        functions: [],
      }));
      const url = URL.createObjectURL(blob);
      try {
        await readCard(await loadImage(url));
      } finally {
        URL.revokeObjectURL(url);
      }
    } catch {
      setRead({ kind: "error", code: "file", message: "Couldn't open that file. Use a JPG, PNG or PDF of the card." });
    }
  }

  const fileInput = (label: string, variant: "primary" | "secondary") => (
    <label
      className={`flex min-h-12 cursor-pointer items-center justify-center rounded-xl px-4 text-sm font-medium ${
        variant === "primary" ? "bg-maroon text-white" : "border border-line bg-card"
      }`}
    >
      {label}
      <input
        type="file"
        accept="image/*,application/pdf"
        className="sr-only"
        onChange={(e) => {
          const f = e.target.files?.[0];
          e.target.value = "";
          if (f) void onFile(f);
        }}
      />
    </label>
  );

  if (!project.card) {
    return (
      <>
        <Directions title="Start with your card">
          Choose the invitation card you already have, as a photo or a PDF. Amantran reads it, finds where each
          guest's name goes, and picks up the functions, dates and venues.
        </Directions>
        <Card className="flex flex-col items-center gap-4 py-10 text-center">
          <p className="text-5xl" aria-hidden>
            💌
          </p>
          {read.kind === "reading" ? <p className="text-sm text-muted">Opening your card…</p> : fileInput("Choose your card", "primary")}
          <p className="text-xs text-muted">Your card stays the same. Amantran only writes each guest's name onto a copy.</p>
          {read.kind === "error" ? <Notice tone="bad">{read.message}</Notice> : null}
        </Card>
      </>
    );
  }

  const nameSlot = project.slots.find((s) => s.kind === "name");
  const extras = project.slots.filter((s) => s.kind === "extra");

  return (
    <>
      <Directions title="Check your card">
        The dashed box shows where each guest's name will be written. If it's in the wrong place, drag it; drag its
        corner to resize. Then check the details Amantran read from the card.
      </Directions>

      {read.kind === "reading" ? (
        <Card className="mb-4 flex items-center gap-3">
          <span className="h-5 w-5 animate-spin rounded-full border-2 border-maroon border-t-transparent" />
          <p className="text-sm">Reading your card… this takes about half a minute.</p>
        </Card>
      ) : null}

      {read.kind === "error" ? (
        <Card className="mb-4 flex flex-col gap-3">
          <Notice tone="bad">{read.message}</Notice>
          {read.code === "bad_code" ? (
            <div className="flex gap-2">
              <input
                value={code}
                onChange={(e) => setCode(e.target.value)}
                placeholder="Pilot code"
                className={inputClass}
              />
              <Button
                onClick={() => {
                  setPilotCode(code);
                  if (cardImage) void readCard(cardImage);
                }}
              >
                Save
              </Button>
            </div>
          ) : null}
          <div className="flex flex-wrap gap-2">
            {cardImage ? (
              <Button variant="secondary" onClick={() => void readCard(cardImage)}>
                Try again
              </Button>
            ) : null}
            {!project.cardRead ? (
              <Button
                variant="ghost"
                onClick={() => {
                  update((p) => fillByHand(p));
                  setRead({ kind: "idle" });
                }}
              >
                Fill in by hand instead
              </Button>
            ) : null}
          </div>
        </Card>
      ) : null}

      {project.nameSpotGuessed && read.kind === "idle" ? (
        <div className="mb-3">
          <Notice>Amantran wasn't sure where the name goes on this card. Check the dashed box.</Notice>
        </div>
      ) : null}

      {cardImage && project.slots.length ? (
        <CardCanvas
          project={project}
          image={cardImage}
          guest={{ name: SAMPLE_GUEST.name, extras: Object.fromEntries(extras.map((s) => [s.id, s.defaultValue ?? ""])) }}
          editable
          onSlotsChange={(slots) => update((p) => ({ ...p, slots }))}
          onOverflow={setOverflow}
          className="mx-auto mb-2 max-w-md"
        />
      ) : cardImage && read.kind !== "reading" ? (
        <img src={cardImage.src} alt="Your card" className="mx-auto mb-2 w-full max-w-md rounded-xl border border-line" />
      ) : null}
      {overflow.length ? (
        <Notice>Long names won't fit this box. Make it a little wider or taller.</Notice>
      ) : nameSlot ? (
        <p className="mb-4 text-center text-xs text-muted">Shown with a sample name. Your guests' names appear in the next steps.</p>
      ) : null}

      {project.cardRead ? <Details project={project} update={update} /> : null}

      <div className="mt-4 flex justify-center">{fileInput("Use a different card", "secondary")}</div>

      <BottomBar>
        <Button className="w-full" disabled={!project.cardRead || !nameSlot || read.kind === "reading"} onClick={onNext}>
          Looks right · Next: choose guests
        </Button>
      </BottomBar>
    </>
  );
}

/** When AI reading isn't available: a name box in the top third and no functions, all editable. */
function fillByHand(p: Project): Project {
  return {
    ...p,
    cardRead: true,
    nameSpotGuessed: true,
    slots: p.slots.length ? p.slots : [defaultNameSlot(p.card!)],
  };
}

function Details({ project, update }: { project: Project; update: (fn: (p: Project) => Project) => void }) {
  const setFn = (id: string, patch: Partial<EventFunction>) =>
    update((p) => ({ ...p, functions: p.functions.map((f) => (f.id === id ? { ...f, ...patch } : f)) }));

  return (
    <div className="flex flex-col gap-4">
      <Card className="flex flex-col gap-3">
        <h2 className="font-semibold">From your card</h2>
        <Field label="Couple's names">
          <input
            value={project.coupleNames}
            onChange={(e) => update((p) => ({ ...p, coupleNames: e.target.value }))}
            className={inputClass}
          />
        </Field>
        <Field label="Couple's names in English" hint="Used in English messages.">
          <input
            value={project.coupleNamesEnglish}
            onChange={(e) => update((p) => ({ ...p, coupleNamesEnglish: e.target.value }))}
            className={inputClass}
          />
        </Field>
        <Field label="Invited by">
          <input
            value={project.hostLine}
            onChange={(e) => update((p) => ({ ...p, hostLine: e.target.value }))}
            className={inputClass}
          />
        </Field>
      </Card>

      <Card className="flex flex-col gap-3">
        <div className="flex items-center justify-between">
          <h2 className="font-semibold">Functions</h2>
          <Badge>{project.functions.length}</Badge>
        </div>
        {project.functions.length === 0 ? (
          <p className="text-sm text-muted">None found. Add them if you want to choose who's invited to what.</p>
        ) : null}
        {project.functions.map((f) => (
          <div key={f.id} className="flex flex-col gap-2 rounded-xl border border-line p-3">
            <div className="flex gap-2">
              <input
                aria-label="Function name"
                value={f.name}
                onChange={(e) => setFn(f.id, { name: e.target.value })}
                className={`${inputClass} font-medium`}
              />
              <button
                aria-label={`Remove ${f.name}`}
                onClick={() =>
                  update((p) => ({
                    ...p,
                    functions: p.functions.filter((x) => x.id !== f.id),
                    guests: p.guests.map((g) => ({ ...g, functionIds: g.functionIds.filter((id) => id !== f.id) })),
                  }))
                }
                className="px-2 text-muted"
              >
                ✕
              </button>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <input
                aria-label="Date"
                type="date"
                value={f.date ?? ""}
                onChange={(e) => setFn(f.id, { date: e.target.value || null })}
                className={inputClass}
              />
              <input
                aria-label="Time"
                type="time"
                value={f.time}
                onChange={(e) => setFn(f.id, { time: e.target.value })}
                className={inputClass}
              />
            </div>
            {!f.date && f.dateText ? <p className="text-xs text-muted">On the card: {f.dateText}</p> : null}
            <input
              aria-label="Venue"
              placeholder="Venue"
              value={f.venue}
              onChange={(e) => setFn(f.id, { venue: e.target.value })}
              className={inputClass}
            />
            <input
              aria-label="Address"
              placeholder="Address"
              value={f.address}
              onChange={(e) => setFn(f.id, { address: e.target.value })}
              className={inputClass}
            />
          </div>
        ))}
        <Button
          variant="secondary"
          onClick={() => {
            const fn: EventFunction = { id: newId(), name: "", date: null, dateText: "", time: "", venue: "", address: "" };
            update((p) => ({
              ...p,
              functions: [...p.functions, fn],
              guests: p.guests.map((g) => ({ ...g, functionIds: [...g.functionIds, fn.id] })),
            }));
          }}
        >
          + Add a function
        </Button>
      </Card>

      {project.slots.some((s) => s.kind === "extra") ? (
        <Card className="flex flex-col gap-3">
          <h2 className="font-semibold">Other blanks for each guest</h2>
          <p className="text-sm text-muted">Amantran fills these per guest. Set what most guests get; change it per guest later.</p>
          {project.slots
            .filter((s) => s.kind === "extra")
            .map((s) => (
              <div key={s.id} className="flex items-end gap-2">
                <Field label={s.label}>
                  <input
                    value={s.defaultValue ?? ""}
                    onChange={(e) =>
                      update((p) => ({
                        ...p,
                        slots: p.slots.map((x) => (x.id === s.id ? { ...x, defaultValue: e.target.value } : x)),
                      }))
                    }
                    className={inputClass}
                  />
                </Field>
                <button
                  aria-label={`Remove ${s.label}`}
                  onClick={() => update((p) => ({ ...p, slots: p.slots.filter((x) => x.id !== s.id) }))}
                  className="mb-3 px-2 text-muted"
                >
                  ✕
                </button>
              </div>
            ))}
        </Card>
      ) : null}
    </div>
  );
}
