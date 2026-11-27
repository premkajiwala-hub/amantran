import type { ComponentProps, ReactNode } from "react";

type Variant = "primary" | "secondary" | "ghost" | "danger";

const variants: Record<Variant, string> = {
  primary: "bg-maroon text-white active:bg-maroon-dark disabled:bg-maroon/40",
  secondary: "border border-line bg-card text-ink active:bg-paper disabled:text-muted",
  ghost: "text-maroon active:bg-maroon-soft disabled:text-muted",
  danger: "border border-alert text-alert active:bg-alert-soft",
};

export function Button({
  variant = "primary",
  className = "",
  ...props
}: ComponentProps<"button"> & { variant?: Variant }) {
  return (
    <button
      className={`inline-flex min-h-11 items-center justify-center gap-2 rounded-xl px-4 py-2 text-sm font-medium transition-colors disabled:cursor-not-allowed ${variants[variant]} ${className}`}
      {...props}
    />
  );
}

export const inputClass =
  "w-full min-h-11 rounded-xl border border-line bg-card px-3 py-2 text-[15px] text-ink placeholder:text-muted/70 focus:border-maroon focus:outline-none";

export function Field({ label, hint, children }: { label: string; hint?: string; children: ReactNode }) {
  return (
    <label className="flex flex-col gap-1 text-sm">
      <span className="font-medium">{label}</span>
      {children}
      {hint ? <span className="text-xs text-muted">{hint}</span> : null}
    </label>
  );
}

type Tone = "neutral" | "good" | "warn" | "bad" | "accent";
const tones: Record<Tone, string> = {
  neutral: "bg-paper text-muted border-line",
  good: "bg-leaf-soft text-leaf border-leaf/30",
  warn: "bg-saffron-soft text-[#8a5a12] border-saffron/40",
  bad: "bg-alert-soft text-alert border-alert/30",
  accent: "bg-maroon-soft text-maroon border-maroon/30",
};

export function Badge({ tone = "neutral", children }: { tone?: Tone; children: ReactNode }) {
  return (
    <span className={`inline-flex items-center rounded-full border px-2 py-0.5 text-xs font-medium ${tones[tone]}`}>
      {children}
    </span>
  );
}

export function Card({ className = "", ...props }: ComponentProps<"section">) {
  return <section className={`rounded-2xl border border-line bg-card p-4 ${className}`} {...props} />;
}

/** The "what to do on this screen" line under each step's title. */
export function Directions({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="mb-4">
      <h1 className="text-xl font-semibold">{title}</h1>
      <p className="mt-1 text-sm text-muted">{children}</p>
    </div>
  );
}

/** Sticky bottom bar with the step's main action. */
export function BottomBar({ children }: { children: ReactNode }) {
  return (
    <div className="sticky bottom-0 z-10 -mx-4 mt-6 border-t border-line bg-paper/95 px-4 pb-[max(12px,env(safe-area-inset-bottom))] pt-3 backdrop-blur">
      {children}
    </div>
  );
}

export function Notice({ tone = "warn", children }: { tone?: "warn" | "bad" | "good"; children: ReactNode }) {
  const style =
    tone === "good" ? "bg-leaf-soft text-leaf" : tone === "bad" ? "bg-alert-soft text-alert" : "bg-saffron-soft text-[#6b4510]";
  return <p className={`rounded-xl px-3 py-2 text-sm ${style}`}>{children}</p>;
}
