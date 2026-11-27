import { useEffect, useRef, useState } from "react";
import { renderGuestCard } from "@/lib/guest-card";
import type { CardSlot, Guest, Project } from "@/lib/types";

/**
 * Shows the card with a guest's name written in. With `editable`, the blanks are outlined and can be
 * dragged or resized; the card image itself is never changed.
 */
export function CardCanvas({
  project,
  image,
  guest,
  editable = false,
  onSlotsChange,
  onOverflow,
  className = "",
}: {
  project: Project;
  image: HTMLImageElement;
  guest: Pick<Guest, "name" | "extras">;
  editable?: boolean;
  onSlotsChange?: (slots: CardSlot[]) => void;
  onOverflow?: (slotIds: string[]) => void;
  className?: string;
}) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const boxRef = useRef<HTMLDivElement>(null);
  const [selected, setSelected] = useState<string | null>(null);
  const card = project.card!;

  useEffect(() => {
    if (!canvasRef.current) return;
    let alive = true;
    const scale = Math.min(1, 1200 / card.width);
    renderGuestCard(canvasRef.current, image, project, guest, scale).then((o) => {
      if (alive) onOverflow?.(o);
    });
    return () => {
      alive = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [image, project.slots, guest.name, guest.extras, card.width]);

  function startDrag(e: React.PointerEvent, slot: CardSlot, mode: "move" | "resize") {
    if (!onSlotsChange) return;
    e.preventDefault();
    e.stopPropagation();
    setSelected(slot.id);
    const rect = boxRef.current?.getBoundingClientRect();
    if (!rect) return;
    const k = card.width / rect.width;
    const start = { x: e.clientX, y: e.clientY };
    const onMove = (ev: PointerEvent) => {
      const dx = (ev.clientX - start.x) * k;
      const dy = (ev.clientY - start.y) * k;
      const next =
        mode === "move"
          ? {
              x: Math.round(Math.min(Math.max(0, slot.x + dx), card.width - slot.width)),
              y: Math.round(Math.min(Math.max(0, slot.y + dy), card.height - slot.height)),
            }
          : {
              width: Math.round(Math.min(Math.max(40, slot.width + dx), card.width - slot.x)),
              height: Math.round(Math.min(Math.max(20, slot.height + dy), card.height - slot.y)),
            };
      const resized =
        mode === "resize"
          ? {
              minSize: Math.max(10, Math.round((next.height ?? slot.height) * 0.3)),
              maxSize: Math.max(14, Math.round((next.height ?? slot.height) * 0.8)),
            }
          : {};
      onSlotsChange(project.slots.map((s) => (s.id === slot.id ? { ...s, ...next, ...resized } : s)));
    };
    const onUp = () => {
      window.removeEventListener("pointermove", onMove);
      window.removeEventListener("pointerup", onUp);
    };
    window.addEventListener("pointermove", onMove);
    window.addEventListener("pointerup", onUp);
  }

  return (
    <div ref={boxRef} className={`relative touch-none select-none ${className}`}>
      <canvas ref={canvasRef} className="block h-auto w-full rounded-xl border border-line shadow-sm" />
      {editable
        ? project.slots.map((s) => (
            <div
              key={s.id}
              onPointerDown={(e) => startDrag(e, s, "move")}
              className={`absolute cursor-move rounded border-2 border-dashed ${
                selected === s.id ? "border-maroon bg-maroon/5" : "border-saffron"
              }`}
              style={{
                left: `${(s.x / card.width) * 100}%`,
                top: `${(s.y / card.height) * 100}%`,
                width: `${(s.width / card.width) * 100}%`,
                height: `${(s.height / card.height) * 100}%`,
              }}
            >
              <span className="absolute -top-5 left-0 whitespace-nowrap rounded bg-maroon px-1 text-[10px] text-white">
                {s.label}
              </span>
              <span
                onPointerDown={(e) => startDrag(e, s, "resize")}
                className="absolute -bottom-3 -right-3 h-6 w-6 cursor-nwse-resize rounded-full border-2 border-white bg-maroon"
              />
            </div>
          ))
        : null}
    </div>
  );
}
