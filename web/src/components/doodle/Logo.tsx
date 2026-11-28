/**
 * Nirikshak mark: a magnifying glass drawn as one fineliner loop with a tick in the lens and a pencil handle,
 * over the corner of a small pack outline. A highlighter swipe sits behind the tick. Single ink colour.
 * Keep the geometry in sync with public/favicon.svg and public/logo-mark.svg.
 */
export function LogoMark({ size = 36, draw = false }: { size?: number; draw?: boolean }) {
  const d = (n: number) => (draw ? { style: { ["--d" as string]: `${n}ms`, ["--len" as string]: 200 } } : {});
  return (
    <svg className={`logo-mark${draw ? " draw" : ""}`} viewBox="0 0 64 64" width={size} height={size} aria-hidden="true" focusable="false" fill="none" stroke="currentColor" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round">
      <path className="logo-hl" d="M23 28 C27 21 38 18 46 20.5 L47 30 C40 35 29 35.5 24 33.5 Z" />
      <path className="logo-stroke" {...d(0)} d="M9 31 V56 H37" />
      <path className="logo-stroke" {...d(120)} d="M9 31 H19" />
      <path className="logo-stroke" {...d(240)} d="M20.6 33 C14 24 20 11 33 10.5 C47 10 54.5 24 48.5 34 C43 42.5 30 44.5 23 38.5 C21.5 37 20.7 35 20.5 32.5" />
      <path className="logo-stroke" {...d(560)} d="M26.5 26.5 L32 32 L43.5 19" />
      <path className="logo-stroke" {...d(700)} d="M45 41 L56 53" />
      <path className="logo-stroke" {...d(820)} d="M54.2 50.6 L61 59 L52 56.4 Z" strokeWidth="2.4" />
    </svg>
  );
}

/** Header lockup: mark, "Nirikshak" in Kalam 700 and "निरीक्षक" below in Kalam 400. */
export function LogoLockup({ draw = false, size = 36, stacked = false }: { draw?: boolean; size?: number; stacked?: boolean }) {
  return (
    <span className={`logo-lockup${stacked ? " stacked" : ""}`}>
      <LogoMark size={size} draw={draw} />
      <span className="logo-words">
        <span className="logo-name">Nirikshak</span>
        <span className="logo-hi" lang="hi">निरीक्षक</span>
      </span>
    </span>
  );
}
