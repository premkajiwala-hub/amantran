import { useMemo, useState } from "react";
import { BottomBar, Button, Card, Directions, inputClass } from "@/components/ui";
import { functionWhen } from "@/lib/guest-card";
import type { Guest } from "@/lib/types";
import { useProject } from "@/state";

export function FunctionsScreen({ onNext }: { onNext: () => void }) {
  const { project, update } = useProject();
  const [query, setQuery] = useState("");
  const extras = project.slots.filter((s) => s.kind === "extra");
  const fns = project.functions;

  const shown = useMemo(() => {
    const q = query.trim().toLowerCase();
    return q ? project.guests.filter((g) => g.name.toLowerCase().includes(q)) : project.guests;
  }, [project.guests, query]);

  const setGuest = (id: string, fn: (g: Guest) => Guest) =>
    update((p) => ({ ...p, guests: p.guests.map((g) => (g.id === id ? fn(g) : g)) }));

  const setForShown = (functionId: string, invited: boolean) => {
    const ids = new Set(shown.map((g) => g.id));
    update((p) => ({
      ...p,
      guests: p.guests.map((g) =>
        ids.has(g.id)
          ? {
              ...g,
              functionIds: invited
                ? [...new Set([...g.functionIds, functionId])]
                : g.functionIds.filter((f) => f !== functionId),
            }
          : g,
      ),
    }));
  };

  if (fns.length === 0 && extras.length === 0) {
    return (
      <>
        <Directions title="Functions">
          No functions were found on your card, so every guest gets the same card. You can add functions on the Card
          step if you want to invite people to different ones.
        </Directions>
        <BottomBar>
          <Button className="w-full" onClick={onNext}>
            Next: the message
          </Button>
        </BottomBar>
      </>
    );
  }

  return (
    <>
      <Directions title="Who's invited to what">
        Everyone is invited to every function on the card. Untick a function for guests who aren't invited to it
        {extras.length ? ", and fill in the card's other blanks where a guest needs something different" : ""}.
      </Directions>

      {fns.length ? (
        <Card className="mb-3 flex flex-col gap-2">
          <p className="text-sm font-medium">For {query ? "the guests shown" : "everyone"}:</p>
          {fns.map((f) => {
            const all = shown.length > 0 && shown.every((g) => g.functionIds.includes(f.id));
            return (
              <div key={f.id} className="flex items-center justify-between gap-2 text-sm">
                <span className="min-w-0">
                  <span className="font-medium">{f.name || "Unnamed function"}</span>
                  <span className="block truncate text-xs text-muted">{functionWhen(f, "en")}</span>
                </span>
                <Button variant="secondary" className="min-h-9 shrink-0" onClick={() => setForShown(f.id, !all)}>
                  {all ? "Untick all" : "Tick all"}
                </Button>
              </div>
            );
          })}
        </Card>
      ) : null}

      <input
        value={query}
        onChange={(e) => setQuery(e.target.value)}
        placeholder="Search guests"
        className={`${inputClass} mb-3`}
      />

      <ul className="flex flex-col gap-2">
        {shown.map((g) => (
          <li key={g.id} className="rounded-2xl border border-line bg-card p-3">
            <p className="mb-2 font-medium">{g.name || g.contactName}</p>
            {fns.length ? (
              <div className="flex flex-wrap gap-1.5">
                {fns.map((f) => {
                  const on = g.functionIds.includes(f.id);
                  return (
                    <button
                      key={f.id}
                      aria-pressed={on}
                      onClick={() =>
                        setGuest(g.id, (x) => ({
                          ...x,
                          functionIds: on ? x.functionIds.filter((id) => id !== f.id) : [...x.functionIds, f.id],
                        }))
                      }
                      className={`rounded-full border px-3 py-1.5 text-xs ${
                        on ? "border-maroon bg-maroon text-white" : "border-line text-muted line-through"
                      }`}
                    >
                      {f.name || "Function"}
                    </button>
                  );
                })}
              </div>
            ) : null}
            {extras.map((s) => (
              <label key={s.id} className="mt-2 flex items-center gap-2 text-sm">
                <span className="shrink-0 text-muted">{s.label}</span>
                <input
                  value={g.extras[s.id] ?? s.defaultValue ?? ""}
                  onChange={(e) => setGuest(g.id, (x) => ({ ...x, extras: { ...x.extras, [s.id]: e.target.value } }))}
                  className={`${inputClass} min-h-9`}
                />
              </label>
            ))}
            {fns.length && g.functionIds.length === 0 ? (
              <p className="mt-2 text-xs text-alert">Not invited to any function. Remove them on the Names step if that's right.</p>
            ) : null}
          </li>
        ))}
      </ul>

      <BottomBar>
        <Button className="w-full" onClick={onNext}>
          Next: the message
        </Button>
      </BottomBar>
    </>
  );
}
