/** Where the card-reading server lives. Empty means the same site (local development). */
const API_BASE = (import.meta.env.VITE_API_BASE ?? "").replace(/\/+$/, "");
const CODE_KEY = "amantran.pilotCode";

export function getPilotCode(): string {
  try {
    return localStorage.getItem(CODE_KEY) || import.meta.env.VITE_PILOT_CODE || "";
  } catch {
    return import.meta.env.VITE_PILOT_CODE || "";
  }
}

export function setPilotCode(code: string): void {
  try {
    localStorage.setItem(CODE_KEY, code.trim());
  } catch {
    // Storage can be unavailable; the built-in code (if any) still works.
  }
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
  let response: Response;
  try {
    response = await fetch(`${API_BASE}/api/${path}`, {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-amantran-code": getPilotCode() },
      body: JSON.stringify(body),
    });
  } catch {
    throw new ApiError("offline", "No internet connection. Connect and try again.");
  }
  const data = (await response.json().catch(() => ({}))) as { error?: string; message?: string };
  if (!response.ok) {
    throw new ApiError(data.error ?? "server", data.message ?? `Something went wrong (${response.status}).`);
  }
  return data as T;
}
