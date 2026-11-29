import type { Check, Inspection, Verdict } from "./models";

type Resolvable = Pick<Inspection, "verdict" | "checks"> & Partial<Pick<Inspection, "extracted" | "secondOpinion">>;

/** The cloud verdict of a deferred read (device could not read the photo offline), when it has come back as PASS or FAIL. */
function cloudRead(i: Resolvable): { verdict: Verdict; checks: Check[] } | null {
  const so = i.secondOpinion;
  if (i.extracted == null && i.verdict === "NEEDS_REVIEW" && so?.status === "done" && (so.verdict === "PASS" || so.verdict === "FAIL")) {
    return { verdict: so.verdict, checks: so.checks ?? [] };
  }
  return null;
}

/** The stored verdict is never overwritten; this is the verdict to display and to feed T4. Same rule as the Android counter move. */
export function resolvedVerdict(i: Resolvable): Verdict {
  return cloudRead(i)?.verdict ?? i.verdict;
}

export function isCloudResolved(i: Resolvable): boolean {
  return cloudRead(i) !== null;
}

export function resolvedFailedChecks(i: Resolvable): string[] {
  return (cloudRead(i)?.checks ?? i.checks ?? []).filter((c) => !c.pass).map((c) => c.id);
}
