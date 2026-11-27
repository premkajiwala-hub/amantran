import { useEffect, useMemo, useRef, useState } from "react";
import { App as CapApp } from "@capacitor/app";
import { CardCanvas } from "@/components/card-canvas";
import { Badge, Button, Card, Directions, Notice } from "@/components/ui";
import { guestCardJpeg, messageFor } from "@/lib/guest-card";
import type { Guest, SendStatus } from "@/lib/types";
import { Amantran, errorCode, isNativeApp } from "@/native/amantran";
import { useProject } from "@/state";

const LABELS: Record<SendStatus, string> = {
  pending: "To send",
  sent: "Sent",
  skipped: "Skipped",
  not_on_whatsapp: "Not on WhatsApp",
};
const TONES: Record<SendStatus, "neutral" | "good" | "warn" | "bad"> = {
  pending: "neutral",
  sent: "good",
  skipped: "warn",
  not_on_whatsapp: "bad",
};

export function SendScreen() {
  const { project, update, cardImage } = useProject();
  const [apps, setApps] = useState<{ whatsapp: boolean; business: boolean } | null>(null);
  const [busy, setBusy] = useState(false);
  const [awaiting, setAwaiting] = useState<{ id: string; at: number } | null>(null);
  const [toast, setToast] = useState<{ id: string; name: string } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [showList, setShowList] = useState(false);
  const toastTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    Amantran.whatsappStatus().then((s) => {
      setApps(s);
      if (!s.whatsapp && s.business) update((p) => ({ ...p, whatsappPackage: "com.whatsapp.w4b" }));
    });
  }, [update]);

  // One invitation per number: guests without a name or a usable number wait on the Names step.
  const { queue, blocked } = useMemo(() => {
    const seen = new Set<string>();
    const queue: Guest[] = [];
    const blocked: Guest[] = [];
    for (const g of project.guests) {
      if (!g.name.trim() || !g.e164 || seen.has(g.e164)) blocked.push(g);
      else {
        seen.add(g.e164);
        queue.push(g);
      }
    }
    return { queue, blocked };
  }, [project.guests]);

  const current = queue.find((g) => g.sendStatus === "pending") ?? null;
  const sent = queue.filter((g) => g.sendStatus === "sent").length;
  const position = current ? queue.indexOf(current) + 1 : queue.length;

  const setStatus = (id: string, sendStatus: SendStatus) =>
    update((p) => ({
      ...p,
      guests: p.guests.map((g) =>
        g.id === id ? { ...g, sendStatus, sentAt: sendStatus === "sent" ? Date.now() : null } : g,
      ),
    }));

  function showToast(id: string, name: string) {
    setToast({ id, name });
    if (toastTimer.current) clearTimeout(toastTimer.current);
    toastTimer.current = setTimeout(() => setToast(null), 8000);
  }

  // Coming back from WhatsApp means the host has sent it (or can undo).
  useEffect(() => {
    if (!awaiting) return;
    const onBack = () => {
      if (document.visibilityState !== "visible" || Date.now() - awaiting.at < 1200) return;
      const g = project.guests.find((x) => x.id === awaiting.id);
      setAwaiting(null);
      if (!g) return;
      setStatus(g.id, "sent");
      showToast(g.id, g.name);
    };
    document.addEventListener("visibilitychange", onBack);
    const handle = isNativeApp ? CapApp.addListener("resume", onBack) : null;
    return () => {
      document.removeEventListener("visibilitychange", onBack);
      void handle?.then((h) => h.remove());
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [awaiting]);

  async function send(direct: boolean) {
    if (!current || !cardImage || !current.e164) return;
    setBusy(true);
    setError(null);
    try {
      const image = await guestCardJpeg(cardImage, project, current);
      await Amantran.shareToWhatsApp({
        imageBase64: image,
        text: messageFor(project, current),
        phone: current.e164.replace("+", ""),
        package: project.whatsappPackage,
        direct,
      });
      setAwaiting({ id: current.id, at: Date.now() });
    } catch (e) {
      setError(
        errorCode(e) === "not_installed"
          ? "WhatsApp isn't installed on this phone."
          : "Couldn't open WhatsApp. Try again, or use “Pick the chat in WhatsApp”.",
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <Directions title="Send invitations">
        Tap the big button: WhatsApp opens on that guest's chat with their card and message ready. Tap Send in
        WhatsApp, then come back here; the next guest is ready.
      </Directions>

      <Card className="mb-3">
        <div className="flex items-baseline justify-between">
          <p>
            <span className="text-2xl font-semibold text-leaf">{sent}</span>
            <span className="text-sm text-muted"> of {queue.length} sent</span>
          </p>
          {apps?.whatsapp && apps.business ? (
            <select
              aria-label="Send with"
              value={project.whatsappPackage}
              onChange={(e) =>
                update((p) => ({ ...p, whatsappPackage: e.target.value as typeof p.whatsappPackage }))
              }
              className="rounded-lg border border-line px-2 py-1 text-xs"
            >
              <option value="com.whatsapp">WhatsApp</option>
              <option value="com.whatsapp.w4b">WhatsApp Business</option>
            </select>
          ) : null}
        </div>
        <div className="mt-2 h-2 overflow-hidden rounded-full bg-line">
          <div className="h-full bg-leaf transition-all" style={{ width: `${(sent / Math.max(1, queue.length)) * 100}%` }} />
        </div>
      </Card>

      {blocked.length ? (
        <div className="mb-3">
          <Notice>
            {blocked.length} {blocked.length === 1 ? "guest is" : "guests are"} left out (no name, no usable number, or a
            number already in the list). Fix them on the Names step.
          </Notice>
        </div>
      ) : null}
      {apps && !apps.whatsapp && !apps.business && isNativeApp ? (
        <div className="mb-3">
          <Notice tone="bad">WhatsApp isn't installed on this phone.</Notice>
        </div>
      ) : null}

      {current ? (
        <Card className="flex flex-col gap-3">
          <div>
            <p className="text-xs text-muted">
              Guest {position} of {queue.length}
            </p>
            <p className="text-lg font-semibold text-maroon">{current.name}</p>
            <p className="text-sm text-muted">{current.phone}</p>
          </div>
          {cardImage ? <CardCanvas project={project} image={cardImage} guest={current} className="mx-auto w-2/3" /> : null}
          <p className="line-clamp-3 whitespace-pre-wrap rounded-lg bg-[#dcf8c6] p-2 text-xs text-[#111]">
            {messageFor(project, current)}
          </p>
          <Button className="min-h-14 text-base" disabled={busy || !cardImage} onClick={() => void send(true)}>
            {busy ? "Preparing card…" : `Send to ${current.name}`}
          </Button>
          {error ? <Notice tone="bad">{error}</Notice> : null}
          <div className="grid grid-cols-2 gap-2">
            <Button variant="secondary" onClick={() => setStatus(current.id, "skipped")}>
              Skip for now
            </Button>
            <Button variant="secondary" onClick={() => setStatus(current.id, "not_on_whatsapp")}>
              Not on WhatsApp
            </Button>
            <Button variant="ghost" onClick={() => void send(false)}>
              Pick the chat in WhatsApp
            </Button>
            <Button variant="ghost" onClick={() => setStatus(current.id, "sent")}>
              Already sent
            </Button>
          </div>
        </Card>
      ) : (
        <Card className="flex flex-col items-center gap-2 py-8 text-center">
          <p className="text-4xl" aria-hidden>
            🎉
          </p>
          <p className="text-lg font-semibold text-leaf">All invitations handled</p>
          <p className="text-sm text-muted">
            {sent} sent
            {queue.length - sent ? `, ${queue.length - sent} skipped or not on WhatsApp (see the list below)` : ""}.
          </p>
        </Card>
      )}

      <button className="mt-4 text-sm font-medium text-maroon" onClick={() => setShowList((s) => !s)}>
        {showList ? "Hide the list" : "Show everyone"}
      </button>
      {showList ? (
        <ul className="mt-2 divide-y divide-line rounded-2xl border border-line bg-card">
          {queue.map((g) => (
            <li key={g.id} className="flex items-center justify-between gap-2 px-3 py-2 text-sm">
              <span className="min-w-0">
                <span className="block truncate">{g.name}</span>
                <span className="block text-xs text-muted">{g.phone}</span>
              </span>
              <span className="flex shrink-0 items-center gap-2">
                <Badge tone={TONES[g.sendStatus]}>{LABELS[g.sendStatus]}</Badge>
                {g.sendStatus !== "pending" ? (
                  <button className="text-xs text-maroon" onClick={() => setStatus(g.id, "pending")}>
                    Send again
                  </button>
                ) : null}
              </span>
            </li>
          ))}
        </ul>
      ) : null}

      {toast ? (
        <div className="fixed inset-x-3 bottom-4 z-20 mx-auto flex max-w-md flex-wrap items-center gap-3 rounded-2xl bg-ink px-4 py-3 text-sm text-white shadow-lg">
          <span className="flex-1">Marked as sent: {toast.name}</span>
          <button
            className="font-semibold text-saffron"
            onClick={() => {
              setStatus(toast.id, "pending");
              setToast(null);
            }}
          >
            It didn't send
          </button>
        </div>
      ) : null}
    </>
  );
}
