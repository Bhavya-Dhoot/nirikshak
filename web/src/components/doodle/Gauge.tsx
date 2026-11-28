import { rng } from "./rng";

/**
 * Hand-drawn horizontal gauge: a ruled track with tick marks, a pencil-grey fill up to the value and a flag at the
 * budget line. Over budget the fill carries on past the flag in the cloud colour. role="img" with a text label.
 */
export function Gauge({ value, budget, label, seed = "gauge" }: { value: number; budget: number; label: string; seed?: string }) {
  const W = 400;
  const max = Math.max(budget * 1.5, value * 1.08, 1);
  const x = (v: number) => 12 + (Math.min(v, max) / max) * (W - 24);
  const R = rng(seed);
  const wob = () => (R() * 2 - 1) * 1.4;
  const ticks = Array.from({ length: 11 }, (_, i) => {
    const tx = 12 + (i / 10) * (W - 24);
    return `M${tx.toFixed(1)} ${(30 + wob()).toFixed(1)} V${i % 5 === 0 ? 44 : 39}`;
  }).join(" ");
  const over = value > budget;
  const bx = x(budget);
  return (
    <svg className="gauge" viewBox={`0 0 ${W} 64`} role="img" aria-label={label} width="100%" preserveAspectRatio="xMidYMid meet">
      <path className="gauge-track" d={`M12 ${30 + wob()} L${W - 12} ${30 + wob()}`} />
      <path className="gauge-ticks" d={ticks} />
      <path className={`gauge-fill${over ? " over" : ""}`} d={`M12 ${23 + wob()} L${x(value).toFixed(1)} ${23 + wob()} L${x(value).toFixed(1)} ${35 + wob()} L12 ${35 + wob()} Z`} />
      <path className="gauge-fill-line" d={`M12 ${23 + wob()} L${x(value).toFixed(1)} ${22 + wob()} L${x(value).toFixed(1)} ${36 + wob()} L12 ${35 + wob()}`} />
      <path className="gauge-flag" d={`M${bx.toFixed(1)} 6 V46 M${bx.toFixed(1)} 6 L${(bx + 16).toFixed(1)} 11 L${bx.toFixed(1)} 17`} />
    </svg>
  );
}
