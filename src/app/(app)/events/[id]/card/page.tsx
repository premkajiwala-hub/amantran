import type { Metadata } from "next";
import { asc, eq } from "drizzle-orm";
import { PageHeader } from "@/components/ui";
import { cardTemplates, eventFunctions, guestGroups, households, invitations, type CardSlot } from "@/db/schema";
import { requireEvent } from "@/lib/dal";
import { effectiveLanguage, formalLineFor } from "@/lib/household-text";
import { formatDate } from "@/lib/i18n";
import { localizedFunctionName, type CardHousehold } from "@/lib/card-text";
import { markStressChecked, saveCardSlots, uploadCardImage } from "./actions";
import { CardDesigner } from "./card-designer";

export const metadata: Metadata = { title: "Card" };

export default async function CardPage({ params }: PageProps<"/events/[id]/card">) {
  const { id } = await params;
  const { event, db } = await requireEvent(id);

  const [[template], groups, fns, hs, invites] = await Promise.all([
    db.select().from(cardTemplates).where(eq(cardTemplates.eventId, id)),
    db.select().from(guestGroups).where(eq(guestGroups.eventId, id)),
    db
      .select()
      .from(eventFunctions)
      .where(eq(eventFunctions.eventId, id))
      .orderBy(asc(eventFunctions.date), asc(eventFunctions.startTime)),
    db.select().from(households).where(eq(households.eventId, id)).orderBy(asc(households.rawName)).limit(500),
    db
      .select({ householdId: invitations.householdId, functionId: invitations.functionId })
      .from(invitations)
      .innerJoin(households, eq(households.id, invitations.householdId))
      .where(eq(households.eventId, id)),
  ]);

  const previews: (CardHousehold & { id: string; label: string })[] = hs.map((h) => {
    const group = groups.find((g) => g.id === h.groupId) ?? null;
    const lang = effectiveLanguage(h, group, event.defaultLanguage);
    const invited = new Set(invites.filter((i) => i.householdId === h.id).map((i) => i.functionId));
    const line = formalLineFor(h, group, lang);
    return {
      id: h.id,
      label: line || h.rawName,
      formalLine: line,
      lang,
      functionNames: fns.filter((f) => invited.has(f.id)).map((f) => localizedFunctionName(f, lang)),
    };
  });
  // The longest real name is the hardest case on this card.
  const longest = [...previews].sort((a, b) => b.formalLine.length - a.formalLine.length)[0];

  const lang = event.defaultLanguage;
  const localized = lang === "en" ? undefined : event.localized[lang];
  const starter = {
    lang,
    coupleNames: localized?.coupleNames || event.coupleNames,
    hostLine: localized?.hostLine || event.hostLine,
    dateText: fns[0] ? formatDate(fns[0].date, lang) : "",
  };

  async function upload(formData: FormData, slots?: CardSlot[]) {
    "use server";
    return uploadCardImage(id, formData, slots);
  }
  async function save(slots: CardSlot[]) {
    "use server";
    return saveCardSlots(id, slots);
  }
  async function checked() {
    "use server";
    return markStressChecked(id);
  }

  return (
    <>
      <PageHeader
        title="Invitation card"
        description="Upload your card with an empty space for the guest's name, then draw the name box. Names shrink to fit automatically."
      />
      <CardDesigner
        template={
          template?.imageBlobId
            ? {
                imageUrl: `/files/${template.imageBlobId}`,
                width: template.width,
                height: template.height,
                slots: template.slots,
                stressChecked: Boolean(template.stressCheckedAt),
              }
            : null
        }
        previews={previews}
        longest={longest ?? null}
        starter={starter}
        upload={upload}
        save={save}
        markChecked={checked}
      />
    </>
  );
}
