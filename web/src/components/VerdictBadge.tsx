import type { Verdict } from "../domain/models";
import { Stamp, type IconName, type StampTone } from "./doodle";

const LABEL: Record<Verdict, { en: string; hi: string; tone: StampTone; icon: IconName }> = {
  PASS: { en: "PASS", hi: "पास", tone: "pass", icon: "check" },
  FAIL: { en: "FAIL", hi: "फेल", tone: "fail", icon: "cross" },
  NEEDS_REVIEW: { en: "REVIEW", hi: "जाँचें", tone: "review", icon: "eye" },
};

/** Verdict is a QC stamp: colour + icon + word (English / Hindi), never colour alone. */
export function VerdictBadge({ verdict, big }: { verdict: Verdict; big?: boolean }) {
  const l = LABEL[verdict];
  return <Stamp tone={l.tone} icon={l.icon} en={l.en} hi={l.hi} size={big ? "md" : "sm"} seed={verdict} />;
}
