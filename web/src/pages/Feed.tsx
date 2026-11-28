import { useEffect, useMemo, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../data";
import type { WithId } from "../data/api";
import type { Inspection, Sku, Verdict } from "../domain/models";
import { useLive } from "../hooks/useLive";
import { useApp } from "../hooks/app";
import { InspectionTable } from "../components/InspectionTable";
import { EmptyState, ErrorState, LoadingState, PageHead } from "../components/States";

const COUNTERS: { key: "pass" | "fail" | "review" | "queued"; label: string; color: string; verdict?: Verdict }[] = [
  { key: "pass", label: "Pass / पास", color: "var(--pass)", verdict: "PASS" },
  { key: "fail", label: "Fail / फेल", color: "var(--fail)", verdict: "FAIL" },
  { key: "review", label: "Review / जाँचें", color: "var(--review)", verdict: "NEEDS_REVIEW" },
  { key: "queued", label: "Queued for cloud", color: "var(--queued)" },
];

export default function Feed() {
  const { online } = useApp();
  const batches = useLive(api.onBatches.bind(api), []);
  const insp = useLive<WithId<Inspection>[]>((cb, err) => api.onInspections({ limit: 300 }, cb, err), []);
  const [skus, setSkus] = useState<WithId<Sku>[]>([]);
  useEffect(() => { api.getSkus().then(setSkus).catch(() => setSkus([])); }, []);
  const skuNames = useMemo(() => Object.fromEntries(skus.map((s) => [s.id, s.name])), [skus]);

  const [line, setLine] = useState("");
  const [sku, setSku] = useState("");
  const [verdict, setVerdict] = useState<"" | Verdict>("");

  // Highlight rows that arrive after the first snapshot.
  const seen = useRef<Set<string> | null>(null);
  const [fresh, setFresh] = useState<Set<string>>(new Set());
  useEffect(() => {
    if (!insp.data) return;
    const ids = new Set(insp.data.map((i) => i.id));
    if (seen.current === null) { seen.current = ids; return; }
    const added = [...ids].filter((id) => !seen.current!.has(id));
    seen.current = ids;
    if (added.length === 0) return;
    setFresh((f) => new Set([...f, ...added]));
    const t = setTimeout(() => setFresh((f) => { const n = new Set(f); added.forEach((a) => n.delete(a)); return n; }), 4000);
    return () => clearTimeout(t);
  }, [insp.data]);

  const all = insp.data ?? [];
  const lines = [...new Set([...(batches.data ?? []).map((b) => b.line), ...all.map((i) => i.line)])].sort();
  const scoped = all.filter((i) => (!line || i.line === line) && (!sku || i.skuId === sku));
  const rows = scoped.filter((i) => !verdict || i.verdict === verdict);
  const counts = {
    pass: scoped.filter((i) => i.verdict === "PASS").length,
    fail: scoped.filter((i) => i.verdict === "FAIL").length,
    review: scoped.filter((i) => i.verdict === "NEEDS_REVIEW").length,
    queued: scoped.filter((i) => i.secondOpinion?.status === "queued" || i.secondOpinion?.status === "running").length,
  };

  return (
    <>
      <PageHead title="Live feed" actions={<span className="chip neutral" role="status"><i aria-hidden="true" />{online ? "Live" : "Offline, showing saved data"}</span>}>
        Every inspection from every line, newest first. New rows are highlighted briefly.
      </PageHead>

      <section aria-label="Batches" style={{ marginBottom: 14 }}>
        {batches.data && batches.data.length > 0 && (
          <div className="table-wrap panel">
            <table>
              <thead><tr><th>Batch</th><th>Line / shift</th><th>SKU</th><th>Status</th><th className="num">Pass</th><th className="num">Fail</th><th className="num">Review</th></tr></thead>
              <tbody>
                {batches.data.map((b) => (
                  <tr key={b.id}>
                    <td><Link to={`/batch/${b.id}`}>{b.id}</Link></td>
                    <td>{b.line} / {b.shift}</td>
                    <td>{skuNames[b.skuId] ?? b.skuId}</td>
                    <td><span className={`status-pill ${b.status}`}>{b.status === "hold" ? "On hold" : b.status === "released" ? "Released" : "Open"}</span></td>
                    <td className="num">{b.passCount}</td><td className="num">{b.failCount}</td><td className="num">{b.reviewCount}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {batches.error && !insp.error && <ErrorState error={batches.error} onRetry={batches.retry} />}
      </section>

      <div className="counters" role="group" aria-label="Filter by verdict">
        {COUNTERS.map((c) => (
          <button
            key={c.key} type="button" className="counter" style={{ ["--c" as string]: c.color }}
            aria-pressed={c.verdict ? verdict === c.verdict : undefined}
            onClick={() => c.verdict && setVerdict(verdict === c.verdict ? "" : c.verdict)}
          >
            <span className="n">{counts[c.key]}</span><span className="l">{c.label}</span>
          </button>
        ))}
      </div>

      <div className="filters">
        <div className="field"><label htmlFor="f-line">Line</label>
          <select id="f-line" value={line} onChange={(e) => setLine(e.target.value)}>
            <option value="">All lines</option>{lines.map((l) => <option key={l}>{l}</option>)}
          </select></div>
        <div className="field"><label htmlFor="f-sku">SKU</label>
          <select id="f-sku" value={sku} onChange={(e) => setSku(e.target.value)}>
            <option value="">All SKUs</option>{skus.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </select></div>
        <div className="field"><label htmlFor="f-verdict">Verdict</label>
          <select id="f-verdict" value={verdict} onChange={(e) => setVerdict(e.target.value as "" | Verdict)}>
            <option value="">All verdicts</option><option value="PASS">Pass</option><option value="FAIL">Fail</option><option value="NEEDS_REVIEW">Review</option>
          </select></div>
        {(line || sku || verdict) && <button type="button" className="btn" onClick={() => { setLine(""); setSku(""); setVerdict(""); }}>Clear filters</button>}
      </div>

      <div className="panel">
        {insp.loading && !insp.data ? <LoadingState label="Loading inspections" />
          : insp.error && !insp.data ? <ErrorState error={insp.error} onRetry={insp.retry} />
          : all.length === 0 ? <EmptyState title="No inspections yet">Scan a pack on a phone and it appears here within seconds.</EmptyState>
          : rows.length === 0 ? <EmptyState title="Nothing matches these filters">Clear a filter to see more inspections.</EmptyState>
          : <InspectionTable rows={rows} skuNames={skuNames} fresh={fresh} />}
      </div>
      {insp.error && insp.data && <p className="hint" role="alert" style={{ color: "var(--fail)" }}>Live updates stopped: {insp.error.message}</p>}
    </>
  );
}
