"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

const STEPS = [
  { path: "", label: "Overview" },
  { path: "/setup", label: "1. Event" },
  { path: "/guests", label: "2. Guests" },
  { path: "/names", label: "3. Names" },
  { path: "/groups", label: "4. Groups" },
  { path: "/card", label: "5. Card" },
  { path: "/messages", label: "6. Messages" },
  { path: "/review", label: "7. Review" },
  { path: "/send", label: "8. Send" },
  { path: "/rsvps", label: "RSVPs" },
];

export function EventNav({ eventId }: { eventId: string }) {
  const pathname = usePathname();
  const base = `/events/${eventId}`;
  return (
    <nav className="-mx-4 overflow-x-auto px-4" aria-label="Wedding steps">
      <ul className="flex min-w-max gap-1 border-b border-line">
        {STEPS.map((s) => {
          const href = base + s.path;
          const active = s.path === "" ? pathname === base : pathname.startsWith(href);
          return (
            <li key={s.path}>
              <Link
                href={href}
                aria-current={active ? "page" : undefined}
                className={`block whitespace-nowrap border-b-2 px-3 py-2 text-sm ${
                  active
                    ? "border-maroon font-medium text-maroon"
                    : "border-transparent text-muted hover:text-ink"
                }`}
              >
                {s.label}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
