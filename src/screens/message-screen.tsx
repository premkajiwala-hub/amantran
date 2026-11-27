import { useRef, useState } from "react";
import { CardCanvas } from "@/components/card-canvas";
import { BottomBar, Button, Card, Directions, Notice, inputClass } from "@/components/ui";
import { messageFor, messageVars } from "@/lib/guest-card";
import { LANGUAGE_NAMES } from "@/lib/i18n";
import { LANGS, type Lang } from "@/lib/langs";
import { DEFAULT_TEMPLATES, PLACEHOLDERS, unknownPlaceholders } from "@/lib/templates";
import { useProject } from "@/state";

export function MessageScreen({ onNext }: { onNext: () => void }) {
  const { project, update, cardImage } = useProject();
  const [previewId, setPreviewId] = useState(project.guests[0]?.id ?? "");
  const ref = useRef<HTMLTextAreaElement>(null);
  const { language, body } = project.message;
  const guest = project.guests.find((g) => g.id === previewId) ?? project.guests[0];

  function setLanguage(lang: Lang) {
    if (lang === language) return;
    if (project.message.edited && !confirm("Switch language? Your changes to this message will be replaced.")) return;
    update((p) => ({ ...p, message: { language: lang, body: DEFAULT_TEMPLATES[lang], edited: false } }));
  }

  function insert(key: string) {
    const el = ref.current;
    const token = `{${key}}`;
    const start = el?.selectionStart ?? body.length;
    const end = el?.selectionEnd ?? body.length;
    update((p) => ({ ...p, message: { ...p.message, body: body.slice(0, start) + token + body.slice(end), edited: true } }));
    requestAnimationFrame(() => {
      el?.focus();
      el?.setSelectionRange(start + token.length, start + token.length);
    });
  }

  const unknown = unknownPlaceholders(body);
  // Placeholders in the message that would come out empty, e.g. no couple names were read from the card.
  const vars = guest ? messageVars(project, guest) : null;
  const empty = vars
    ? PLACEHOLDERS.filter((p) => p.key !== "name" && body.includes(`{${p.key}}`) && !vars[p.key].trim())
    : [];

  return (
    <>
      <Directions title="Write the message">
        This goes with each guest's card in WhatsApp. {"{name}"} becomes the guest's name; the other placeholders are
        filled from your card.
      </Directions>

      <div className="mb-3 flex gap-2">
        {LANGS.map((l) => (
          <button
            key={l}
            onClick={() => setLanguage(l)}
            className={`rounded-full border px-3 py-1.5 text-sm ${
              l === language ? "border-maroon bg-maroon-soft text-maroon" : "border-line text-muted"
            }`}
          >
            {LANGUAGE_NAMES[l].native}
          </button>
        ))}
      </div>

      <Card className="mb-3 flex flex-col gap-2">
        <div className="flex flex-wrap gap-1">
          {PLACEHOLDERS.map((p) => (
            <button
              key={p.key}
              onClick={() => insert(p.key)}
              className="rounded-full border border-line px-2 py-1 text-xs text-muted"
            >
              + {p.label}
            </button>
          ))}
        </div>
        <textarea
          ref={ref}
          lang={language}
          value={body}
          onChange={(e) => update((p) => ({ ...p, message: { ...p.message, body: e.target.value, edited: true } }))}
          rows={9}
          className={`${inputClass} leading-relaxed`}
        />
        {project.message.edited ? (
          <button
            className="self-start text-xs text-maroon"
            onClick={() => update((p) => ({ ...p, message: { language, body: DEFAULT_TEMPLATES[language], edited: false } }))}
          >
            Go back to the ready-made message
          </button>
        ) : null}
        {unknown.length ? <Notice tone="bad">Unknown placeholder: {`{${unknown[0]}}`}. Check the spelling.</Notice> : null}
        {!body.includes("{name}") ? <Notice>The message doesn't include the guest's name. Add {"{name}"} if you want it.</Notice> : null}
        {empty.length ? (
          <Notice>
            Nothing to fill in for {empty.map((p) => `“${p.label}”`).join(", ")}. Add it on the Card step, or remove it
            from the message.
          </Notice>
        ) : null}
      </Card>

      {guest ? (
        <Card className="flex flex-col gap-3">
          <div className="flex items-center justify-between gap-2">
            <h2 className="font-semibold">Preview</h2>
            <select
              aria-label="Preview for"
              value={guest.id}
              onChange={(e) => setPreviewId(e.target.value)}
              className="max-w-[60%] rounded-lg border border-line px-2 py-1 text-sm"
            >
              {project.guests.map((g) => (
                <option key={g.id} value={g.id}>
                  {g.name || g.contactName}
                </option>
              ))}
            </select>
          </div>
          <div className="rounded-xl bg-[#e5ddd5] p-3">
            <div className="ml-auto max-w-[85%] rounded-lg rounded-tr-none bg-[#dcf8c6] p-1.5 shadow-sm">
              {cardImage ? <CardCanvas project={project} image={cardImage} guest={guest} className="mb-1" /> : null}
              <p lang={language} className="whitespace-pre-wrap px-1.5 pb-1 text-sm text-[#111]">
                {messageFor(project, guest)}
              </p>
            </div>
          </div>
        </Card>
      ) : null}

      <BottomBar>
        <Button className="w-full" onClick={onNext} disabled={!body.trim() || unknown.length > 0}>
          Next: send invitations
        </Button>
      </BottomBar>
    </>
  );
}
