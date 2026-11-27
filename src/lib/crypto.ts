import "server-only";
import {
  createCipheriv,
  createDecipheriv,
  createHmac,
  hkdfSync,
  randomBytes,
} from "node:crypto";

const DEV_SECRET = "amantran-local-development-secret-do-not-use-in-production";

function appSecret(): string {
  const secret = process.env.APP_SECRET;
  if (secret && secret.length >= 32) return secret;
  if (process.env.NODE_ENV === "production") {
    throw new Error("APP_SECRET must be set to at least 32 characters in production.");
  }
  return DEV_SECRET;
}

const keyCache = new Map<string, Buffer>();

/** Derives a 32-byte key for one purpose from APP_SECRET. */
export function deriveKey(purpose: "encryption" | "hash" | "session"): Buffer {
  const cached = keyCache.get(purpose);
  if (cached) return cached;
  const key = Buffer.from(hkdfSync("sha256", appSecret(), "amantran", purpose, 32));
  keyCache.set(purpose, key);
  return key;
}

/** Encrypts text with AES-256-GCM. Output: base64url(iv | tag | ciphertext). */
export function encrypt(plain: string): string {
  const iv = randomBytes(12);
  const cipher = createCipheriv("aes-256-gcm", deriveKey("encryption"), iv);
  const body = Buffer.concat([cipher.update(plain, "utf8"), cipher.final()]);
  return Buffer.concat([iv, cipher.getAuthTag(), body]).toString("base64url");
}

export function decrypt(sealed: string): string {
  const raw = Buffer.from(sealed, "base64url");
  const decipher = createDecipheriv("aes-256-gcm", deriveKey("encryption"), raw.subarray(0, 12));
  decipher.setAuthTag(raw.subarray(12, 28));
  return Buffer.concat([decipher.update(raw.subarray(28)), decipher.final()]).toString("utf8");
}

/** Keyed hash used to find duplicate phone numbers without storing them in clear. */
export function keyedHash(value: string): string {
  return createHmac("sha256", deriveKey("hash")).update(value).digest("hex");
}

/** Random, URL-safe token with 128 bits of entropy (22 characters). */
export function newToken(): string {
  return randomBytes(16).toString("base64url");
}
