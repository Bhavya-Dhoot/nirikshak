import { useEffect, useMemo, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../data";
import type { WithId } from "../data/api";
import type { Inspection, Sku, Verdict } from "../domain/models";
import { useLive } from "../hooks/useLive";
import { useApp } from "../hooks/app";
import { InspectionTable } from "../components/InspectionTable";
import { resolvedVerdict } from "../domain/resolved";
import { EmptyState, ErrorState, LoadingState, PageHead } from "../components/States";
import { Icon, NumberCircle, Stamp, Tag, WobblyBox, type IconName, type StampTone } from "../components/doodle";

const COUNTERS: { key: "pass" | "fail" | "review" | "queued"; label: string; tone: "pass" | "fail" | "review" | "ink"; icon: IconName; verdict?: Verdict }[] = [
  { key: "pass", label: "Pass / पास", tone: "pass", icon: "check", verdict: "PASS" },
  { key: "fail", label: "Fail / फेल", tone: "fail", icon: "cross", verdict: "FAIL" },
  { key: "review", label: "Review / जाँचें", tone: "review", icon: "eye", verdict: "NEEDS_REVIEW" },
  { key: "queued", label: "Queued for cloud", tone: "ink", icon: "hourglass" },
];
const STATUS: Record<string, { tone: StampTone; icon: IconName; en: string; hi: string }> = {
  hold: { tone: "fail", icon: "bang", en: "HOLD", hi: "रोका" },
  released: { tone: "pass", icon: "check", en: "RELEASED", hi: "जारी" },
  open: { tone: "neutral", icon: "pencil", en: "OPEN", hi: "खुला" },
};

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
  const rows = scoped.filter((i) => !verdict || resolvedVerdict(i) === verdict);
  const counts = {
    pass: scoped.filter((i) => resolvedVerdict(i) === "PASS").length,
    fail: scoped.filter((i) => resolvedVerdict(i) === "FAIL").length,
    review: scoped.filter((i) => resolvedVerdict(i) === "NEEDS_REVIEW").length,
    queued: scoped.filter((i) => i.secondOpinion?.status === "queued" || i.secondOpinion?.status === "running").length,
  };

  return (
    <>
      <PageHead title="Live feed" actions={<span role="status"><Tag kind="neutral" icon="sync">{online ? "Live" : "Offline, showing saved data"}</Tag></span>}>
        Every inspection from every line, newest first. New rows are highlighted briefly.
      </PageHead>

      <section aria-label="Batches" style={{ marginBottom: 22 }}>
        {batches.data && batches.data.length > 0 && (
          <WobblyBox as="div" className="panel" seed="feed-batches">
          <div className="table-wrap"><table>
              <thead><tr><th>Batch</th><th>Line / shift</th><th>SKU</th><th>Status</th><th className="num">Pass</th><th className="num">Fail</th><th className="num">Review</th></tr></thead>
              <tbody>
                {batches.data.map((b) => (
                  <tr key={b.id}>
                    <td><Link to={`/batch/${b.id}`}>{b.id}</Link></td>
                    <td>{b.line} / {b.shift}</td>
                    <td>{skuNames[b.skuId] ?? b.skuId}</td>
                    <td><Stamp {...(STATUS[b.status] ?? STATUS.open!)} size="sm" /><span className="sr-only">{b.status === "hold" ? "On hold" : b.status === "released" ? "Released" : "Open"}</span></td>
                    <td className="num">{b.passCount}</td><td className="num">{b.failCount}</td><td className="num">{b.reviewCount}</td>
                  </tr>
                ))}
              </tbody>
            </table></div>
          </WobblyBox>
        )}
        {batches.error && !insp.error && <ErrorState error={batches.error} onRetry={batches.retry} />}
      </section>

      <div className="counters" role="group" aria-label="Filter by verdict">
        {COUNTERS.map((c) => (
          <WobblyBox
            as="button" key={c.key} type="button" className="counter" seed={`counter-${c.key}`}
            aria-pressed={c.verdict ? verdict === c.verdict : undefined}
            onClick={() => c.verdict && setVerdict(verdict === c.verdict ? "" : c.verdict)}
          >
            <NumberCircle tone={c.tone} seed={`n-${c.key}`}>{counts[c.key]}</NumberCircle>
            <span className="l"><Icon name={c.icon} size={17} strokeWidth={2.4} />{c.label}</span>
          </WobblyBox>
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

      <WobblyBox as="div" className="panel" seed="feed-live">
        {insp.loading && !insp.data ? <LoadingState label="Loading inspections" />
          : insp.error && !insp.data ? <ErrorState error={insp.error} onRetry={insp.retry} />
          : all.length === 0 ? <EmptyState title="No inspections yet">Scan a pack on a phone and it appears here within seconds.</EmptyState>
          : rows.length === 0 ? <EmptyState title="Nothing matches these filters">Clear a filter to see more inspections.</EmptyState>
          : <InspectionTable rows={rows} skuNames={skuNames} fresh={fresh} />}
      </WobblyBox>
      {insp.error && insp.data && <p className="hint" role="alert" style={{ color: "var(--fail)" }}>Live updates stopped: {insp.error.message}</p>}
    </>
  );
}
