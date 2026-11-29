import { useEffect, useMemo, useState } from "react";
import { Link, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { api } from "../data";
import type { WithId } from "../data/api";
import type { Batch as BatchDoc, Capa as CapaDoc, Inspection, Sku } from "../domain/models";
import { DEFECT_LABELS } from "../domain/taxonomy";
import { isCloudResolved, resolvedVerdict } from "../domain/resolved";
import { useLive } from "../hooks/useLive";
import { useApp } from "../hooks/app";
import { InspectionTable } from "../components/InspectionTable";
import { SecondOpinionDiff } from "../components/SecondOpinionDiff";
import { SourceChip } from "../components/SourceChip";
import { VerdictBadge } from "../components/VerdictBadge";
import { EmptyState, ErrorState, LoadingState, PageHead } from "../components/States";
import { Banner, HandLine, Highlighter, Icon, MarkerBar, Stamp, WobblyBox, axisCat, axisNum, gridProps, inkLine, tooltipStyle, type IconName, type StampTone } from "../components/doodle";
import { checkLabel, fmtDateTime, fmtMs, fmtPct, fmtTime } from "../components/format";

function BarsPanel({ title, data, empty }: { title: string; data: { name: string; value: number }[]; empty: string }) {
  return (
    <WobblyBox as="section" className="panel" aria-label={title} seed={`bars-${title}`}>
      <header><Banner as="h2" tone="section">{title}</Banner></header>
      <div className="body">
        {data.length === 0 ? <p className="muted">{empty}</p> : (
          <>
            <div className="chart-box" style={{ height: 30 + data.length * 34 }} aria-hidden="true">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data} layout="vertical" margin={{ left: 8, right: 24, top: 4, bottom: 4 }}>
                  <CartesianGrid horizontal={false} {...gridProps} />
                  <XAxis type="number" allowDecimals={false} tick={axisNum} stroke={inkLine} />
                  <YAxis type="category" dataKey="name" width={150} tick={axisCat} stroke={inkLine} />
                  <Tooltip cursor={{ fill: "var(--marker-1)" }} contentStyle={tooltipStyle} />
                  <Bar dataKey="value" name="Packs" fill="var(--stamp-fail)" shape={<MarkerBar />} isAnimationActive={false} label={{ position: "right", fill: "var(--ink)", fontSize: 12, fontFamily: "var(--font-data)" }} />
                </BarChart>
              </ResponsiveContainer>
            </div>
            <table className="sr-only"><caption>{title}</caption><tbody>{data.map((d) => <tr key={d.name}><td>{d.name}</td><td>{d.value}</td></tr>)}</tbody></table>
          </>
        )}
      </div>
    </WobblyBox>
  );
}

const STATUS_STAMP: Record<string, { tone: StampTone; icon: IconName; en: string; hi: string }> = {
  hold: { tone: "fail", icon: "bang", en: "HOLD", hi: "रोका" },
  released: { tone: "pass", icon: "check", en: "RELEASED", hi: "जारी" },
  open: { tone: "neutral", icon: "pencil", en: "OPEN", hi: "खुला" },
};

export default function Batch() {
  const { batchId = "" } = useParams();
  const nav = useNavigate();
  const [search] = useSearchParams();
  const { session, routing, online } = useApp();
  const batch = useLive<WithId<BatchDoc> | null>((cb, err) => api.onBatch(batchId, cb, err), [batchId]);
  const insp = useLive<WithId<Inspection>[]>((cb, err) => api.onInspections({ batchId, limit: 500 }, cb, err), [batchId]);
  const capas = useLive<WithId<CapaDoc>[]>((cb, err) => api.onCapas(batchId, cb, err), [batchId]);
  const [skus, setSkus] = useState<WithId<Sku>[]>([]);
  useEffect(() => { api.getSkus().then(setSkus).catch(() => setSkus([])); }, []);
  const skuNames = useMemo(() => Object.fromEntries(skus.map((s) => [s.id, s.name])), [skus]);

  const [statusBusy, setStatusBusy] = useState(false);
  const [statusErr, setStatusErr] = useState<string | null>(null);
  const [genBusy, setGenBusy] = useState(false);
  const [genErr, setGenErr] = useState<string | null>(null);

  const focus = (search.get("focus") ?? "").split(",").filter(Boolean);
  useEffect(() => {
    if (!insp.data || focus.length === 0) return;
    document.getElementById(`insp-${focus[0]}`)?.scrollIntoView({ block: "center" });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [insp.loading]);

  if (batch.loading && !batch.data) return <LoadingState label="Loading batch" />;
  if (batch.error && !batch.data) return <ErrorState error={batch.error} onRetry={batch.retry} />;
  const b = batch.data;
  if (!b) return <EmptyState title="Batch not found"><Link to="/">Back to the live feed</Link></EmptyState>;

  const rows = [...(insp.data ?? [])].sort((x, y) => y.clientCreatedAt - x.clientCreatedAt);
  const total = rows.length;
  const failures = rows.filter((r) => resolvedVerdict(r) === "FAIL");
  const byDefect: Record<string, number> = {};
  for (const f of failures) { const k = f.defectClass ? DEFECT_LABELS[f.defectClass] : "Unclassified"; byDefect[k] = (byDefect[k] ?? 0) + 1; }
  const byCheck: Record<string, number> = {};
  for (const r of rows) for (const c of (isCloudResolved(r) ? r.secondOpinion?.checks ?? [] : r.checks)) if (!c.pass && c.severity !== "REVIEW") byCheck[checkLabel(c.id)] = (byCheck[checkLabel(c.id)] ?? 0) + 1;
  const toData = (o: Record<string, number>) => Object.entries(o).map(([name, value]) => ({ name, value })).sort((a, c) => c.value - a.value);
  const passRate = total ? b.passCount / (b.passCount + b.failCount + b.reviewCount || 1) : null;
  const threshold = routing?.config.capa_trigger_fail_count ?? 3;
  const withSecond = rows.filter((r) => r.secondOpinion);

  const t0 = rows.length ? rows[rows.length - 1]!.clientCreatedAt : 0;
  const t1 = rows.length ? rows[0]!.clientCreatedAt : 1;
  const span = Math.max(1, t1 - t0);

  async function setStatus(s: "hold" | "released") {
    setStatusBusy(true); setStatusErr(null);
    try { await api.setBatchStatus(batchId, s); } catch (e) { setStatusErr(e instanceof Error ? e.message : String(e)); }
    setStatusBusy(false);
  }
  async function generate() {
    setGenBusy(true); setGenErr(null);
    try { const r = await api.generateCapa(batchId); nav(`/capa/${r.capaId}`); }
    catch (e) { setGenErr(e instanceof Error ? e.message : String(e)); setGenBusy(false); }
  }

  return (
    <>
      <PageHead
        title={`Batch ${batchId}`}
        actions={
          <>
            <span role="status" style={{ padding: "0 6px" }}>
              <Stamp key={b.status} {...(STATUS_STAMP[b.status] ?? STATUS_STAMP.open!)} size="md" seed={b.status} />
              <span className="sr-only">{b.status === "hold" ? "On hold" : b.status === "released" ? "Released" : "Open"}</span>
            </span>
            <button type="button" className="btn danger" disabled={statusBusy || b.status === "hold"} onClick={() => void setStatus("hold")}>Hold batch</button>
            <button type="button" className="btn" disabled={statusBusy || b.status === "released"} onClick={() => void setStatus("released")}>Release batch</button>
          </>
        }
      >
        {skuNames[b.skuId] ?? b.skuId} · {b.line} · shift {b.shift}
        {b.statusChangedAt ? ` · status changed ${fmtDateTime(typeof b.statusChangedAt === "number" ? b.statusChangedAt : null)}` : ""}
      </PageHead>
      {statusErr && <p className="callout warn" role="alert" style={{ color: "var(--fail)" }}>{statusErr}</p>}

      <div className="stats section-gap">
        <WobblyBox className="panel stat" seed="b-pass"><div className="l">Pass rate</div><div className="n">{fmtPct(passRate)}</div><div className="s">{b.passCount} of {b.passCount + b.failCount + b.reviewCount} packs</div></WobblyBox>
        <WobblyBox className="panel stat" seed="b-fail"><div className="l">Failed / फेल</div><div className="n" style={{ color: "var(--fail)" }}>{b.failCount > 0 ? <Highlighter>{b.failCount}</Highlighter> : b.failCount}</div><div className="s">CAPA triggers at {threshold}</div></WobblyBox>
        <WobblyBox className="panel stat" seed="b-review"><div className="l">Review / जाँचें</div><div className="n" style={{ color: "var(--review)" }}>{b.reviewCount}</div><div className="s">need a human look</div></WobblyBox>
        <WobblyBox className="panel stat" seed="b-second"><div className="l">Second opinions</div><div className="n">{withSecond.length}</div><div className="s">{withSecond.filter((r) => r.secondOpinion?.status === "queued").length} waiting for cloud</div></WobblyBox>
      </div>

      <div className="grid two section-gap">
        <BarsPanel title="Failures by defect class" data={toData(byDefect)} empty="No failed packs in this batch." />
        <BarsPanel title="Failures by failed check" data={toData(byCheck)} empty="No failed checks in this batch." />
      </div>

      <WobblyBox as="section" className="panel section-gap" aria-label="Timeline" seed="b-timeline">
        <header><Banner as="h2" tone="section">Timeline</Banner><span className="hint">{rows.length ? `${fmtTime(t0)} to ${fmtTime(t1)}` : ""}</span></header>
        <div className="body">
          {rows.length === 0 ? <p className="muted">No inspections yet.</p> : (
            <div className="timeline" role="img" aria-label={`${total} inspections: ${b.passCount} pass, ${b.failCount} fail, ${b.reviewCount} review`}>
              {([["PASS", "Pass / पास", "pass"], ["FAIL", "Fail / फेल", "fail"], ["NEEDS_REVIEW", "Review / जाँचें", "review"]] as const).map(([v, label, cls]) => (
                <div className="lane" key={v}>
                  <span className="hint">{label}</span>
                  <div className="track">
                    <HandLine seed={`lane-${v}`} />
                    {rows.filter((r) => resolvedVerdict(r) === v).map((r) => (
                      <span key={r.id} className={`dot ${cls}`} style={{ left: `${total === 1 ? 50 : 3 + ((r.clientCreatedAt - t0) / span) * 94}%` }} title={`${fmtTime(r.clientCreatedAt)} ${r.id}`}><Icon name={v === "PASS" ? "check" : v === "FAIL" ? "cross" : "eye"} size={12} strokeWidth={3} /></span>
                    ))}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </WobblyBox>

      <WobblyBox as="section" className="panel section-gap" aria-label="CAPA" seed="b-capa">
        <header>
          <Banner as="h2" tone="section">CAPA</Banner>
          <button type="button" className="btn primary" disabled={genBusy || failures.length === 0} onClick={() => void generate()}>
            {genBusy ? "Asking the cloud model" : "Generate CAPA"}
          </button>
        </header>
        <div className="body stack">
          {genBusy && <div className="progress indeterminate" role="progressbar" aria-label="Generating CAPA"><span /></div>}
          {genErr && <div className="callout warn" role="alert" style={{ color: "var(--fail)" }}>{genErr}</div>}
          {!online && <p className="hint">Offline. A CAPA needs the cloud, so generating one now queues it.</p>}
          {capas.loading && !capas.data ? <LoadingState label="Loading CAPA reports" />
            : capas.error ? <ErrorState error={capas.error} onRetry={capas.retry} />
            : (capas.data ?? []).length === 0 ? (
              <p className="muted">No CAPA yet. One is drafted automatically once {threshold} packs fail on a batch, or generate it now{failures.length === 0 ? " (needs at least one failed pack)" : ""}.</p>
            ) : (
              <div className="table-wrap"><table>
                <thead><tr><th>Created</th><th>Status</th><th>Hold advised</th><th>Where it ran</th><th /></tr></thead>
                <tbody>{(capas.data ?? []).map((c) => (
                  <tr key={c.id}>
                    <td>{fmtDateTime(c.clientCreatedAt)}</td>
                    <td>{c.status === "approved" ? `Approved (${c.decision})` : "Draft, needs approval"}</td>
                    <td>{c.report.holdBatch ? "Yes" : "No"}</td>
                    <td><SourceChip inferenceSource={c.inferenceSource} model={c.model} hasLocalModel latencyMs={c.latencyMs} /></td>
                    <td><Link className="btn sm" to={`/capa/${c.id}`}>Open report</Link></td>
                  </tr>))}</tbody>
              </table></div>
            )}
        </div>
      </WobblyBox>

      {withSecond.length > 0 && (
        <WobblyBox as="section" className="panel section-gap" aria-label="Second opinions" seed="b-second-opinions">
          <header><Banner as="h2" tone="section">Second opinions: device vs cloud</Banner><span className="hint">The device verdict is never overwritten.</span></header>
          <div className="body stack">
            {withSecond.map((r) => (
              <details key={r.id}>
                <summary style={{ minHeight: 44, display: "flex", alignItems: "center", gap: 12, cursor: "pointer", flexWrap: "wrap" }}>
                  <VerdictBadge verdict={r.verdict} />
                  <span className="mono">{r.id}</span>
                  <span className="muted">{fmtTime(r.clientCreatedAt)} · {r.secondOpinion?.status === "done" ? (r.secondOpinion.result?.agreesWithDevice ? "cloud agrees" : "cloud differs") : "waiting for cloud"}</span>
                </summary>
                <div style={{ paddingTop: 8 }}><SecondOpinionDiff insp={r} /></div>
              </details>
            ))}
          </div>
        </WobblyBox>
      )}

      <WobblyBox as="section" className="panel" aria-label="Inspections" seed="b-inspections">
        <header><Banner as="h2" tone="section">Inspections</Banner><span className="hint">{total} total · avg on-device latency {fmtMs(avg(rows.filter((r) => r.inferenceSource === "ON_DEVICE").map((r) => r.latencyMs)))}</span></header>
        {insp.loading && !insp.data ? <LoadingState label="Loading inspections" />
          : insp.error ? <ErrorState error={insp.error} onRetry={insp.retry} />
          : rows.length === 0 ? <EmptyState title="No inspections for this batch yet" />
          : <InspectionTable rows={rows} skuNames={skuNames} showBatch={false} initiallyOpen={focus} />}
      </WobblyBox>
      {session?.role !== "supervisor" && <p className="hint">You joined as {session?.role}. Hold and release are meant for supervisors.</p>}
    </>
  );
}

function avg(xs: number[]): number | null {
  return xs.length ? Math.round(xs.reduce((a, c) => a + c, 0) / xs.length) : null;
}
