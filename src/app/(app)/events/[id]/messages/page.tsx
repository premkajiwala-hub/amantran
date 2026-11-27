import type { Metadata } from "next";
import Link from "next/link";
import { asc, eq } from "drizzle-orm";
import { Card, PageHeader } from "@/components/ui";
import { eventFunctions, guestGroups, households, invitations, messageTemplates } from "@/db/schema";
import { requireEvent } from "@/lib/dal";
import { householdContent } from "@/lib/household-message";
import { languageLabel } from "@/lib/i18n";
import { LANGS, type Lang } from "@/lib/langs";
import { DEFAULT_TEMPLATES } from "@/lib/templates";
import { appUrl } from "@/lib/url";
import { resetTemplate, saveTemplate } from "./actions";
import { MessageEditor, type PreviewHousehold } from "./message-editor";

export const metadata: Metadata = { title: "Messages" };

export default async function MessagesPage({
  params,
  searchParams,
}: PageProps<"/events/[id]/messages">) {
  const { id } = await params;
  const { lang: langParam } = await searchParams;
  const { event, db } = await requireEvent(id);

  const [groups, functions, templates, hs, invites, baseUrl] = await Promise.all([
    db.select().from(guestGroups).where(eq(guestGroups.eventId, id)).orderBy(asc(guestGroups.sendPriority)),
    db
      .select()
      .from(eventFunctions)
      .where(eq(eventFunctions.eventId, id))
      .orderBy(asc(eventFunctions.date), asc(eventFunctions.startTime)),
    db.select().from(messageTemplates).where(eq(messageTemplates.eventId, id)),
    db.select().from(households).where(eq(households.eventId, id)).orderBy(asc(households.rawName)),
    db
      .select({ householdId: invitations.householdId, functionId: invitations.functionId })
      .from(invitations)
      .innerJoin(households, eq(households.id, invitations.householdId))
      .where(eq(households.eventId, id)),
    appUrl(),
  ]);

  const ctx = { event, groups, functions, templates, baseUrl };
  const content = hs.map((h) => ({
    h,
    ...householdContent(
      h,
      invites.filter((i) => i.householdId === h.id).map((i) => i.functionId),
      ctx,
    ),
  }));
  const perLang = Object.fromEntries(LANGS.map((l) => [l, content.filter((c) => c.lang === l).length])) as Record<Lang, number>;

  const lang: Lang = LANGS.includes(langParam as Lang)
    ? (langParam as Lang)
    : event.defaultLanguage;
  const inLang = content.filter((c) => c.lang === lang);
  const toPreview = (list: typeof content): PreviewHousehold[] =>
    list.slice(0, 200).map((c) => ({ id: c.h.id, label: c.formalLine || c.h.rawName, vars: c.vars }));

  const main = templates.find((t) => t.language === lang && !t.groupId)?.body ?? null;
  const mainFallback = DEFAULT_TEMPLATES[lang];

  async function save(language: Lang, groupId: string | null, body: string) {
    "use server";
    return saveTemplate(id, { language, groupId, body });
  }
  async function reset(language: Lang, groupId: string | null) {
    "use server";
    return resetTemplate(id, language, groupId);
  }

  return (
    <>
      <PageHeader
        title="WhatsApp message"
        description="Each household gets this message in its language, with its own name and invitation link."
      />
      <div className="mb-4 flex flex-wrap gap-2">
        {LANGS.map((l) => (
          <Link
            key={l}
            href={`?lang=${l}`}
            className={`rounded-full border px-3 py-1 text-sm ${
              l === lang ? "border-maroon bg-maroon-soft text-maroon" : "border-line text-muted"
            }`}
          >
            {languageLabel(l)} · {perLang[l]} households
          </Link>
        ))}
      </div>
      <div className="flex flex-col gap-6">
        <Card>
          <MessageEditor
            key={`${lang}-main-${main ?? ""}`}
            title={`Main ${languageLabel(lang)} message`}
            lang={lang}
            custom={main}
            fallback={mainFallback}
            previews={toPreview(inLang)}
            save={save.bind(null, lang, null)}
            reset={reset.bind(null, lang, null)}
          />
        </Card>
        {groups.map((g) => {
          const custom = templates.find((t) => t.language === lang && t.groupId === g.id)?.body ?? null;
          const members = inLang.filter((c) => c.h.groupId === g.id);
          if (custom === null && members.length === 0) return null;
          return (
            <details key={g.id} className="rounded-xl border border-line bg-card p-5 shadow-sm" open={custom !== null}>
              <summary className="cursor-pointer font-medium">
                Different message for {g.name} ({members.length} in {languageLabel(lang)})
              </summary>
              <div className="mt-4">
                <MessageEditor
                  key={`${lang}-${g.id}-${custom ?? ""}`}
                  title={`${g.name}: ${languageLabel(lang)}`}
                  lang={lang}
                  custom={custom}
                  fallback={main ?? mainFallback}
                  previews={toPreview(members)}
                  save={save.bind(null, lang, g.id)}
                  reset={reset.bind(null, lang, g.id)}
                />
              </div>
            </details>
          );
        })}
      </div>
    </>
  );
}
