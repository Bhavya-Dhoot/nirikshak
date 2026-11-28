import type { Verdict } from "../domain/models";

const LABEL: Record<Verdict, { en: string; hi: string; cls: string }> = {
  PASS: { en: "PASS", hi: "पास", cls: "pass" },
  FAIL: { en: "FAIL", hi: "फेल", cls: "fail" },
  NEEDS_REVIEW: { en: "REVIEW", hi: "जाँचें", cls: "review" },
};

function Icon({ verdict }: { verdict: Verdict }) {
  const common = { fill: "none", stroke: "currentColor", strokeWidth: 3, strokeLinecap: "round", strokeLinejoin: "round", viewBox: "0 0 24 24", "aria-hidden": true } as const;
  if (verdict === "PASS") return <svg {...common}><path d="M4 12.5l5 5L20 6.5" /></svg>;
  if (verdict === "FAIL") return <svg {...common}><path d="M6 6l12 12M18 6L6 18" /></svg>;
  return <svg {...common}><path d="M12 4v9M12 19v.5" /></svg>;
}

/** Verdict is colour + icon + word (English / Hindi), never colour alone. */
export function VerdictBadge({ verdict, big }: { verdict: Verdict; big?: boolean }) {
  const l = LABEL[verdict];
  return (
    <span className={`badge ${l.cls}${big ? " big" : ""}`}>
      <Icon verdict={verdict} />
      <span>{l.en} / <span lang="hi">{l.hi}</span></span>
    </span>
  );
}
