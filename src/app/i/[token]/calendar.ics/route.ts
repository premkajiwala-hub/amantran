import { localizedFunctionName } from "@/lib/card-text";
import { coupleFor } from "@/lib/household-message";
import { buildIcs } from "@/lib/ics";
import { loadInvitation } from "@/lib/invitation";
import { appUrl } from "@/lib/url";

export async function GET(_request: Request, { params }: RouteContext<"/i/[token]/calendar.ics">) {
  const { token } = await params;
  const base = await appUrl();
  const inv = await loadInvitation(token, base);
  if (!inv) return new Response("Not found", { status: 404 });
  const couple = coupleFor(inv.event, inv.lang);
  const body = buildIcs(
    inv.functions.map((f) => ({
      uid: `${f.id}-${token}@amantran`,
      title: `${localizedFunctionName(f, inv.lang)} · ${couple}`,
      date: f.date,
      startTime: f.startTime,
      endTime: f.endTime,
      location: [f.venueName, f.address].filter(Boolean).join(", "),
      description: `${base}/i/${token}`,
    })),
    inv.event.timezone,
    new Date(),
  );
  return new Response(body, {
    headers: {
      "Content-Type": "text/calendar; charset=utf-8",
      "Content-Disposition": 'attachment; filename="invitation.ics"',
    },
  });
}
