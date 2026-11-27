import type { Metadata } from "next";
import { PageHeader } from "@/components/ui";

export const metadata: Metadata = { title: "Your events" };

export default function EventsPage() {
  return <PageHeader title="Your events" description="Create a wedding to start inviting guests." />;
}
