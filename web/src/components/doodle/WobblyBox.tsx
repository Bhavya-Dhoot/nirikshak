import { createElement, useId, type CSSProperties, type ReactNode } from "react";
import { wobblyRectPath } from "./rng";
import { useSize } from "./useSize";

/** Grey marker block under a raised box: same outline, ragged, offset down-right. */
export function MarkerShadow({ w, h, seed, dx = 4, dy = 4, r = 10 }: { w: number; h: number; seed: string; dx?: number; dy?: number; r?: number }) {
  return <path className="marker-shadow" d={wobblyRectPath(w, h, `${seed}-shadow`, { r, jitter: 2, overshoot: 0 }) + "Z"} transform={`translate(${dx} ${dy})`} />;
}

interface Props {
  as?: "div" | "section" | "article" | "button" | "aside" | "li";
  /** Stable seed; defaults to a per-instance id so the outline never changes between renders. */
  seed?: string;
  className?: string;
  /** Marker shadow under the box. */
  shadow?: boolean;
  radius?: number;
  style?: CSSProperties;
  children?: ReactNode;
  [attr: string]: unknown;
}

/**
 * A hand-drawn outlined box. The outline is an SVG sized to the element, generated from a seeded noise function,
 * so it is deterministic per id and size. Content sits above it; the box never changes layout.
 */
export function WobblyBox({ as = "div", seed, className = "", shadow = true, radius = 10, style, children, ...rest }: Props) {
  const auto = useId();
  const s = seed ?? auto;
  const [ref, { w, h }] = useSize<HTMLElement>();
  const el = createElement(
    as,
    { ref, className: `wobbly ${className}`.trim(), style, ...rest },
    w > 0 && (
      <svg className="wobbly-svg" width={w} height={h} viewBox={`0 0 ${w} ${h}`} aria-hidden="true" focusable="false">
        {shadow && <MarkerShadow w={w} h={h} seed={s} r={radius} />}
        <path className="wobbly-fill" d={wobblyRectPath(w, h, s, { r: radius }) + "Z"} />
        <path className="wobbly-line" d={wobblyRectPath(w, h, s, { r: radius })} />
        <path className="wobbly-line2" d={wobblyRectPath(w, h, `${s}-b`, { r: radius, jitter: 1.8 })} />
      </svg>
    ),
    children,
  );
  return el;
}
