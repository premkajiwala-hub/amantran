import type { CardSlot } from "@/db/schema";
import type { Lang } from "./langs";

export type CardHousehold = {
  formalLine: string;
  functionNames: string[];
  lang: Lang;
};

/** The text drawn in each slot for one household. */
export function slotTexts(slots: CardSlot[], h: CardHousehold): Record<string, string> {
  const texts: Record<string, string> = {};
  for (const slot of slots) {
    if (slot.kind === "name") {
      const prefix = slot.prefix[h.lang]?.trim();
      texts[slot.id] = prefix ? `${prefix} ${h.formalLine}` : h.formalLine;
    } else {
      texts[slot.id] = h.functionNames.join(" • ");
    }
  }
  return texts;
}

export function localizedFunctionName(
  f: { name: string; localizedNames: Partial<Record<"hi" | "gu", string>> },
  lang: Lang,
): string {
  return lang === "en" ? f.name : (f.localizedNames[lang] ?? f.name);
}

/** Hard cases every card is checked against before sending. */
export const STRESS_SAMPLES: { label: string; household: CardHousehold }[] = [
  {
    label: "Gujarati",
    household: { formalLine: "શ્રી રાજેશભાઈ મહેન્દ્રભાઈ પટેલ અને પરિવાર", functionNames: ["મહેંદી", "શુભ લગ્ન"], lang: "gu" },
  },
  {
    label: "Hindi",
    household: { formalLine: "श्री राजेशभाई महेंद्रभाई पटेल एवं परिवार", functionNames: ["मेहंदी", "शुभ विवाह"], lang: "hi" },
  },
  {
    label: "Long English",
    household: {
      formalLine: "Dr. Shrimati Kokilaben Rameshchandra Bhattacharya & Family",
      functionNames: ["Mehendi", "Sangeet", "Wedding", "Reception"],
      lang: "en",
    },
  },
  {
    label: "Short",
    household: { formalLine: "Raj", functionNames: ["Wedding"], lang: "en" },
  },
];
