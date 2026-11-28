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
import { Banner, Highlighter, Icon, NumberCircle, Stamp, StampButton, WobblyBox } from "../components/doodle";

function CapaList({ capas }: { capas: WithId<CapaDoc>[] }) {
  return (
    <WobblyBox className="panel" seed="capa-list">
      <div className="table-wrap">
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
    </WobblyBox>
  );
}

function Checklist({ items }: { items: string[] }) {
  return (
    <ul className="checklist">
      {items.map((x, i) => <li key={i}><Icon name="box" size={20} /><span>{x}</span></li>)}
    </ul>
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
        Drafted {fmtDateTime(capa.clientCreatedAt)} from {capa.inspectionIds.length} inspections on this batch. <Link to={`/batch/${capa.batchId}`}>Open batch</Link>
      </PageHead>

      <div className="capa-grid">
        <div className="stack">
          <WobblyBox as="section" className="panel problem" seed="capa-problem">
            <Banner as="h2" tone="section">Problem</Banner>
            <p>{r.problemStatement}</p>
          </WobblyBox>

          <section aria-label="Suspected root causes" className="stack" style={{ gap: 16 }}>
            <Banner as="h2" tone="section">Suspected root causes</Banner>
            <ol className="stack" style={{ gap: 16, listStyle: "none", margin: 0, padding: 0 }}>
              {r.suspectedRootCauses.map((c, i) => (
                <li key={i}>
                  <WobblyBox className="cause" seed={`cause-${i}`}>
                    <NumberCircle seed={`cause-n-${i}`}>{i + 1}</NumberCircle>
                    <div>
                      <strong>{c.cause}</strong><span className="likely">{c.likelihood.toLowerCase()} likelihood</span>
                      <div className="hint" style={{ marginTop: 4 }}>Evidence: {c.evidenceInspectionIds.length ? evidence(c.evidenceInspectionIds) : "none linked"}</div>
                    </div>
                  </WobblyBox>
                </li>
              ))}
            </ol>
          </section>

          <WobblyBox as="section" className="panel" seed="capa-containment">
            <header><Banner as="h2" tone="section">Containment</Banner></header>
            <div className="body"><Checklist items={r.containment} /></div>
          </WobblyBox>

          <WobblyBox as="section" className="panel" seed="capa-corrective">
            <header><Banner as="h2" tone="section">Corrective actions</Banner></header>
            <div className="body">
              <ul className="checklist">
                {r.correctiveActions.map((a, i) => (
                  <li key={i}>
                    <Icon name="box" size={20} />
                    <span>{a.action}<span className="meta">Owner: {a.owner} · due in {a.dueInDays} {a.dueInDays === 1 ? "day" : "days"}</span></span>
                  </li>
                ))}
              </ul>
            </div>
          </WobblyBox>

          <WobblyBox as="section" className="panel" seed="capa-preventive">
            <header><Banner as="h2" tone="section">Preventive actions</Banner></header>
            <div className="body"><Checklist items={r.preventiveActions} /></div>
          </WobblyBox>
        </div>

        <div className="stack" style={{ alignContent: "start" }}>
          <WobblyBox as="section" className="panel" aria-label="Recommendation" seed="capa-reco">
            <header><Banner as="h2" tone="section">Hold recommendation</Banner></header>
            <div className="body reco">
              {r.holdBatch
                ? <Stamp tone="fail" icon="bang" en="HOLD" hi="रोकें" size="lg" seed="capa-hold" />
                : <Stamp tone="pass" icon="check" en="NO HOLD" hi="रोक नहीं" size="lg" seed="capa-nohold" />}
              <p style={{ margin: 0, fontSize: 18 }}><strong className="hand">{r.holdBatch ? <Highlighter>Hold the batch.</Highlighter> : "No hold needed."}</strong></p>
              <p className="muted" style={{ margin: 0 }}>{r.rationale}</p>
            </div>
          </WobblyBox>

          <WobblyBox as="section" className="panel" aria-label="Approval" seed="capa-approval">
            <header><Banner as="h2" tone="section">Supervisor decision</Banner></header>
            <div className="body stack">
              {approved ? (
                <div role="status">
                  <Stamp tone={capa.decision === "hold" ? "fail" : "pass"} icon="check" en="APPROVED" hi="मंज़ूर" size="md" seed="capa-approved" />
                  <p style={{ marginTop: 12 }}><strong>Approved. Batch {capa.decision === "hold" ? "is on hold" : "was released"}.</strong></p>
                  <p className="muted">By {capa.approvedBy ?? "unknown"} on {fmtDateTime(tsToMs(capa.approvedAt))}. The phones show the new status.</p>
                </div>
              ) : (
                <>
                  <fieldset style={{ border: 0, padding: 0, margin: 0 }} disabled={!isSupervisor || busy}>
                    <legend className="label hint hand" style={{ marginBottom: 6, fontSize: 15 }}>After approval the batch is</legend>
                    <div className="choice">
                      <label><input type="radio" name="decision" checked={decision === "hold"} onChange={() => setDecision("hold")} /> <span>Held</span></label>
                      <label><input type="radio" name="decision" checked={decision === "released"} onChange={() => setDecision("released")} /> <span>Released</span></label>
                    </div>
                  </fieldset>
                  <div>
                    <StampButton tone={decision === "hold" ? "hold" : "release"} hi="मंज़ूर करें" disabled={!isSupervisor || busy} onClick={() => void approve()}>
                      {busy ? "Approving" : decision === "hold" ? "Approve and hold batch" : "Approve and release batch"}
                    </StampButton>
                  </div>
                  {!isSupervisor && <p className="hint">Only supervisors can approve. You joined as {session?.role}.</p>}
                  {err && <div className="callout warn" role="alert" style={{ color: "var(--fail)" }}>{err}</div>}
                </>
              )}
            </div>
          </WobblyBox>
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
        {list.length === 0 ? <WobblyBox className="panel" seed="capa-empty"><EmptyState title="No CAPA reports yet">One is drafted when failures on a batch reach the trigger count, or open a batch and choose Generate CAPA.</EmptyState></WobblyBox> : <CapaList capas={list} />}
      </>
    );
  }
  const capa = list.find((c) => c.id === capaId);
  if (!capa) return <EmptyState title="CAPA not found"><Link to="/capa">Back to all CAPA reports</Link></EmptyState>;
  return <CapaDetail capa={capa} />;
}
