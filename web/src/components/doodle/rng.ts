/** Seeded randomness so every hand-drawn mark is identical on every render (no "boiling"). */
export function hash(str: string): number {
  let h = 2166136261;
  for (let i = 0; i < str.length; i++) {
    h ^= str.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return h >>> 0;
}

export function rng(seed: string | number): () => number {
  let a = typeof seed === "string" ? hash(seed) : seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

const f = (n: number) => n.toFixed(1);
const p = (x: number, y: number) => `${f(x)} ${f(y)}`;

/**
 * A hand-drawn rounded rectangle as one SVG path. Corners are quadratic curves, every edge bows a little,
 * and the closing stroke runs past the start point (overshoot) without meeting it.
 */
export function wobblyRectPath(
  w: number,
  h: number,
  seed: string,
  opts: { r?: number; jitter?: number; overshoot?: number } = {},
): string {
  const R = rng(seed);
  const { r: rr = 10, jitter = 1.3, overshoot = 3.5 } = opts;
  const j = () => (R() * 2 - 1) * jitter;
  const r = Math.max(1, Math.min(rr, w / 2.2, h / 2.2));
  const sx = r * 0.9 + j();
  const o = overshoot * (0.7 + R() * 0.7);
  return [
    `M${p(sx, j())}`,
    `C${p(w * 0.33, j())} ${p(w * 0.66, j())} ${p(w - r, j())}`,
    `Q${p(w + j(), j())} ${p(w + j(), r)}`,
    `C${p(w + j(), h * 0.33)} ${p(w + j(), h * 0.66)} ${p(w + j(), h - r)}`,
    `Q${p(w + j(), h + j())} ${p(w - r, h + j())}`,
    `C${p(w * 0.66, h + j())} ${p(w * 0.33, h + j())} ${p(r, h + j())}`,
    `Q${p(j(), h + j())} ${p(j(), h - r)}`,
    `C${p(j(), h * 0.66)} ${p(j(), h * 0.33)} ${p(j(), r)}`,
    `Q${p(j(), j())} ${p(r, j())}`,
    `L${p(sx + o + r * 0.3, j())}`,
  ].join(" ");
}

/** A hand-drawn near-circle that overshoots its own start (for number circles), in a size x size box. */
export function wobblyCirclePath(seed: string, size = 40): string {
  const R = rng(seed);
  const c = size / 2;
  const rad = c - 3.2;
  const steps = 26;
  const start = R() * Math.PI * 2;
  const sweep = Math.PI * 2 + 0.6 + R() * 0.3;
  const pts: string[] = [];
  for (let i = 0; i <= steps; i++) {
    const a = start + (sweep * i) / steps;
    const rr = rad * (1 + (R() * 2 - 1) * 0.03) + (i / steps) * 1.8;
    pts.push(p(c + Math.cos(a) * rr, c + Math.sin(a) * rr * 0.96));
  }
  return `M${pts[0]} ` + pts.slice(1).map((q) => `L${q}`).join(" ");
}

/** A wobbly horizontal line in a 100 x 6 box (stretched with preserveAspectRatio="none"). */
export function wobblyLinePath(seed: string): string {
  const R = rng(seed);
  const pts: string[] = [];
  for (let i = 0; i <= 10; i++) pts.push(p(i * 10, 3 + (R() * 2 - 1) * 1.1));
  return `M${pts[0]} ` + pts.slice(1).map((q) => `L${q}`).join(" ");
}
