import { WebPlugin } from "@capacitor/core";
import type { AmantranPlugin, NativeContact, WhatsAppPackage } from "./amantran";

/** Sample contacts for trying the app in a desktop browser. The phone app reads real contacts. */
const SAMPLE: NativeContact[] = [
  ["Rajesh Patel College", "98765 43210", true],
  ["Mita ben Shah", "+91 99887 76655", true],
  ["Mummy", "98250 11111", true],
  ["PK", "98765 12345", true],
  ["Dr. Anil Mehta", "09123 456780", true],
  ["Kokila Masi", "99887 76655", true],
  ["Meet 😎", "+971 50 123 4567", true],
  ["Ramesh Plumber", "98111 22233", false],
  ["Prem Kajiwala", "98250 54321", true],
  ["Raj Shah", "97234 56789", false],
].map(([name, number, whatsapp], i) => ({
  id: String(i + 1),
  name: name as string,
  phones: [{ number: number as string, normalized: null, whatsapp: whatsapp as boolean }],
  whatsapp: whatsapp as boolean,
}));

export class AmantranWeb extends WebPlugin implements AmantranPlugin {
  async getContacts() {
    return { contacts: SAMPLE, whatsappInfoAvailable: true };
  }

  async whatsappStatus() {
    return { whatsapp: true, business: false };
  }

  /** In a browser only the text can be pre-filled, so this opens WhatsApp Web with the message. */
  async shareToWhatsApp(options: {
    imageBase64: string;
    text: string;
    phone?: string;
    package: WhatsAppPackage;
    direct: boolean;
  }) {
    const url = `https://wa.me/${options.phone ?? ""}?text=${encodeURIComponent(options.text)}`;
    window.open(url, "_blank", "noopener");
  }
}
