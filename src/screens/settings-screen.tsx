import { useState } from "react";
import { Button, Card, Field, Notice, inputClass } from "@/components/ui";
import { ApiError, callApi, getApiBase, getPilotCode, setApiBase, setPilotCode } from "@/lib/api";

export function SettingsScreen({
  onClose,
  onPhoneCheck,
  onStartOver,
}: {
  onClose: () => void;
  onPhoneCheck: () => void;
  onStartOver: () => Promise<void>;
}) {
  const [base, setBase] = useState(getApiBase());
  const [code, setCode] = useState(getPilotCode());
  const [result, setResult] = useState<{ tone: "good" | "bad"; text: string } | null>(null);
  const [testing, setTesting] = useState(false);

  async function saveAndTest() {
    setApiBase(base);
    setPilotCode(code);
    setTesting(true);
    setResult(null);
    try {
      await callApi("ping", {});
      setResult({ tone: "good", text: "Saved. Card reading is ready." });
    } catch (e) {
      setResult({ tone: "bad", text: e instanceof ApiError ? e.message : "Couldn't reach the server." });
    } finally {
      setTesting(false);
    }
  }

  return (
    <main className="mx-auto flex min-h-screen max-w-xl flex-col gap-4 px-4 pb-8 pt-[max(12px,env(safe-area-inset-top))]">
      <header className="flex items-center justify-between py-2">
        <h1 className="text-lg font-semibold">Settings</h1>
        <Button variant="ghost" onClick={onClose}>
          Done
        </Button>
      </header>

      <Card className="flex flex-col gap-3">
        <h2 className="font-semibold">Card reading</h2>
        <Field label="Server address" hint="Your Vercel address, e.g. https://amantran-xyz.vercel.app">
          <input
            value={base}
            onChange={(e) => setBase(e.target.value)}
            inputMode="url"
            autoCapitalize="off"
            autoCorrect="off"
            placeholder="https://…vercel.app"
            className={inputClass}
          />
        </Field>
        <Field label="Pilot code" hint="The code you chose when setting up the server.">
          <input
            value={code}
            onChange={(e) => setCode(e.target.value)}
            autoCapitalize="off"
            autoCorrect="off"
            className={inputClass}
          />
        </Field>
        <Button variant="secondary" onClick={() => void saveAndTest()} disabled={testing}>
          {testing ? "Checking…" : "Save and test"}
        </Button>
        {result ? <Notice tone={result.tone}>{result.text}</Notice> : null}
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
