import { del, get, set } from "idb-keyval";
import type { Project } from "./types";

/** Everything is stored on the phone, in the app's own storage. */
const PROJECT_KEY = "amantran.project";

export async function loadProject(): Promise<Project | null> {
  try {
    const p = await get<Project>(PROJECT_KEY);
    return p?.version === 1 ? p : null;
  } catch {
    return null;
  }
}

export async function saveProject(project: Project): Promise<void> {
  await set(PROJECT_KEY, project);
}

export async function saveCardImage(key: string, blob: Blob): Promise<void> {
  await set(key, blob);
}

export async function loadCardImage(key: string): Promise<Blob | null> {
  return (await get<Blob>(key)) ?? null;
}

export async function deleteProjectData(project: Project | null): Promise<void> {
  if (project?.card) await del(project.card.imageKey);
  await del(PROJECT_KEY);
}
