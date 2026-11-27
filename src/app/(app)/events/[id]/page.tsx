import type { Metadata } from "next";
import Link from "next/link";
import { getEventProgress } from "@/lib/progress";
import { requireEvent } from "@/lib/dal";
import { Badge, Card } from "@/components/ui";

export const metadata: Metadata = { title: "Overview" };

export default async function EventOverview({ params }: PageProps<"/events/[id]">) {
  const { id } = await params;
  const { db } = await requireEvent(id);
  const steps = await getEventProgress(db, id);

  return (
    <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
      {steps.map((s) => (
        <Link key={s.path} href={`/events/${id}${s.path}`}>
          <Card className="h-full transition-colors hover:border-maroon">
            <div className="flex items-start justify-between gap-2">
              <p className="font-semibold">{s.title}</p>
              <Badge tone={s.done ? "good" : s.warning ? "warn" : "neutral"}>
                {s.done ? "Done" : s.warning ? "Needs attention" : "To do"}
              </Badge>
            </div>
            <p className="mt-2 text-sm text-muted">{s.detail}</p>
          </Card>
        </Link>
      ))}
    </div>
  );
}
