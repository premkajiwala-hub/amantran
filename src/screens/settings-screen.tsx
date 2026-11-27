import { useState } from "react";
import { Button, Card, Field, Notice, inputClass } from "@/components/ui";
import { getPilotCode, setPilotCode } from "@/lib/api";

export function SettingsScreen({
  onClose,
  onPhoneCheck,
  onStartOver,
}: {
  onClose: () => void;
  onPhoneCheck: () => void;
  onStartOver: () => Promise<void>;
}) {
  const [code, setCode] = useState(getPilotCode());
  const [saved, setSaved] = useState(false);

  return (
    <main className="mx-auto flex min-h-screen max-w-xl flex-col gap-4 px-4 pb-8 pt-[max(12px,env(safe-area-inset-top))]">
      <header className="flex items-center justify-between py-2">
        <h1 className="text-lg font-semibold">Settings</h1>
        <Button variant="ghost" onClick={onClose}>
          Done
        </Button>
      </header>

      <Card className="flex flex-col gap-3">
        <Field label="Pilot code" hint="Needed for Amantran to read cards. Ask whoever shared the app with you.">
          <input
            value={code}
            onChange={(e) => {
              setCode(e.target.value);
              setSaved(false);
            }}
            className={inputClass}
          />
        </Field>
        <Button
          variant="secondary"
          onClick={() => {
            setPilotCode(code);
            setSaved(true);
          }}
        >
          Save code
        </Button>
        {saved ? <Notice tone="good">Saved.</Notice> : null}
      </Card>

      <Card className="flex flex-col gap-2">
        <h2 className="font-semibold">This phone</h2>
        <p className="text-sm text-muted">Check that contacts load and that WhatsApp opens with a card attached.</p>
        <Button variant="secondary" onClick={onPhoneCheck}>
          Check this phone
        </Button>
      </Card>

      <Card className="flex flex-col gap-2">
        <h2 className="font-semibold">Start a new invitation</h2>
        <p className="text-sm text-muted">
          Deletes this card, its guest list and the sending progress from this phone. This can't be undone.
        </p>
        <Button
          variant="danger"
          onClick={() => {
            if (confirm("Delete this invitation and its guest list from this phone?")) void onStartOver();
          }}
        >
          Delete and start over
        </Button>
      </Card>

      <p className="text-center text-xs text-muted">
        Your contacts and guest list stay on this phone. Only the card image is sent to Amantran's server to be read.
        Messages are always sent by you, from your own WhatsApp.
      </p>
    </main>
  );
}
