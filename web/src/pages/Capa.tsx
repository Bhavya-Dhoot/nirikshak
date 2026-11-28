import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import { api } from "../data";
import type { WithId } from "../data/api";
import type { Capa as CapaDoc } from "../domain/models";
import { useLive } from "../hooks/useLive";
import { useApp } from "../hooks/app";
import { SourceChip } from "../components/SourceChip";
import { EmptyState, ErrorState, LoadingState, PageHead } from "../components/States";
import { fmtDateTime, tsToMs } from "../components/format";

function CapaList({ capas }: { capas: WithId<CapaDoc>[] }) {
  return (
    <div className="panel table-wrap">
      <table>
        <thead><tr><th>Created</th><th>Batch</th><th>Status</th><th>Hold advised</th><th /></tr></thead>
        <tbody>
          {capas.map((c) => (
            <tr key={c.id}>
              <td>{fmtDateTime(c.clientCreatedAt)}</td>
              <td><Link to={`/batch/${c.batchId}`}>{c.batchId}</Link></td>
              <td>{c.status === "approved" ? `Approved (${c.decision})` : "Draft, needs approval"}</td>
              <td>{c.report.holdBatch ? "Yes" : "No"}</td>
              <td><Link className="btn sm" to={`/capa/${c.id}`}>Open report</Link></td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function CapaDetail({ capa }: { capa: WithId<CapaDoc> }) {
  const { session, deviceModel } = useApp();
  const r = capa.report;
  const [decision, setDecision] = useState<"hold" | "released">(r.holdBatch ? "hold" : "released");
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState<string | null>(null);
  const isSupervisor = session?.role === "supervisor";
  const approved = capa.status === "approved";

  async function approve() {
    setBusy(true); setErr(null);
    try { await api.approveCapa(capa.id, capa.batchId, decision); } catch (e) { setErr(e instanceof Error ? e.message : String(e)); }
    setBusy(false);
  }
  const evidence = (ids: string[]) => ids.map((id) => (
    <Link key={id} className="mono" style={{ marginRight: 8 }} to={`/batch/${capa.batchId}?focus=${id}`}>{id}</Link>
  ));

  return (
    <>
      <PageHead
        title={`CAPA for batch ${capa.batchId}`}
        actions={<SourceChip inferenceSource={capa.inferenceSource} model={capa.model} hasLocalModel={deviceModel.availability === "available"} latencyMs={capa.latencyMs} />}
      >
        Drafted {fmtDateTime(capa.clientCreatedAt)} from {capa.inspectionIds.length} failed inspections. <Link to={`/batch/${capa.batchId}`}>Open batch</Link>
      </PageHead>

      <div className="grid two">
        <div className="stack">
          <section className="panel"><header><h2>Problem</h2></header><div className="body"><p>{r.problemStatement}</p></div></section>

          <section className="panel"><header><h2>Suspected root causes</h2></header>
            <div className="body"><ol className="list">
              {r.suspectedRootCauses.map((c, i) => (
                <li key={i}>
                  <strong>{c.cause}</strong> <span className="chip neutral">{c.likelihood.toLowerCase()} likelihood</span>
                  <div className="hint">Evidence: {c.evidenceInspectionIds.length ? evidence(c.evidenceInspectionIds) : "none linked"}</div>
                </li>
              ))}
            </ol></div></section>

          <section className="panel"><header><h2>Containment</h2></header><div className="body"><ul className="list">{r.containment.map((x, i) => <li key={i}>{x}</li>)}</ul></div></section>

          <section className="panel"><header><h2>Corrective actions</h2></header>
            <div className="table-wrap"><table>
              <thead><tr><th>Action</th><th>Owner</th><th className="num">Due</th></tr></thead>
              <tbody>{r.correctiveActions.map((a, i) => (
                <tr key={i}><td className="wrap">{a.action}</td><td>{a.owner}</td><td className="num">in {a.dueInDays} {a.dueInDays === 1 ? "day" : "days"}</td></tr>
              ))}</tbody>
            </table></div></section>

          <section className="panel"><header><h2>Preventive actions</h2></header><div className="body"><ul className="list">{r.preventiveActions.map((x, i) => <li key={i}>{x}</li>)}</ul></div></section>
        </div>

        <div className="stack" style={{ alignContent: "start" }}>
          <section className="panel" aria-label="Recommendation">
            <header><h2>Hold recommendation</h2></header>
            <div className="body">
              <p><strong>{r.holdBatch ? "Hold the batch." : "No hold needed."}</strong></p>
              <p className="muted">{r.rationale}</p>
            </div>
          </section>

          <section className="panel" aria-label="Approval">
            <header><h2>Supervisor decision</h2></header>
            <div className="body stack">
              {approved ? (
                <div role="status">
                  <p><strong>Approved. Batch {capa.decision === "hold" ? "is on hold" : "was released"}.</strong></p>
                  <p className="muted">By {capa.approvedBy ?? "unknown"} on {fmtDateTime(tsToMs(capa.approvedAt))}. The phones show the new status.</p>
                </div>
              ) : (
                <>
                  <fieldset style={{ border: 0, padding: 0, margin: 0 }} disabled={!isSupervisor || busy}>
                    <legend className="label hint" style={{ marginBottom: 6 }}>After approval the batch is</legend>
                    <div className="choice">
                      <label><input type="radio" name="decision" checked={decision === "hold"} onChange={() => setDecision("hold")} /> Held</label>
                      <label><input type="radio" name="decision" checked={decision === "released"} onChange={() => setDecision("released")} /> Released</label>
                    </div>
                  </fieldset>
                  <button type="button" className="btn primary" disabled={!isSupervisor || busy} onClick={() => void approve()}>
                    {busy ? "Approving" : decision === "hold" ? "Approve and hold batch" : "Approve and release batch"}
                  </button>
                  {!isSupervisor && <p className="hint">Only supervisors can approve. You joined as {session?.role}.</p>}
                  {err && <div className="callout warn" role="alert" style={{ color: "var(--fail)" }}>{err}</div>}
                </>
              )}
            </div>
          </section>
        </div>
      </div>
    </>
  );
}

export default function Capa() {
  const { capaId } = useParams();
  const capas = useLive<WithId<CapaDoc>[]>((cb, err) => api.onCapas(null, cb, err), []);
  if (capas.loading && !capas.data) return <LoadingState label="Loading CAPA reports" />;
  if (capas.error && !capas.data) return <ErrorState error={capas.error} onRetry={capas.retry} />;
  const list = capas.data ?? [];
  if (!capaId) {
    return (
      <>
        <PageHead title="CAPA reports">Corrective and preventive action reports drafted by the cloud model. Nothing changes on a batch until a supervisor approves.</PageHead>
        {list.length === 0 ? <div className="panel"><EmptyState title="No CAPA reports yet">One is drafted when failures on a batch reach the trigger count, or open a batch and choose Generate CAPA.</EmptyState></div> : <CapaList capas={list} />}
      </>
    );
  }
  const capa = list.find((c) => c.id === capaId);
  if (!capa) return <EmptyState title="CAPA not found"><Link to="/capa">Back to all CAPA reports</Link></EmptyState>;
  return <CapaDetail capa={capa} />;
}
