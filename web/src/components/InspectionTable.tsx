import { Fragment, useState } from "react";
import { Link } from "react-router-dom";
import type { WithId } from "../data/api";
import type { Inspection } from "../domain/models";
import { SourceChip } from "./SourceChip";
import { VerdictBadge } from "./VerdictBadge";
import { SecondOpinionDiff } from "./SecondOpinionDiff";
import { checkLabel, fmtMs, fmtTime, inspectionChip, secondOpinionSummary } from "./format";
import { DEFECT_LABELS } from "../domain/taxonomy";
import { Icon } from "./doodle";
import { isCloudResolved, resolvedFailedChecks, resolvedVerdict } from "../domain/resolved";

interface Props {
  rows: WithId<Inspection>[];
  skuNames: Record<string, string>;
  showBatch?: boolean;
  fresh?: ReadonlySet<string>;
  /** Row ids expanded on first render (CAPA evidence links). */
  initiallyOpen?: string[];
}

function Detail({ i, cols }: { i: Inspection; cols: number }) {
  return (
    <tr className="detail">
      <td colSpan={cols}>
        <div className="grid two">
          <div>
            <h3 style={{ marginBottom: 8 }}>Checks</h3>
            {i.checks.length === 0 ? (
              <p className="muted">No checks ran. The device could not read this pack.</p>
            ) : (
              <ul className="list" style={{ listStyle: "none", padding: 0 }}>
                {i.checks.map((c) => (
                  <li key={c.id}>
                    <strong style={{ color: c.pass ? "var(--pass)" : c.severity === "REVIEW" ? "var(--review)" : "var(--fail)" }}>
                      {c.pass ? "Pass" : c.severity === "REVIEW" ? "Review" : "Fail"}
                    </strong>{" "}
                    {checkLabel(c.id)} <span className="muted">· {c.evidence}</span>
                    {!c.pass && c.severity && <span className={`sev ${c.severity}`}> {c.severity.toLowerCase()}</span>}
                  </li>
                ))}
              </ul>
            )}
            <dl className="kv" style={{ marginTop: 12 }}>
              <dt>Routing reason</dt><dd>{i.routingReason}</dd>
              <dt>Tokens (est.)</dt><dd>{i.tokensEst}</dd>
              <dt>Platform</dt><dd>{i.platform}{i.createdOffline ? ", created offline" : ""}</dd>
              {i.defectClass && (<><dt>Defect class</dt><dd>{DEFECT_LABELS[i.defectClass]}</dd></>)}
              {i.note && (<><dt>Note</dt><dd>{i.note}</dd></>)}
            </dl>
          </div>
          <div>
            <h3 style={{ marginBottom: 8 }}>Second opinion</h3>
            {i.secondOpinion ? <SecondOpinionDiff insp={i} /> : <p className="muted">No second opinion was needed.</p>}
          </div>
        </div>
      </td>
    </tr>
  );
}

export function InspectionTable({ rows, skuNames, showBatch = true, fresh, initiallyOpen = [] }: Props) {
  const [open, setOpen] = useState<Set<string>>(new Set(initiallyOpen));
  const cols = showBatch ? 12 : 11;
  const toggle = (id: string) => setOpen((s) => { const n = new Set(s); if (n.has(id)) n.delete(id); else n.add(id); return n; });
  return (
    <div className="table-wrap">
      <table>
        <thead>
          <tr>
            <th><span className="sr-only">Details</span></th>
            <th>Time</th><th>Line</th>{showBatch && <th>Batch</th>}<th>SKU</th><th>Verdict</th><th>Severity</th>
            <th>Failed checks</th><th className="num">Conf.</th><th>Where it ran</th><th className="num">Latency</th><th>Second opinion</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((i) => {
            const isOpen = open.has(i.id);
            const failed = resolvedFailedChecks(i);
            return (
              <Fragment key={i.id}>
                <tr id={`insp-${i.id}`} className={`${fresh?.has(i.id) ? "fresh" : ""}${isOpen ? " expanded" : ""}`}>
                  <td>
                    <button type="button" className="row-btn" aria-expanded={isOpen} onClick={() => toggle(i.id)} aria-label={`${isOpen ? "Hide" : "Show"} details for ${i.id}`}>
                      <Icon name="chevron" size={16} />
                    </button>
                  </td>
                  <td>{fmtTime(i.clientCreatedAt)}{i.hasPendingWrites ? <span className="faint"> (syncing)</span> : null}</td>
                  <td>{i.line}</td>
                  {showBatch && <td><Link to={`/batch/${i.batchId}`}>{i.batchId}</Link></td>}
                  <td>{skuNames[i.skuId] ?? i.skuId}</td>
                  <td><VerdictBadge verdict={resolvedVerdict(i)} />{isCloudResolved(i) && <div className="faint">cloud read</div>}</td>
                  <td><span className={`sev ${i.severity}`}>{i.severity === "NONE" ? "-" : i.severity.toLowerCase()}</span></td>
                  <td className="wrap" style={{ minWidth: 160 }}>{failed.length ? failed.map((id) => checkLabel(id)).join(", ") : <span className="muted">none</span>}</td>
                  <td className="num">{i.confidence == null ? "-" : i.confidence.toFixed(2)}</td>
                  <td><SourceChip {...inspectionChip(i)} /></td>
                  <td className="num">{i.inferenceSource === "NONE" ? "-" : fmtMs(i.latencyMs)}</td>
                  <td>{secondOpinionSummary(i)}</td>
                </tr>
                {isOpen && <Detail i={i} cols={cols} />}
              </Fragment>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
