"use client";

import Link from "next/link";
import { useEffect, useRef, useState, useTransition } from "react";
import type { RecipientStatus } from "@/db/schema";
import { Badge, Button, Card, buttonClass } from "@/components/ui";
import type { Lang } from "@/lib/langs";

export type QueueItem = {
  id: string;
  label: string;
  masked: string;
  status: RecipientStatus;
  lang: Lang;
  message: string;
  cardUrl: string | null;
  inviteUrl: string;
};

const STATUS_LABELS: Record<RecipientStatus, string> = {
  pending: "To send",
  opened: "Opened",
  sent: "Sent (by you)",
  skipped: "Skipped",
  unreachable: "Not on WhatsApp",
};
const STATUS_TONE: Record<RecipientStatus, "neutral" | "good" | "warn" | "bad" | "accent"> = {
  pending: "neutral",
  opened: "accent",
  sent: "good",
  skipped: "warn",
  unreachable: "bad",
};

const BREAK_EVERY = 50;

export function SendQueue({
  items,
  currentId,
  link,
  target,
  setStatus,
}: {
  items: QueueItem[];
  currentId: string | null;
  link: string | null;
  target: "app" | "web";
  setStatus: (id: string, status: RecipientStatus) => Promise<void>;
}) {
  const [, startTransition] = useTransition();
  const [awaiting, setAwaiting] = useState<{ id: string; at: number } | null>(null);
  const [toast, setToast] = useState<{ id: string; label: string } | null>(null);
  const [sessionSent, setSessionSent] = useState(0);
  const [filter, setFilter] = useState<RecipientStatus | "all">("all");
  const toastTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const current = items.find((i) => i.id === currentId) ?? null;
  const counts = items.reduce(
    (acc, i) => ({ ...acc, [i.status]: (acc[i.status] ?? 0) + 1 }),
    {} as Partial<Record<RecipientStatus, number>>,
  );
  const sent = counts.sent ?? 0;
  const position = current ? items.findIndex((i) => i.id === current.id) + 1 : items.length;

  function update(id: string, status: RecipientStatus) {
    startTransition(() => setStatus(id, status));
  }

  function showToast(item: { id: string; label: string }) {
    setToast(item);
    if (toastTimer.current) clearTimeout(toastTimer.current);
    toastTimer.current = setTimeout(() => setToast(null), 8000);
  }

  // When the host comes back from WhatsApp, count the message as sent and move on.
  useEffect(() => {
    if (!awaiting) return;
    const onReturn = () => {
      if (document.visibilityState !== "visible") return;
      if (Date.now() - awaiting.at < 1500) return;
      const item = items.find((i) => i.id === awaiting.id);
      setAwaiting(null);
      if (!item) return;
      update(item.id, "sent");
      setSessionSent((n) => n + 1);
      showToast({ id: item.id, label: item.label });
    };
    document.addEventListener("visibilitychange", onReturn);
    window.addEventListener("focus", onReturn);
    return () => {
      document.removeEventListener("visibilitychange", onReturn);
      window.removeEventListener("focus", onReturn);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [awaiting, items]);

  const visible = filter === "all" ? items : items.filter((i) => i.status === filter);

  return (
    <div className="flex flex-col gap-6">
      <Card>
        <div className="mb-2 flex flex-wrap items-center justify-between gap-3 text-sm">
          <p>
            <span className="text-2xl font-semibold text-leaf">{sent}</span>
            <span className="text-muted"> of {items.length} sent</span>
            {counts.skipped ? <span className="text-muted"> · {counts.skipped} skipped</span> : null}
            {counts.unreachable ? <span className="text-muted"> · {counts.unreachable} not on WhatsApp</span> : null}
          </p>
          <div className="flex items-center gap-2 text-xs text-muted">
            Open in:
            <Link
              href="?open=app"
              className={`rounded-full border px-2 py-0.5 ${target === "app" ? "border-maroon text-maroon" : "border-line"}`}
            >
              WhatsApp app
            </Link>
            <Link
              href="?open=web"
              className={`rounded-full border px-2 py-0.5 ${target === "web" ? "border-maroon text-maroon" : "border-line"}`}
            >
              WhatsApp Web
            </Link>
          </div>
        </div>
        <div className="h-2 overflow-hidden rounded-full bg-line">
          <div className="h-full bg-leaf transition-all" style={{ width: `${(sent / Math.max(1, items.length)) * 100}%` }} />
        </div>
      </Card>

      {sessionSent > 0 && sessionSent % BREAK_EVERY === 0 && current ? (
        <p className="rounded-lg bg-saffron-soft px-3 py-2 text-sm">
          You&apos;ve sent {sessionSent} in this session. WhatsApp doesn&apos;t publish a safe pace for personal
          accounts, so it&apos;s wise to take a break and continue later. Your place is saved.
        </p>
      ) : null}

      {current ? (
        <Card className="flex flex-col gap-4">
          <div className="flex flex-wrap items-start justify-between gap-2">
            <div>
              <p className="text-xs text-muted">
                {position} of {items.length}
              </p>
              <p className="text-xl font-semibold text-maroon" lang={current.lang}>
                {current.label}
              </p>
              <p className="text-sm text-muted">{current.masked}</p>
            </div>
            <a href={current.inviteUrl} target="_blank" rel="noopener noreferrer" className="text-sm text-maroon underline">
              See their invitation page
            </a>
          </div>
          <div className="grid gap-4 sm:grid-cols-[160px_1fr]">
            {current.cardUrl ? (
              // eslint-disable-next-line @next/next/no-img-element -- private per-guest card
              <img src={current.cardUrl} alt="" className="w-40 rounded-lg border border-line" />
            ) : null}
            <pre
              lang={current.lang}
              className="whitespace-pre-wrap rounded-lg bg-[#dcf8c6] p-3 font-sans text-[13px] text-[#111]"
            >
              {current.message}
            </pre>
          </div>
          {link ? (
            <a
              href={link}
              target="_blank"
              rel="noopener noreferrer"
              onClick={() => {
                setAwaiting({ id: current.id, at: Date.now() });
                if (current.status !== "opened") update(current.id, "opened");
              }}
              className={buttonClass("primary", "min-h-14 text-base")}
            >
              Open WhatsApp
            </a>
          ) : (
            <p className="text-sm text-alert">This household has no usable number.</p>
          )}
          <p className="text-center text-xs text-muted">
            Wait a second for the card preview to appear in WhatsApp, then tap Send. Come back here and the next
            guest is ready.
          </p>
          <div className="flex flex-wrap justify-center gap-2">
            <Button
              variant="secondary"
              onClick={() => {
                update(current.id, "sent");
                setSessionSent((n) => n + 1);
              }}
            >
              Mark as sent
            </Button>
            <Button variant="secondary" onClick={() => update(current.id, "skipped")}>
              Skip for now
            </Button>
            <Button variant="danger" onClick={() => update(current.id, "unreachable")}>
              Not on WhatsApp
            </Button>
          </div>
        </Card>
      ) : (
        <Card className="text-center">
          <p className="text-lg font-semibold text-leaf">All done for now.</p>
          <p className="text-sm text-muted">
            {counts.skipped ? `${counts.skipped} skipped households are below; set them back to “To send” to try again.` : "Every household in the queue has been handled."}
          </p>
        </Card>
      )}

      {toast ? (
        <div className="fixed inset-x-0 bottom-4 z-20 mx-auto flex w-fit max-w-[95vw] flex-wrap items-center gap-3 rounded-xl bg-ink px-4 py-3 text-sm text-white shadow-lg">
          <span>Marked as sent: {toast.label}</span>
          <button
            className="font-semibold text-saffron"
            onClick={() => {
              update(toast.id, "pending");
              setSessionSent((n) => Math.max(0, n - 1));
              setToast(null);
            }}
          >
            It didn&apos;t send
          </button>
          <button
            className="font-semibold text-saffron"
            onClick={() => {
              update(toast.id, "unreachable");
              setSessionSent((n) => Math.max(0, n - 1));
              setToast(null);
            }}
          >
            Not on WhatsApp
          </button>
        </div>
      ) : null}

      <Card>
        <div className="mb-3 flex flex-wrap gap-2">
          {(["all", "pending", "sent", "skipped", "unreachable"] as const).map((f) => (
            <button
              key={f}
              onClick={() => setFilter(f)}
              className={`rounded-full border px-3 py-1 text-sm ${
                filter === f ? "border-maroon bg-maroon-soft text-maroon" : "border-line text-muted"
              }`}
            >
              {f === "all" ? `All (${items.length})` : `${STATUS_LABELS[f]} (${counts[f] ?? 0})`}
            </button>
          ))}
        </div>
        <ul className="divide-y divide-line text-sm">
          {visible.map((i) => (
            <li key={i.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
              <span lang={i.lang}>
                {i.label} <span className="text-muted">{i.masked}</span>
              </span>
              <span className="flex items-center gap-2">
                <Badge tone={STATUS_TONE[i.status]}>{STATUS_LABELS[i.status]}</Badge>
                {i.status !== "pending" ? (
                  <button className="text-xs text-maroon hover:underline" onClick={() => update(i.id, "pending")}>
                    Set to “To send”
                  </button>
                ) : null}
              </span>
            </li>
          ))}
        </ul>
      </Card>
    </div>
  );
}
