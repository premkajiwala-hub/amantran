import type { eventFunctions, events, guestGroups, households, messageTemplates } from "@/db/schema";
import { localizedFunctionName } from "./card-text";
import { effectiveLanguage, formalLineFor, greetingFor } from "./household-text";
import { formatDate } from "./i18n";
import type { Lang } from "./langs";
import { DEFAULT_TEMPLATES, renderMessage, type MessageVars } from "./templates";

type EventRow = typeof events.$inferSelect;
type GroupRow = typeof guestGroups.$inferSelect;
type HouseholdRow = typeof households.$inferSelect;
type FunctionRow = typeof eventFunctions.$inferSelect;
type TemplateRow = typeof messageTemplates.$inferSelect;

export function coupleFor(event: EventRow, lang: Lang): string {
  return (lang !== "en" && event.localized[lang]?.coupleNames) || event.coupleNames;
}

export function hostsFor(event: EventRow, lang: Lang): string {
  return (lang !== "en" && event.localized[lang]?.hostLine) || event.hostLine;
}

export function templateFor(templates: TemplateRow[], lang: Lang, groupId: string | null): string {
  return (
    templates.find((t) => t.language === lang && t.groupId === groupId && groupId)?.body ??
    templates.find((t) => t.language === lang && !t.groupId)?.body ??
    DEFAULT_TEMPLATES[lang]
  );
}

export type MessageContext = {
  event: EventRow;
  groups: GroupRow[];
  functions: FunctionRow[];
  templates: TemplateRow[];
  baseUrl: string;
};

/** Everything a household's card, page and message need, in its language. */
export function householdContent(
  h: HouseholdRow,
  invitedFunctionIds: string[],
  ctx: MessageContext,
) {
  const group = ctx.groups.find((g) => g.id === h.groupId) ?? null;
  const lang = effectiveLanguage(h, group, ctx.event.defaultLanguage);
  const invited = new Set(invitedFunctionIds);
  const fns = ctx.functions.filter((f) => invited.has(f.id));
  const first = fns[0] ?? ctx.functions[0];
  const formalLine = formalLineFor(h, group, lang);
  const vars: MessageVars = {
    greeting_name: greetingFor(h, group, lang),
    formal_line: formalLine,
    couple: coupleFor(ctx.event, lang),
    hosts: hostsFor(ctx.event, lang),
    functions: fns.map((f) => localizedFunctionName(f, lang)).join(", "),
    first_date: first ? formatDate(first.date, lang) : "",
    invite_link: `${ctx.baseUrl}/i/${h.inviteToken}`,
  };
  return {
    lang,
    formalLine,
    functionNames: fns.map((f) => localizedFunctionName(f, lang)),
    vars,
    message: renderMessage(templateFor(ctx.templates, lang, h.groupId), vars),
  };
}
