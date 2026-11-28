import { useId, type ReactNode } from "react";
import { wobblyRectPath } from "./rng";
import { useSize } from "./useSize";

/** Ribbon banner behind a page title: fineliner outline, folded ends, marker-1 fill. */
export function Banner({ children, hi, as: Tag = "h1", tone = "title" }: { children: ReactNode; hi?: string; as?: "h1" | "h2" | "h3"; tone?: "title" | "section" }) {
  const seed = useId();
  const [ref, { w, h }] = useSize<HTMLDivElement>();
  const tail = tone === "title" ? 22 : 14;
  const fold = tone === "title" ? 8 : 6;
  return (
    <div ref={ref} className={`banner ${tone}`}>
      {w > 0 && (
        <svg className="banner-svg" width={w + tail * 2} height={h + fold + 2} viewBox={`${-tail} 0 ${w + tail * 2} ${h + fold + 2}`} aria-hidden="true" focusable="false">
          {/* tails sit behind the main strip, a little lower */}
          <path className="banner-tail" d={`M${-tail} ${fold} L12 ${fold} L12 ${h + fold} L${-tail} ${h + fold} L${-tail + 9} ${(h + fold * 2) / 2} Z`} />
          <path className="banner-tail" d={`M${w + tail} ${fold} L${w - 12} ${fold} L${w - 12} ${h + fold} L${w + tail} ${h + fold} L${w + tail - 9} ${(h + fold * 2) / 2} Z`} />
          <path className="banner-fold" d={`M0 ${h} L12 ${h} L12 ${h + fold} Z`} />
          <path className="banner-fold" d={`M${w} ${h} L${w - 12} ${h} L${w - 12} ${h + fold} Z`} />
          <path className="banner-main" d={wobblyRectPath(w, h, seed, { r: 2, jitter: 1.2, overshoot: 4 }) + "Z"} />
          <path className="banner-line" d={wobblyRectPath(w, h, seed, { r: 2, jitter: 1.2, overshoot: 4 })} />
        </svg>
      )}
      <Tag className="banner-title">
        {children}
        {hi && <span className="banner-hi" lang="hi">{hi}</span>}
      </Tag>
    </div>
  );
}
