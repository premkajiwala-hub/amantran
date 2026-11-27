import { Capacitor, registerPlugin } from "@capacitor/core";

export type NativePhone = { number: string; normalized: string | null; whatsapp: boolean };
export type NativeContact = { id: string; name: string; phones: NativePhone[]; whatsapp: boolean };
export type WhatsAppPackage = "com.whatsapp" | "com.whatsapp.w4b";

export interface AmantranPlugin {
  /** Asks for permission if needed, then returns every contact that has a phone number. */
  getContacts(): Promise<{ contacts: NativeContact[]; whatsappInfoAvailable: boolean }>;
  whatsappStatus(): Promise<{ whatsapp: boolean; business: boolean }>;
  /**
   * Opens WhatsApp with the card photo attached and `text` as its caption. With `direct`
   * and a phone number it opens that guest's chat; otherwise WhatsApp asks which chat.
   */
  shareToWhatsApp(options: {
    imageBase64: string;
    text: string;
    phone?: string;
    package: WhatsAppPackage;
    direct: boolean;
  }): Promise<void>;
}

export const isNativeApp = Capacitor.isNativePlatform();

export const Amantran = registerPlugin<AmantranPlugin>("Amantran", {
  web: () => import("./amantran-web").then((m) => new m.AmantranWeb()),
});

/** Error codes the native side uses. */
export function errorCode(error: unknown): string | undefined {
  return typeof error === "object" && error && "code" in error ? String((error as { code: unknown }).code) : undefined;
}
