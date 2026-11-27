import { useState } from "react";
import { PhoneCheck } from "@/screens/phone-check";

export function App() {
  const [checking, setChecking] = useState(false);
  if (checking) return <PhoneCheck onClose={() => setChecking(false)} />;
  return (
    <main className="mx-auto flex min-h-screen max-w-md flex-col items-center justify-center gap-3 p-6 text-center">
      <p className="text-3xl font-semibold text-maroon">Amantran</p>
      <p className="text-sm text-muted">Your card, your guests, one tap each.</p>
      <button onClick={() => setChecking(true)} className="rounded-lg border border-line px-4 py-2 text-sm">
        Check this phone
      </button>
    </main>
  );
}
