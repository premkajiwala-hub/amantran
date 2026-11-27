"use client";

import { useState, useTransition } from "react";
import { Button, Card, inputClass } from "@/components/ui";

export function DeleteEvent({
  coupleNames,
  deletionDate,
  remove,
}: {
  coupleNames: string;
  deletionDate: string | null;
  remove: (confirmText: string) => Promise<{ error?: string }>;
}) {
  const [text, setText] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [pending, startTransition] = useTransition();
  return (
    <Card className="border-alert/40">
      <h2 className="font-semibold text-alert">Delete guest data</h2>
      <p className="mt-1 text-sm text-muted">
        {deletionDate
          ? `Everything for this wedding (guests, numbers, cards and RSVPs) is deleted automatically on ${deletionDate}, 30 days after the last function.`
          : "Everything for this wedding is deleted automatically 30 days after its last function."}{" "}
        You can delete it now instead. This can&apos;t be undone.
      </p>
      <div className="mt-3 flex flex-wrap items-center gap-2">
        <input
          aria-label="Type the couple's names to confirm"
          value={text}
          onChange={(e) => setText(e.target.value)}
          placeholder={`Type “${coupleNames}” to confirm`}
          className={`${inputClass} max-w-xs`}
        />
        <Button
          variant="danger"
          disabled={pending || text.trim() !== coupleNames.trim()}
          onClick={() =>
            startTransition(async () => {
              const r = await remove(text);
              if (r?.error) setError(r.error);
            })
          }
        >
          Delete everything now
        </Button>
        {error ? <span className="text-sm text-alert">{error}</span> : null}
      </div>
    </Card>
  );
}
