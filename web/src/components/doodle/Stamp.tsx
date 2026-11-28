import { hash } from "./rng";
import { Icon, type IconName } from "./Icon";
import { useSize } from "./useSize";

export type StampTone = "pass" | "fail" | "review" | "neutral";

interface Props {
  tone: StampTone;
  icon: IconName;
  /** English word, uppercase. */
  en: string;
  /** Hindi word. */
  hi: string;
  /** sm: table rows (CSS double border). md/lg: SVG double border that draws on when it appears. */
  size?: "sm" | "md" | "lg";
  /** Seed for the rotation (-3 to -6 degrees). */
  seed?: string;
  as?: "span" | "div";
}

/** QC rubber stamp. Meaning is colour + icon + word, so it survives without the ink. */
export function Stamp({ tone, icon, en, hi, size = "sm", seed, as: Tag = "span" }: Props) {
  const [ref, { w, h }] = useSize<HTMLElement>();
  const rot = size === "sm" ? -2.5 : -(3 + (hash(seed ?? en) % 31) / 10);
  const draw = size !== "sm" && w > 0;
  const g = size === "lg" ? 6 : 4;
  return (
    <Tag ref={ref as never} className={`stamp ${tone} ${size}`} style={{ ["--rot" as string]: `${rot}deg` }}>
      {draw && (
        <svg className="stamp-border" style={{ ["--len" as string]: Math.round(2 * (w + h)) }} width={w} height={h} viewBox={`0 0 ${w} ${h}`} aria-hidden="true" focusable="false">
          <rect x="1.5" y="1.5" width={w - 3} height={h - 3} rx="5" />
          <rect x={1.5 + g} y={1.5 + g} width={w - 3 - g * 2} height={h - 3 - g * 2} rx="3" />
        </svg>
      )}
      <Icon name={icon} size={size === "sm" ? 15 : size === "md" ? 24 : 34} strokeWidth={size === "sm" ? 3 : 2.8} />
      <span className="stamp-word">{en}</span>
      <span className="stamp-hi" lang="hi">{hi}</span>
    </Tag>
  );
}

/** A big stamp that is also the approve button. Draws its double border on mount. */
export function StampButton({ tone, disabled, onClick, children, hi }: { tone: "hold" | "release"; disabled?: boolean; onClick: () => void; children: string; hi: string }) {
  const [ref, { w, h }] = useSize<HTMLButtonElement>();
  return (
    <button ref={ref} type="button" className={`stamp-btn ${tone}`} disabled={disabled} onClick={onClick}>
      {w > 0 && (
        <svg className="stamp-border" style={{ ["--len" as string]: Math.round(2 * (w + h)) }} width={w} height={h} viewBox={`0 0 ${w} ${h}`} aria-hidden="true" focusable="false">
          <rect x="2" y="2" width={w - 4} height={h - 4} rx="7" />
          <rect x="8" y="8" width={w - 16} height={h - 16} rx="4" />
        </svg>
      )}
      <span className="stamp-btn-label">{children}</span>
      <span lang="hi">{hi}</span>
    </button>
  );
}
