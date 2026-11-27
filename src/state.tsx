import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from "react";
import { loadImage } from "@/lib/card-render";
import { loadCardImage, loadProject, saveProject } from "@/lib/storage";
import type { Project } from "@/lib/types";

type Ctx = {
  project: Project;
  update: (fn: (p: Project) => Project) => void;
  /** The card image, ready to draw on a canvas. Null until loaded or when there's no card. */
  cardImage: HTMLImageElement | null;
  cardUrl: string | null;
};

const ProjectContext = createContext<Ctx | null>(null);

export function useProject(): Ctx {
  const ctx = useContext(ProjectContext);
  if (!ctx) throw new Error("useProject outside ProjectProvider");
  return ctx;
}

/** Holds the current invitation and saves every change to the phone shortly after it's made. */
export function ProjectProvider({ initial, children }: { initial: Project; children: ReactNode }) {
  const [project, setProject] = useState(initial);
  const [cardImage, setCardImage] = useState<HTMLImageElement | null>(null);
  const [cardUrl, setCardUrl] = useState<string | null>(null);
  const saveTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const update = useCallback((fn: (p: Project) => Project) => {
    setProject((p) => {
      const next = fn(p);
      if (saveTimer.current) clearTimeout(saveTimer.current);
      saveTimer.current = setTimeout(() => void saveProject(next), 250);
      return next;
    });
  }, []);

  const imageKey = project.card?.imageKey ?? null;
  useEffect(() => {
    if (!imageKey) return;
    let url: string | null = null;
    let alive = true;
    loadCardImage(imageKey).then(async (blob) => {
      if (!blob || !alive) return;
      url = URL.createObjectURL(blob);
      const img = await loadImage(url);
      if (!alive) return;
      setCardUrl(url);
      setCardImage(img);
    });
    return () => {
      alive = false;
      if (url) URL.revokeObjectURL(url);
      setCardImage(null);
      setCardUrl(null);
    };
  }, [imageKey]);

  return (
    <ProjectContext.Provider value={{ project, update, cardImage, cardUrl }}>{children}</ProjectContext.Provider>
  );
}

export async function loadInitialProject(): Promise<Project | null> {
  return loadProject();
}
