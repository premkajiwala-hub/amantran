import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { guestStrings } from "@/lib/guest-i18n";
import { formatDate, formatTime } from "@/lib/i18n";
import { hostsFor, coupleFor } from "@/lib/household-message";
import { loadInvitation, rsvpOpen } from "@/lib/invitation";
import { localizedFunctionName } from "@/lib/card-text";
import { whatsappLink } from "@/lib/phone";
import { appUrl } from "@/lib/url";
import { submitRsvp } from "./actions";
import { RsvpForm } from "./rsvp-form";

export async function generateMetadata({ params }: PageProps<"/i/[token]">): Promise<Metadata> {
  const { token } = await params;
  const base = await appUrl();
  const inv = await loadInvitation(token, base);
  if (!inv) return { title: "Invitation", robots: { index: false, follow: false } };
  const couple = coupleFor(inv.event, inv.lang);
  const title = `${couple} · ${inv.formalLine}`;
  const image = inv.household.previewBlobId || inv.household.cardBlobId ? `${base}/og/${token}.jpg` : undefined;
  return {
    title: { absolute: title },
    description: guestStrings(inv.lang).invited,
    robots: { index: false, follow: false },
    openGraph: {
      title,
      description: guestStrings(inv.lang).invited,
      type: "website",
      images: image ? [{ url: image, width: 1200, height: 630 }] : undefined,
    },
  };
}

export default async function InvitationPage({ params }: PageProps<"/i/[token]">) {
  const { token } = await params;
  const inv = await loadInvitation(token, await appUrl());
  if (!inv) notFound();
  const { event, lang, functions, answers, household } = inv;
  const t = guestStrings(lang);
  const open = rsvpOpen(event);
  const couple = coupleFor(event, lang);
  const hosts = hostsFor(event, lang);

  const initial = Object.fromEntries(
    answers.map((a) => [a.functionId, { response: a.response, adults: a.adults, children: a.children }]),
  );

  async function submit(input: Parameters<typeof submitRsvp>[1]) {
    "use server";
    return submitRsvp(token, input);
  }

  return (
    <main lang={lang} className="mx-auto flex w-full max-w-md flex-col gap-6 px-4 py-6">
      {household.cardBlobId ? (
        <figure className="flex flex-col items-center gap-2">
          {/* eslint-disable-next-line @next/next/no-img-element -- private, per-guest image */}
          <img
            src={`/i/${token}/card.jpg`}
            alt={`${couple}: ${inv.formalLine}`}
            className="w-full rounded-xl shadow-md"
          />
          <a href={`/i/${token}/card.jpg`} download="invitation.jpg" className="text-sm text-maroon underline">
            {t.download}
          </a>
        </figure>
      ) : null}

      <section className="text-center">
        <p className="text-lg text-muted">
          {t.dear} {inv.vars.greeting_name},
        </p>
        <p className="mt-2 text-muted">{t.invited}</p>
        <p className="text-sm text-muted">{t.weddingOf}</p>
        <h1 className="mt-1 text-3xl font-semibold text-maroon">{couple}</h1>
        {hosts ? (
          <p className="mt-3 text-sm text-muted">
            {t.invitedBy} {hosts}
          </p>
        ) : null}
      </section>

      <section className="flex flex-col gap-3">
        <h2 className="text-lg font-semibold">{t.functions}</h2>
        {functions.map((f) => (
          <article key={f.id} className="rounded-xl border border-line bg-card p-4">
            <p className="text-lg font-semibold text-maroon">{localizedFunctionName(f, lang)}</p>
            <p className="text-sm">
              {formatDate(f.date, lang)}
              {f.startTime ? ` · ${formatTime(f.startTime, lang)}` : ""}
              {f.endTime ? ` – ${formatTime(f.endTime, lang)}` : ""}
            </p>
            {f.venueName ? <p className="mt-1 font-medium">{f.venueName}</p> : null}
            {f.address ? <p className="text-sm text-muted">{f.address}</p> : null}
            {f.dressCode ? (
              <p className="mt-1 text-sm">
                {t.dressCode}: {f.dressCode}
              </p>
            ) : null}
            {f.mapUrl ? (
              <a
                href={f.mapUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="mt-2 inline-block text-sm font-medium text-maroon underline"
              >
                {t.map}
              </a>
            ) : null}
          </article>
        ))}
        {functions.length ? (
          <a
            href={`/i/${token}/calendar.ics`}
            className="self-start text-sm font-medium text-maroon underline"
          >
            {t.calendar}
          </a>
        ) : null}
      </section>

      {functions.length ? (
        <section className="flex flex-col gap-3">
          <h2 className="text-lg font-semibold">{t.willYouJoin}</h2>
          {event.rsvpDeadline ? (
            <p className="text-sm text-muted">
              {open ? `${t.replyBy} ${formatDate(event.rsvpDeadline, lang)}` : t.closed}
            </p>
          ) : null}
          {open ? (
            <RsvpForm
              functions={functions.map((f) => ({ id: f.id, name: localizedFunctionName(f, lang) }))}
              initial={initial}
              initialNote={answers[0]?.note ?? ""}
              defaultAdults={household.adults ?? 2}
              t={t}
              lang={lang}
              submit={submit}
            />
          ) : null}
        </section>
      ) : null}

      {event.hostPhone ? (
        <a
          href={whatsappLink(event.hostPhone, `${t.dear} ${hosts || couple}, `)}
          target="_blank"
          rel="noopener noreferrer"
          className="rounded-lg border border-line bg-card px-4 py-3 text-center text-sm font-medium"
        >
          {t.messageFamily}
        </a>
      ) : null}

      <footer className="border-t border-line pt-4 text-center text-xs text-muted">{t.privacy}</footer>
    </main>
  );
}
