import { useState } from "react";
import { api } from "../data";
import type { EvalRow } from "../data/api";
import { useApp } from "../hooks/app";
import { SourceChip } from "../components/SourceChip";
import { VerdictBadge } from "../components/VerdictBadge";
import { PageHead } from "../components/States";
import { fmtMs, fmtPct } from "../components/format";
import { evalMarkdown, summarize } from "./evalSummary";
import { Highlighter, Icon, WobblyBox } from "../components/doodle";

type Mode = "preferred" | "cloud";
const TITLE: Record<Mode, string> = { preferred: "On-device preferred", cloud: "Forced cloud" };

export default function Eval() {
  const { deviceModel } = useApp();
  const [results, setResults] = useState<Partial<Record<Mode, EvalRow[]>>>({});
  const [running, setRunning] = useState<Mode | null>(null);
  const [progress, setProgress] = useState({ done: 0, total: 0 });
  const [err, setErr] = useState<string | null>(null);
  const [view, setView] = useState<Mode>("preferred");
  const [copied, setCopied] = useState<"ok" | "fail" | null>(null);

  async function run(mode: Mode) {
    setRunning(mode); setErr(null); setProgress({ done: 0, total: 0 }); setView(mode);
    try {
      const rows = await api.runEval({ forceCloud: mode === "cloud", onProgress: (done, total) => setProgress({ done, total }) });
      setResults((r) => ({ ...r, [mode]: rows }));
    } catch (e) { setErr(e instanceof Error ? e.message : String(e)); }
    setRunning(null);
  }

  const rows = results[view];
  const s = rows ? summarize(rows) : null;
  const md = (["preferred", "cloud"] as Mode[]).filter((m) => results[m]).map((m) => evalMarkdown(`Seed evaluation, ${TITLE[m]}`, results[m]!)).join("\n\n");

  async function copy() {
    try { await navigator.clipboard.writeText(md); setCopied("ok"); } catch { setCopied("fail"); }
  }

  const pct = progress.total ? (progress.done / progress.total) * 100 : 0;
  return (
    <>
      <PageHead title="Evaluation">Run the seed label images through the same router the app uses, once preferring the on-device model and once forcing the cloud. Results can be pasted into docs/RESULTS.md.</PageHead>

      <WobblyBox className="panel section-gap" seed="eval-controls">
        <div className="body noborder">
          <div className="actions">
            <button type="button" className="btn primary" disabled={!!running} onClick={() => void run("preferred")}><Icon name="phone" size={17} />{running === "preferred" ? "Running" : "Run on-device preferred"}</button>
            <button type="button" className="btn" disabled={!!running} onClick={() => void run("cloud")}><Icon name="cloud" size={17} />{running === "cloud" ? "Running" : "Run forced cloud"}</button>
            <button type="button" className="btn" disabled={!md || !!running} onClick={() => void copy()}>Copy as markdown</button>
            <span role="status" className="hint">{copied === "ok" ? "Copied. Paste it into docs/RESULTS.md." : copied === "fail" ? "Copy was blocked by the browser. Select the table text instead." : ""}</span>
          </div>
          {deviceModel.availability !== "available" && <p className="hint" style={{ marginTop: 8 }}>No on-device model is ready, so the on-device preferred run will use the cloud for every label.</p>}
          {running && (
            <div style={{ marginTop: 12 }}>
              <div className="hint">{TITLE[running]}: {progress.done} of {progress.total || "?"} labels</div>
              <div className="progress" role="progressbar" aria-label="Evaluation progress" aria-valuenow={Math.round(pct)} aria-valuemin={0} aria-valuemax={100}><span style={{ width: `${pct}%` }} /></div>
            </div>
          )}
          {err && <div className="callout warn" role="alert" style={{ color: "var(--fail)", marginTop: 12 }}>{err}</div>}
        </div>
      </WobblyBox>

      {!rows && !running && <WobblyBox className="panel" seed="eval-empty"><div className="state"><Icon name="flask" size={30} /><strong>No evaluation run yet</strong>Choose a run above. It takes a few seconds per ten labels.</div></WobblyBox>}

      {s && rows && (
        <>
          <div className="actions tabs" role="tablist" aria-label="Run">
            {(["preferred", "cloud"] as Mode[]).map((m) => (
              <button key={m} type="button" role="tab" aria-selected={view === m} className={`btn sm${view === m ? " primary" : ""}`} disabled={!results[m]} onClick={() => setView(m)}>{TITLE[m]}</button>
            ))}
          </div>
          <div className="stats section-gap">
            <WobblyBox className="panel stat" seed="e-field"><div className="l">Field accuracy</div><div className="n">{fmtPct(s.fieldAccuracy, 1)}</div><div className="s">{s.rows} labels, 8 fields each</div></WobblyBox>
            <WobblyBox className="panel stat" seed="e-verdict"><div className="l">Verdict accuracy</div><div className="n"><Highlighter>{fmtPct(s.verdictAccuracy, 1)}</Highlighter></div><div className="s">{s.errors} errored</div></WobblyBox>
            <WobblyBox className="panel stat" seed="e-dev"><div className="l">On-device latency</div><div className="n">{fmtMs(s.perPath.ON_DEVICE.medianMs)}</div><div className="s">P90 {fmtMs(s.perPath.ON_DEVICE.p90Ms)} · {s.perPath.ON_DEVICE.runs} runs</div></WobblyBox>
            <WobblyBox className="panel stat" seed="e-cloud"><div className="l">Cloud latency</div><div className="n">{fmtMs(s.perPath.IN_CLOUD.medianMs)}</div><div className="s">P90 {fmtMs(s.perPath.IN_CLOUD.p90Ms)} · {s.perPath.IN_CLOUD.runs} runs</div></WobblyBox>
          </div>
          <WobblyBox className="panel" seed="e-table"><div className="table-wrap">
            <table>
              <thead><tr><th>File</th><th>SKU</th><th>Expected</th><th>Got</th><th>Failed checks</th><th className="num">Fields</th><th>Where it ran</th><th className="num">Latency</th></tr></thead>
              <tbody>{rows.map((r) => (
                <tr key={r.file}>
                  <td className="mono">{r.file}</td><td>{r.skuId}</td>
                  <td><VerdictBadge verdict={r.expectedVerdict} /></td>
                  <td>{r.error ? <span style={{ color: "var(--fail)" }}>Error: {r.error}</span> : r.verdict ? <><VerdictBadge verdict={r.verdict} />{r.verdict !== r.expectedVerdict && <span className="diff-yes"> mismatch</span>}</> : "-"}</td>
                  <td className="wrap">{r.failedChecks.join(", ") || <span className="muted">none</span>}</td>
                  <td className="num">{r.fieldsCorrect}/{r.fieldsTotal}</td>
                  <td><SourceChip inferenceSource={r.inferenceSource} model={r.model} hasLocalModel={deviceModel.availability === "available"} /></td>
                  <td className="num">{fmtMs(r.latencyMs)}</td>
                </tr>))}</tbody>
            </table>
          </div></WobblyBox>
        </>
      )}
    </>
  );
}
