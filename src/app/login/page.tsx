import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { Button, Card, buttonClass } from "@/components/ui";
import { getCurrentUser } from "@/lib/dal";
import { isDevLoginEnabled, isGoogleConfigured } from "@/lib/google";

export const metadata: Metadata = { title: "Sign in" };

const ERRORS: Record<string, string> = {
  sign_in_failed: "Sign-in didn't complete. Please try again.",
  email_not_verified: "Your Google email isn't verified.",
  not_allowed: "This email isn't on the pilot list yet. Ask the Amantran team to add it.",
  google_not_configured: "Google sign-in isn't set up on this server yet.",
};

export default async function LoginPage({ searchParams }: PageProps<"/login">) {
  if (await getCurrentUser()) redirect("/events");
  const { error } = await searchParams;
  const message = typeof error === "string" ? ERRORS[error] : undefined;

  return (
    <main className="flex flex-1 items-center justify-center px-4 py-16">
      <Card className="w-full max-w-sm text-center">
        <p className="text-3xl font-semibold text-maroon">Amantran</p>
        <p className="mt-2 text-sm text-muted">
          Personal wedding invitations on WhatsApp, with every guest&apos;s name and RSVP.
        </p>
        {message ? (
          <p className="mt-4 rounded-lg bg-alert-soft px-3 py-2 text-sm text-alert">{message}</p>
        ) : null}
        <div className="mt-6 flex flex-col gap-3">
          {isGoogleConfigured() ? (
            <a href="/auth/google" className={buttonClass("primary")}>
              Continue with Google
            </a>
          ) : null}
          {isDevLoginEnabled() ? (
            <form action="/auth/dev" method="post">
              <Button type="submit" variant="secondary" className="w-full">
                Continue as test host (local only)
              </Button>
            </form>
          ) : null}
        </div>
      </Card>
    </main>
  );
}
