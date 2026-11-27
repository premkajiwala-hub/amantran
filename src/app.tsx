import { useEffect, useState } from "react";
import { Button } from "@/components/ui";
import { newProject } from "@/lib/project";
import { deleteProjectData, saveProject } from "@/lib/storage";
import type { Project, StepId } from "@/lib/types";
import { CardScreen } from "@/screens/card-screen";
import { ContactsScreen } from "@/screens/contacts-screen";
import { FunctionsScreen } from "@/screens/functions-screen";
import { MessageScreen } from "@/screens/message-screen";
import { NamesScreen } from "@/screens/names-screen";
import { PhoneCheck } from "@/screens/phone-check";
import { SendScreen } from "@/screens/send-screen";
import { SettingsScreen } from "@/screens/settings-screen";
import { loadInitialProject, ProjectProvider, useProject } from "@/state";

const STEPS: { id: StepId; label: string }[] = [
  { id: "card", label: "Card" },
  { id: "contacts", label: "Guests" },
  { id: "names", label: "Names" },
  { id: "functions", label: "Functions" },
  { id: "message", label: "Message" },
  { id: "send", label: "Send" },
];

export function App() {
  const [initial, setInitial] = useState<Project | null | undefined>(undefined);
  const [resetKey, setResetKey] = useState(0);

  useEffect(() => {
    loadInitialProject().then(async (p) => {
      const project = p ?? newProject();
      if (!p) await saveProject(project);
      setInitial(project);
    });
  }, [resetKey]);

  if (initial === undefined) {
    return <p className="p-6 text-center text-sm text-muted">Loading…</p>;
  }
  return (
    <ProjectProvider key={initial?.id} initial={initial!}>
      <Shell
        onStartOver={async (project) => {
          await deleteProjectData(project);
          setInitial(undefined);
          setResetKey((k) => k + 1);
        }}
      />
    </ProjectProvider>
  );
}

function Shell({ onStartOver }: { onStartOver: (p: Project) => Promise<void> }) {
  const { project, update } = useProject();
  const [overlay, setOverlay] = useState<"settings" | "phone-check" | null>(null);
  const current = STEPS.findIndex((s) => s.id === project.step);
  const go = (step: StepId) => {
    update((p) => ({ ...p, step }));
    window.scrollTo({ top: 0 });
  };
  const next = () => go(STEPS[Math.min(STEPS.length - 1, current + 1)].id);

  if (overlay === "phone-check") return <PhoneCheck onClose={() => setOverlay("settings")} />;
  if (overlay === "settings") {
    return (
      <SettingsScreen
        onClose={() => setOverlay(null)}
        onPhoneCheck={() => setOverlay("phone-check")}
        onStartOver={async () => {
          await onStartOver(project);
        }}
      />
    );
  }

  // Later steps need a read card.
  const reachable = (i: number) => i === 0 || (project.cardRead && (i <= 1 || project.guests.length > 0));

  return (
    <div className="mx-auto flex min-h-screen max-w-xl flex-col px-4 pt-[max(12px,env(safe-area-inset-top))]">
      <header className="flex items-center justify-between py-2">
        <p className="text-lg font-semibold text-maroon">Amantran</p>
        <Button variant="ghost" className="min-h-9 px-3" onClick={() => setOverlay("settings")} aria-label="Settings">
          ⚙︎
        </Button>
      </header>
      <nav aria-label="Steps" className="-mx-4 mb-4 overflow-x-auto px-4">
        <ol className="flex min-w-max gap-1">
          {STEPS.map((s, i) => (
            <li key={s.id}>
              <button
                disabled={!reachable(i)}
                onClick={() => go(s.id)}
                aria-current={i === current ? "step" : undefined}
                className={`flex items-center gap-1 rounded-full px-3 py-1.5 text-xs font-medium ${
                  i === current
                    ? "bg-maroon text-white"
                    : i < current
                      ? "bg-maroon-soft text-maroon"
                      : "text-muted disabled:opacity-40"
                }`}
              >
                <span>{i + 1}</span>
                {s.label}
              </button>
            </li>
          ))}
        </ol>
      </nav>
      <main className="flex-1">
        {project.step === "card" ? <CardScreen onNext={next} /> : null}
        {project.step === "contacts" ? <ContactsScreen onNext={next} /> : null}
        {project.step === "names" ? <NamesScreen onNext={next} /> : null}
        {project.step === "functions" ? <FunctionsScreen onNext={next} /> : null}
        {project.step === "message" ? <MessageScreen onNext={next} /> : null}
        {project.step === "send" ? <SendScreen /> : null}
      </main>
    </div>
  );
}
