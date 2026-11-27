import type { Metadata } from "next";
import { Noto_Sans, Noto_Sans_Devanagari, Noto_Sans_Gujarati } from "next/font/google";
import "./globals.css";

const notoSans = Noto_Sans({ variable: "--font-noto-sans", subsets: ["latin"] });
const notoDeva = Noto_Sans_Devanagari({
  variable: "--font-noto-deva",
  subsets: ["devanagari"],
});
const notoGuj = Noto_Sans_Gujarati({ variable: "--font-noto-guj", subsets: ["gujarati"] });

export const metadata: Metadata = {
  title: { default: "Amantran", template: "%s · Amantran" },
  description: "Personalized wedding invitations on WhatsApp, with RSVP.",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html
      lang="en"
      className={`${notoSans.variable} ${notoDeva.variable} ${notoGuj.variable} h-full antialiased`}
    >
      <body className="min-h-full flex flex-col">{children}</body>
    </html>
  );
}
