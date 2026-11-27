import type { Metadata } from "next";
import Link from "next/link";
import { Badge, Card, LinkButton, PageHeader } from "@/components/ui";
import { loadReview } from "@/lib/campaign";
import { requireEvent } from "@/lib/dal";
import { languageLabel } from "@/lib/i18n";
import { appUrl } from "@/lib/url";
import { approveCampaign, saveHouseholdCards } from "./actions";
import { Approver, type CardJob } from "./approver";

export const metadata: Metadata = { title: "Review" };

const FIX_LINKS: Record<string, string> = {
  "No number": "/guests",
  "Number needs fixing": "/guests",
  "+91 not confirmed": "/guests",
  "Not on WhatsApp": "/guests",
  "Name not approved": "/names",
  "No name": "/names",
  "Not invited to any function": "/groups",
  Excluded: "/names",
};

export default async function ReviewPage({ params }: PageProps<"/events/[id]/review">) {
  const { id } = await params;
  const { event, db } = await requireEvent(id);
  const review = await loadReview(db, event, await appUrl());
  const ready = review.rows.filter((r) => r.problems.length === 0);
  const blocked = review.rows.filter((r) => r.problems.length > 0);
  const changed = review.rows.filter((r) => r.changedSinceApproval).length;
  const newSinceApproval = review.campaign ? ready.filter((r) => !r.recipient).length : 0;

  const problemCounts = new Map<string, number>();
  for (const r of blocked) for (const p of r.problems) problemCounts.set(p, (problemCounts.get(p) ?? 0) + 1);

  const t = review.template;
  const checks = [
    { ok: review.functions.length > 0, label: "At least one function", href: "/setup" },
    { ok: review.rows.length > 0, label: "Guests added", href: "/guests" },
    {
      ok: !!t?.stressCheckedAt,
      label: t ? "Card checked for long names, Gujarati and Hindi" : "Card uploaded (optional, but recommended)",
      href: "/card",
      optional: !t,
    },
  ];
  const disabledReason =
    review.functions.length === 0
      ? "Add a function first."
      : t && !t.stressCheckedAt
        ? "Check the card's hard cases first."
        : null;

  const jobs: CardJob[] = ready.map((r) => ({
    householdId: r.h.id,
    formalLine: r.content.formalLine,
    functionNames: r.content.functionNames,
    lang: r.content.lang,
    cardHash: r.h.cardHash,
  }));

  async function saveCards(householdId: string, hash: string, formData: FormData) {
    "use server";
    return saveHouseholdCards(id, householdId, hash, formData);
  }
  async function approve() {
    "use server";
    return approveCampaign(id);
  }

  return (
    <>
      <PageHeader
        title="Review and approve"
        description="Approving prepares every household's personal card and locks in its message. Nothing is sent until you open the send queue."
        actions={review.campaign ? <LinkButton href={`/events/${id}/send`}>Go to send queue</LinkButton> : undefined}
      />
      <div className="grid gap-6 lg:grid-cols-[1fr_360px]">
        <div className="flex flex-col gap-6">
          <Card>
            <div className="mb-4 flex flex-wrap gap-6">
              <p>
                <span className="text-3xl font-semibold text-leaf">{ready.length}</span>{" "}
                <span className="text-sm text-muted">ready</span>
              </p>
              <p>
                <span className="text-3xl font-semibold text-alert">{blocked.length}</span>{" "}
                <span className="text-sm text-muted">need attention (they&apos;ll be left out)</span>
              </p>
            </div>
            {review.campaign && (changed || newSinceApproval) ? (
              <p className="mb-4 rounded-lg bg-saffron-soft px-3 py-2 text-sm">
                Since you last approved: {changed} changed, {newSinceApproval} new. Approve again to update the
                send queue. Households already sent stay as they were.
              </p>
            ) : null}
            <Approver
              template={
                t?.imageBlobId
                  ? {
                      imageUrl: `/files/${t.imageBlobId}`,
                      width: t.width,
                      height: t.height,
                      slots: t.slots,
                      version: t.updatedAt.toISOString(),
                    }
                  : null
              }
              jobs={jobs}
              disabledReason={disabledReason}
              saveCards={saveCards}
              approve={approve}
            />
          </Card>

          {blocked.length ? (
            <Card>
              <h2 className="mb-3 font-semibold">Need attention</h2>
              <ul className="mb-4 flex flex-wrap gap-2">
                {[...problemCounts].map(([p, n]) => (
                  <li key={p}>
                    <Link href={`/events/${id}${FIX_LINKS[p] ?? ""}`}>
                      <Badge tone="warn">
                        {p}: {n} →
                      </Badge>
                    </Link>
                  </li>
                ))}
              </ul>
              <ul className="divide-y divide-line text-sm">
                {blocked.slice(0, 50).map((r) => (
                  <li key={r.h.id} className="flex flex-wrap justify-between gap-2 py-2">
                    <span>{r.content.formalLine || r.h.rawName || "No name"}</span>
                    <span className="text-muted">{r.problems.join(" · ")}</span>
                  </li>
                ))}
              </ul>
            </Card>
          ) : null}

          <Card>
            <h2 className="mb-3 font-semibold">What each household gets</h2>
            <ul className="divide-y divide-line text-sm">
              {ready.slice(0, 300).map((r) => (
                <li key={r.h.id} className="py-2">
                  <details>
                    <summary className="flex cursor-pointer flex-wrap items-center gap-2">
                      <span className="font-medium" lang={r.content.lang}>
                        {r.content.formalLine}
                      </span>
                      <span className="text-muted">{r.phone?.masked}</span>
                      <Badge>{languageLabel(r.content.lang)}</Badge>
                      {r.recipient ? <Badge tone="good">In queue: {r.recipient.status}</Badge> : null}
                      {r.changedSinceApproval ? <Badge tone="warn">Changed</Badge> : null}
                    </summary>
                    <pre
                      lang={r.content.lang}
                      className="mt-2 whitespace-pre-wrap rounded-lg bg-[#dcf8c6] p-3 font-sans text-[13px]"
                    >
                      {r.content.message}
                    </pre>
                  </details>
                </li>
              ))}
            </ul>
          </Card>
        </div>

        <Card className="h-fit">
          <h2 className="mb-3 font-semibold">Checklist</h2>
          <ul className="flex flex-col gap-2 text-sm">
            {checks.map((c) => (
              <li key={c.label} className="flex items-start gap-2">
                <span className={c.ok ? "text-leaf" : c.optional ? "text-muted" : "text-alert"}>
                  {c.ok ? "✓" : c.optional ? "○" : "✗"}
                </span>
                <Link href={`/events/${id}${c.href}`} className="hover:underline">
                  {c.label}
                </Link>
              </li>
            ))}
            <li className="flex items-start gap-2">
              <span className="text-muted">○</span>
              <span>
                Send one to yourself first: add yourself as a guest, approve, and send yours from the queue.
              </span>
            </li>
          </ul>
        </Card>
      </div>
    </>
  );
}
