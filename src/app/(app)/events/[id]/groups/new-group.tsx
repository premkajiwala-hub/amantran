"use client";

import { useState } from "react";
import type { Lang } from "@/db/schema";
import { Button, Card } from "@/components/ui";
import type { GroupInputValue } from "./actions";
import { GroupEditor } from "./group-editor";

export function NewGroup({
  functions,
  eventLanguage,
  save,
}: {
  functions: { id: string; name: string }[];
  eventLanguage: Lang;
  save: (groupId: string | null, input: GroupInputValue) => Promise<{ error?: string }>;
}) {
  const [open, setOpen] = useState(false);
  const [key, setKey] = useState(0);
  if (!open) {
    return (
      <Card className="flex items-center justify-center">
        <Button variant="secondary" onClick={() => setOpen(true)}>
          Add a group
        </Button>
      </Card>
    );
  }
  return (
    <GroupEditor
      key={key}
      group={{
        id: null,
        name: "New group",
        nameStyle: "formal",
        customPattern: null,
        language: null,
        sendPriority: 100,
        defaultFunctionIds: functions.map((f) => f.id),
        members: 0,
      }}
      functions={functions}
      eventLanguage={eventLanguage}
      save={save}
      onDone={() => {
        setOpen(false);
        setKey((k) => k + 1);
      }}
    />
  );
}
