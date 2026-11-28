import { rng } from "./rng";

/** Recharts styling to match ink and marker: Kalam for category names, Inter for numbers, dotted ink-soft grid. */
export const axisNum = { fill: "var(--ink-soft)", fontSize: 12, fontFamily: "var(--font-data)" } as const;
export const axisCat = { fill: "var(--ink)", fontSize: 13, fontFamily: "var(--font-hand)" } as const;
export const gridProps = { stroke: "var(--marker-3)", strokeDasharray: "2 5", strokeOpacity: 0.7 } as const;
export const inkLine = "var(--ink-soft)";
export const tooltipStyle = {
  background: "var(--paper-raised)", border: "1.6px solid var(--ink)", color: "var(--ink)", borderRadius: 8,
  fontFamily: "var(--font-data)", fontSize: 12.5, boxShadow: "3px 3px 0 var(--marker-2)",
} as const;

interface ShapeProps { x?: number; y?: number; width?: number; height?: number; fill?: string; index?: number }

/** Bar drawn as a marker stroke: jittered outline in ink, translucent colour fill, offset grey shadow. */
export function MarkerBar({ x = 0, y = 0, width = 0, height = 0, fill = "var(--marker-3)", index = 0 }: ShapeProps) {
  if (width <= 0 || height <= 0) return null;
  const R = rng(`bar-${index}-${Math.round(width)}-${Math.round(height)}`);
  const j = () => (R() * 2 - 1) * 1.3;
  const x2 = x + width;
  const y2 = y + height;
  const d = `M${x + j()} ${y + j()} L${x2 + j()} ${y + j()} L${x2 + j()} ${y2 + j()} L${x + j()} ${y2 + j()} L${x + j()} ${y + 2 + j()}`;
  return (
    <g>
      <rect x={x + 3} y={y + 3} width={width} height={height} fill="var(--marker-2)" />
      <rect x={x} y={y} width={width} height={height} fill={fill} fillOpacity={0.6} />
      <path d={d} fill="none" stroke="var(--ink)" strokeWidth={1.7} strokeLinejoin="round" strokeLinecap="round" />
    </g>
  );
}
