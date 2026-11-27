import type { eventFunctions, events } from "@/db/schema";

export { LANGS } from "@/lib/langs";
export type EventRow = typeof events.$inferSelect;
export type FunctionRow = typeof eventFunctions.$inferSelect;
