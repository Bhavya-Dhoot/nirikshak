import { useId, type ReactNode } from "react";
import { hash, wobblyCirclePath, wobblyLinePath } from "./rng";
import { Icon, type IconName } from "./Icon";

/** One yellow highlighter swipe behind the thing that matters on a screen. Use on large or bold text only. */
export function Highlighter({ children, swipe = false }: { children: ReactNode; swipe?: boolean }) {
  return (
    <span className={`hl${swipe ? " swipe" : ""}`}>
      <span className="hl-text">{children}</span>
    </span>
  );
}

/** Step numbers and counts: a circle that overlaps past closure. */
export function NumberCircle({ children, tone, seed }: { children: ReactNode; tone?: "pass" | "fail" | "review" | "ink"; seed?: string }) {
  const auto = useId();
  const s = seed ?? auto;
  return (
    <span className={`numcircle ${tone ?? "ink"}`}>
      <svg viewBox="0 0 40 40" preserveAspectRatio="none" aria-hidden="true" focusable="false">
        <path d={wobblyCirclePath(s)} vectorEffect="non-scaling-stroke" />
      </svg>
      <span className="numcircle-n">{children}</span>
    </span>
  );
}

/** Fat hand-drawn arrow for flows (device -> queue -> cloud, device vs cloud). Decorative. */
export function FatArrow({ direction = "right", length = 64 }: { direction?: "right" | "down" | "left"; length?: number }) {
  const rot = direction === "down" ? 90 : direction === "left" ? 180 : 0;
  return (
    <svg className="fatarrow" width={length} height={Math.round(length * 0.5)} viewBox="0 0 80 40" style={{ transform: `rotate(${rot}deg)` }} aria-hidden="true" focusable="false">
      <path className="fatarrow-body" d="M3 14.5 C20 13 36 15 52 13.5 L51.5 4.5 C61 11 71 16 77.5 20.5 C70 25 61 30 51.5 36 L52 26.5 C36 25.5 20 27.5 3.5 26 C1.5 21 1.5 18 3 14.5 Z" />
    </svg>
  );
}

/** A wobbly rule, used for timeline tracks and section dividers. Stretches to its container. */
export function HandLine({ seed, className = "" }: { seed?: string; className?: string }) {
  const auto = useId();
  return (
    <svg className={`handline ${className}`.trim()} viewBox="0 0 100 6" preserveAspectRatio="none" aria-hidden="true" focusable="false">
      <path d={wobblyLinePath(seed ?? auto)} vectorEffect="non-scaling-stroke" />
    </svg>
  );
}

/** Pale yellow note with a tape strip (offline banner, tips, the demo override). */
export function StickyNote({ children, icon, role, label, seed, className = "" }: { children: ReactNode; icon?: IconName; role?: string; label?: string; seed?: string; className?: string }) {
  const auto = useId();
  const rot = ((hash(seed ?? auto) % 300) / 100 - 1.5).toFixed(2);
  return (
    <div className={`sticky ${className}`.trim()} role={role} aria-label={label} style={{ ["--rot" as string]: `${rot}deg` }}>
      <span className="sticky-tape" aria-hidden="true" />
      {icon && <Icon name={icon} size={22} />}
      <div className="sticky-body">{children}</div>
    </div>
  );
}

export type TagKind = "ondevice" | "cloud" | "nolocal" | "queued" | "neutral";
const TAG_ICON: Record<TagKind, IconName> = { ondevice: "phone", cloud: "cloud", nolocal: "cloudOff", queued: "hourglass", neutral: "dash" };

/**
 * Inference chip as a luggage tag. It only draws; the text and kind always come from the existing chip logic
 * (chipFor), never from here.
 */
export function Tag({ kind, icon, title, children }: { kind: TagKind; icon?: IconName; title?: string; children: ReactNode }) {
  return (
    <span className={`tag ${kind}`} title={title}>
      <span className="tag-edge" aria-hidden="true" />
      <span className="tag-face">
        <span className="tag-hole" aria-hidden="true" />
        <Icon name={icon ?? TAG_ICON[kind]} size={14} strokeWidth={2.2} />
        <span className="tag-text">{children}</span>
      </span>
    </span>
  );
}
