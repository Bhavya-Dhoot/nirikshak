import type { Extracted, Inspection } from "../domain/models";
import { SourceChip } from "./SourceChip";
import { VerdictBadge } from "./VerdictBadge";
import { inspectionChip } from "./format";
import { FatArrow } from "./doodle";

const FIELDS: (keyof Extracted)[] = ["batchCode", "mfgDate", "expDate", "mrp", "fssaiLicence", "netQty", "vegMark", "seal", "legibility", "confidence"];
const show = (v: unknown) => (v == null || v === "" ? "not read" : String(v));

const WAIT_TEXT: Record<string, string> = {
  CRITICAL: "Critical result. Cloud second opinion queued.",
  LOW_CONFIDENCE: "Low confidence. Cloud second opinion queued.",
  SCHEMA_ESCALATE: "The device could not read this pack reliably. Cloud second opinion queued.",
  NO_LOCAL_MODEL: "This device has no on-device model. Cloud read queued.",
};

/** Device reading next to the cloud second opinion. The device verdict is never overwritten. */
export function SecondOpinionDiff({ insp }: { insp: Inspection }) {
  const so = insp.secondOpinion;
  if (!so) return null;
  if (so.status !== "done" || !so.result) {
    return (
      <div className="callout warn" role="status">
        {so.status === "error" ? `Second opinion failed: ${so.error ?? "unknown error"}` : WAIT_TEXT[so.reason] ?? "Cloud second opinion queued."}
      </div>
    );
  }
  const dev = insp.extracted;
  const cloud = so.result.extracted;
  return (
    <div>
      <div className="duel">
        <div className="duel-col">
          <span className="hand">On the device</span>
          <SourceChip {...inspectionChip(insp)} latencyMs={insp.latencyMs} />
        </div>
        <FatArrow length={56} />
        <div className="duel-col">
          <span className="hand">Cloud</span>
          <SourceChip inferenceSource="IN_CLOUD" model={so.model ?? ""} hasLocalModel={so.reason !== "NO_LOCAL_MODEL"} latencyMs={so.latencyMs} />
        </div>
      </div>
      <div className="table-wrap">
        <table>
          <thead><tr><th>Field</th><th>On the device</th><th>Cloud</th><th>Result</th></tr></thead>
          <tbody>
            {FIELDS.map((f) => {
              const a = dev ? dev[f] : null;
              const b = cloud[f];
              const diff = f !== "confidence" && String(a ?? "") !== String(b ?? "");
              return (
                <tr key={f}>
                  <td>{f}</td>
                  <td className="mono">{show(a)}</td>
                  <td className="mono">{show(b)}</td>
                  <td className={diff ? "diff-yes" : "muted"}>{f === "confidence" ? "" : diff ? "Differs" : "Same"}</td>
                </tr>
              );
            })}
            <tr>
              <td>verdict</td>
              <td>{insp.inferenceSource === "NONE" ? <span className="muted">not read</span> : <VerdictBadge verdict={insp.verdict} />}</td>
              <td>{so.verdict ? <VerdictBadge verdict={so.verdict} /> : "-"}</td>
              <td className={so.verdict && so.verdict !== insp.verdict ? "diff-yes" : "muted"}>{so.verdict && so.verdict !== insp.verdict ? "Differs" : "Same"}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <p style={{ marginTop: 8 }}>
        <strong>Cloud recommends {so.result.recommendation.replace("_", " ").toLowerCase()}.</strong>{" "}
        <span className="muted">{so.result.reason}</span>
      </p>
    </div>
  );
}
