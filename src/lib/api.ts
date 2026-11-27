const BASE_KEY = "amantran.apiBase";
const CODE_KEY = "amantran.pilotCode";

function stored(key: string): string {
  try {
    return localStorage.getItem(key) ?? "";
  } catch {
    return "";
  }
}

function store(key: string, value: string): void {
  try {
    localStorage.setItem(key, value.trim());
  } catch {
    // Storage can be unavailable; the built-in value (if any) still works.
  }
}

/**
 * Where the card-reading server lives, e.g. https://amantran-xyz.vercel.app. Set in Settings or built
 * into the app; empty means the same site (local development).
 */
export function getApiBase(): string {
  return (stored(BASE_KEY) || import.meta.env.VITE_API_BASE || "").trim().replace(/\/+$/, "");
}

export function setApiBase(url: string): void {
  store(BASE_KEY, url.trim().replace(/\/+$/, ""));
}

export function getPilotCode(): string {
  return stored(CODE_KEY) || import.meta.env.VITE_PILOT_CODE || "";
}

export function setPilotCode(code: string): void {
  store(CODE_KEY, code);
}

export class ApiError extends Error {
  constructor(
    public code: string,
    message: string,
  ) {
    super(message);
  }
}

export async function callApi<T>(path: string, body: unknown): Promise<T> {
  const base = getApiBase();
  if (!base && !import.meta.env.DEV) {
    throw new ApiError("no_server", "Card reading isn't set up yet. Add the server address in Settings, or fill in by hand.");
  }
  let response: Response;
  try {
    response = await fetch(`${base}/api/${path}`, {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-amantran-code": getPilotCode() },
      body: JSON.stringify(body),
    });
  } catch {
    throw new ApiError("offline", "Couldn't reach the card-reading server. Check the internet and the address in Settings.");
  }
  const data = (await response.json().catch(() => ({}))) as { error?: string; message?: string };
  if (!response.ok) {
    throw new ApiError(data.error ?? "server", data.message ?? `Something went wrong (${response.status}).`);
  }
  return data as T;
}
