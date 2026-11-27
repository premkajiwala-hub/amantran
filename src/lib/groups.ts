import type { NameStyle } from "@/db/schema";

export const DEFAULT_GROUPS: { name: string; nameStyle: NameStyle; sendPriority: number }[] = [
  { name: "Close family", nameStyle: "formal", sendPriority: 10 },
  { name: "Elders", nameStyle: "formal", sendPriority: 20 },
  { name: "Relatives", nameStyle: "formal", sendPriority: 30 },
  { name: "Friends", nameStyle: "friendly", sendPriority: 40 },
  { name: "Colleagues", nameStyle: "formal", sendPriority: 50 },
  { name: "Neighbours", nameStyle: "formal", sendPriority: 60 },
];
