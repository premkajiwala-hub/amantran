import Link from "next/link";
import { requireEvent } from "@/lib/dal";
import { EventNav } from "./event-nav";

export default async function EventLayout({ children, params }: LayoutProps<"/events/[id]">) {
  const { id } = await params;
  const { event } = await requireEvent(id);
  return (
    <div>
      <div className="mb-4">
        <Link href="/events" className="text-sm text-muted hover:text-ink">
          ← All weddings
        </Link>
        <p className="mt-1 text-2xl font-semibold text-maroon">{event.coupleNames}</p>
      </div>
      <EventNav eventId={id} />
      <div className="mt-6">{children}</div>
    </div>
  );
}
