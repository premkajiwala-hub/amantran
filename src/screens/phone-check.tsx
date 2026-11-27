import { useEffect, useState } from "react";
import { Amantran, errorCode, isNativeApp, type WhatsAppPackage } from "@/native/amantran";
import { checkPhone } from "@/lib/phone";

/** Draws a small test card so sharing can be checked before a real card exists. */
function testCard(name: string): string {
  const canvas = document.createElement("canvas");
  canvas.width = 800;
  canvas.height = 1000;
  const ctx = canvas.getContext("2d")!;
  ctx.fillStyle = "#fff8ec";
  ctx.fillRect(0, 0, 800, 1000);
  ctx.strokeStyle = "#8b1e2d";
  ctx.lineWidth = 16;
  ctx.strokeRect(30, 30, 740, 940);
  ctx.fillStyle = "#8b1e2d";
  ctx.textAlign = "center";
  ctx.font = "600 56px 'Noto Sans'";
  ctx.fillText("Amantran test card", 400, 300);
  ctx.font = "400 44px 'Noto Sans'";
  ctx.fillText(name || "Dear guest", 400, 450);
  ctx.font = "400 30px 'Noto Sans'";
  ctx.fillText("If you see this photo with a caption,", 400, 650);
  ctx.fillText("sending works on this phone.", 400, 700);
  return canvas.toDataURL("image/jpeg", 0.85);
}

export function PhoneCheck({ onClose }: { onClose: () => void }) {
  const [status, setStatus] = useState<{ whatsapp: boolean; business: boolean } | null>(null);
  const [contacts, setContacts] = useState<string | null>(null);
  const [number, setNumber] = useState("");
  const [pkg, setPkg] = useState<WhatsAppPackage>("com.whatsapp");
  const [message, setMessage] = useState<string | null>(null);

  useEffect(() => {
    Amantran.whatsappStatus().then(setStatus, () => setStatus(null));
  }, []);

  async function readContacts() {
    setContacts("Reading…");
    try {
      const r = await Amantran.getContacts();
      const onWa = r.contacts.filter((c) => c.whatsapp).length;
      setContacts(
        `${r.contacts.length} contacts with numbers; ${
          r.whatsappInfoAvailable ? `${onWa} marked as on WhatsApp` : "WhatsApp marks not available on this phone"
        }.`,
      );
    } catch (e) {
      setContacts(errorCode(e) === "permission_denied" ? "Permission was not given." : `Failed: ${String(e)}`);
    }
  }

  async function send(direct: boolean) {
    setMessage(null);
    const check = checkPhone(number);
    if (direct && !check.e164) {
      setMessage("Type a valid number first.");
      return;
    }
    try {
      await Amantran.shareToWhatsApp({
        imageBase64: testCard(number),
        text: "This is an Amantran test. The card photo should be attached with this caption.",
        phone: check.e164?.replace("+", ""),
        package: pkg,
        direct,
      });
    } catch (e) {
      setMessage(errorCode(e) === "not_installed" ? "That WhatsApp isn't installed." : `Failed: ${String(e)}`);
    }
  }

  return (
    <main className="mx-auto flex min-h-screen max-w-md flex-col gap-5 p-5">
      <header className="flex items-center justify-between">
        <h1 className="text-xl font-semibold text-maroon">Check this phone</h1>
        <button onClick={onClose} className="text-sm text-muted">
          Close
        </button>
      </header>
      {!isNativeApp ? (
        <p className="rounded-lg bg-saffron-soft p-3 text-sm">
          You're in a browser: contacts are samples and only the text can be sent. Install the app on an
          Android phone for the real check.
        </p>
      ) : null}

      <section className="rounded-xl border border-line bg-card p-4 text-sm">
        <h2 className="mb-2 font-semibold">1. WhatsApp</h2>
        {status ? (
          <p>
            WhatsApp: {status.whatsapp ? "installed" : "not found"} · WhatsApp Business:{" "}
            {status.business ? "installed" : "not found"}
          </p>
        ) : (
          <p className="text-muted">Checking…</p>
        )}
        {status?.whatsapp && status.business ? (
          <label className="mt-2 flex items-center gap-2">
            Send with
            <select
              value={pkg}
              onChange={(e) => setPkg(e.target.value as WhatsAppPackage)}
              className="rounded border border-line px-2 py-1"
            >
              <option value="com.whatsapp">WhatsApp</option>
              <option value="com.whatsapp.w4b">WhatsApp Business</option>
            </select>
          </label>
        ) : null}
      </section>

      <section className="rounded-xl border border-line bg-card p-4 text-sm">
        <h2 className="mb-2 font-semibold">2. Contacts</h2>
        <button onClick={readContacts} className="rounded-lg bg-maroon px-4 py-2 font-medium text-white">
          Read my contacts
        </button>
        {contacts ? <p className="mt-2">{contacts}</p> : null}
      </section>

      <section className="rounded-xl border border-line bg-card p-4 text-sm">
        <h2 className="mb-2 font-semibold">3. Send a test card to yourself</h2>
        <input
          value={number}
          onChange={(e) => setNumber(e.target.value)}
          placeholder="Your WhatsApp number"
          inputMode="tel"
          className="mb-3 w-full rounded-lg border border-line px-3 py-2"
        />
        <div className="flex flex-col gap-2">
          <button onClick={() => send(true)} className="rounded-lg bg-maroon px-4 py-2 font-medium text-white">
            Open my chat with the test card
          </button>
          <button onClick={() => send(false)} className="rounded-lg border border-line px-4 py-2">
            Backup: let WhatsApp ask which chat
          </button>
        </div>
        <p className="mt-3 text-muted">
          Expected: WhatsApp opens on your own chat with the test card attached and the caption filled in. Tap
          Send to finish.
        </p>
        {message ? <p className="mt-2 text-alert">{message}</p> : null}
      </section>
    </main>
  );
}
