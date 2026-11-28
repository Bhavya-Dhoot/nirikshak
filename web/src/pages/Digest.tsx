import { useState } from "react";
import { api } from "../data";
import type { RouterRun, ShiftStats } from "../data/api";
import { useApp } from "../hooks/app";
import { SourceChip } from "../components/SourceChip";
import { PageHead } from "../components/States";
import { REASON_TEXT, fmtMs } from "../components/format";
import { DEFECT_LABELS } from "../domain/taxonomy";
import type { DefectClass } from "../domain/models";
import { Banner, FatArrow, Gauge, Highlighter, Icon, WobblyBox } from "../components/doodle";

type Result = RouterRun<string> & { stats: ShiftStats };

export default function Digest() {
  const { routing, online, deviceModel } = useApp();
  const [shift, setShift] = useState("");
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState<string | null>(null);
  const [res, setRes] = useState<Result | null>(null);
  const budget = routing?.config.max_ondevice_tokens_web ?? 6000;

  async function generate() {
    setBusy(true); setErr(null);
    try { setRes(await api.generateDigest(shift || null)); }
    catch (e) { setErr(e instanceof Error ? e.message : String(e)); }
    setBusy(false);
  }

  return (
    <>
      <PageHead title="Shift digest">
        A short written summary of the shift. It runs on-device when the input fits the web token budget, and in the cloud when it does not.
      </PageHead>

      <WobblyBox className="panel section-gap" seed="digest-form">
        <div className="body filters" style={{ marginBottom: 0 }}>
          <div className="field"><label htmlFor="shift">Shift</label>
            <select id="shift" value={shift} onChange={(e) => setShift(e.target.value)} disabled={busy}>
              <option value="">All shifts today</option><option value="A">Shift A</option><option value="B">Shift B</option>
            </select></div>
          <button type="button" className="btn primary" onClick={() => void generate()} disabled={busy}><Icon name="pencil" size={17} />{busy ? "Writing digest" : "Generate digest"}</button>
          {!online && <span className="hint">Offline. A digest too large for the device is queued for the cloud.</span>}
          {deviceModel.availability !== "available" && <span className="hint">No on-device model yet, so the cloud will write it.</span>}
        </div>
        {busy && <div className="progress indeterminate" role="progressbar" aria-label="Generating digest" style={{ margin: "0 18px 16px" }}><span /></div>}
      </WobblyBox>

      {err && <div className="callout warn section-gap" role="alert" style={{ color: "var(--fail)" }}>{err}</div>}

      {!res && !busy && !err && (
        <WobblyBox className="panel" seed="digest-empty"><div className="state"><Icon name="digest" size={30} /><strong>No digest yet</strong>Choose a shift and generate one. The routing decision is explained next to the result.</div></WobblyBox>
      )}

      {res && (
        <div className="grid two">
          <WobblyBox as="section" className="panel" aria-label="Digest text" seed="digest-text">
            <header><Banner as="h2" tone="section">Digest</Banner><SourceChip inferenceSource={res.inferenceSource} model={res.model} hasLocalModel={deviceModel.availability === "available"} latencyMs={res.latencyMs} /></header>
            <div className="body"><p className="digest-text">{res.data}</p></div>
          </WobblyBox>

          <div className="stack" style={{ alignContent: "start" }}>
            <WobblyBox as="section" className="panel" aria-label="Routing" seed="digest-route">
              <header><Banner as="h2" tone="section">Which path ran, and why</Banner></header>
              <div className="body stack">
                <div className="route" aria-hidden="true">
                  <WobblyBox className={`stop${res.inferenceSource === "ON_DEVICE" ? " on" : ""}`} seed="stop-device" shadow={false} radius={8}><Icon name="phone" size={22} /><span>This device</span></WobblyBox>
                  <FatArrow length={54} />
                  <WobblyBox className={`stop cloud${res.inferenceSource === "IN_CLOUD" ? " on" : ""}`} seed="stop-cloud" shadow={false} radius={8}><Icon name="cloud" size={22} /><span>Cloud</span></WobblyBox>
                </div>
                <p style={{ margin: 0 }}><strong className="hand" style={{ fontSize: 18 }}><Highlighter>{res.inferenceSource === "ON_DEVICE" ? "Ran on this device." : "Ran in the cloud."}</Highlighter></strong> {res.reason === "DEFAULT_LOCAL" && res.inferenceSource !== "ON_DEVICE" ? "Within budget, so on-device was preferred; the on-device model was not ready, so Firebase AI Logic fell back to the cloud." : REASON_TEXT[res.reason]}</p>
                <div>
                  <div className="hint" style={{ display: "flex", justifyContent: "space-between", gap: 8, flexWrap: "wrap" }}>
                    <span>Estimated input: {res.tokensEst.toLocaleString()} tokens</span><span>Web on-device budget: {budget.toLocaleString()}</span>
                  </div>
                  <Gauge value={res.tokensEst} budget={budget} seed="digest-gauge" label={`${res.tokensEst} of ${budget} tokens`} />
                  <div className="hint" style={{ marginTop: 2 }}>{res.tokensEst > budget ? "Over budget, so it went to the cloud." : "Within budget."}</div>
                </div>
                <dl className="kv">
                  <dt>Mode</dt><dd>{res.mode}</dd><dt>Reason</dt><dd>{res.reason}</dd>
                  <dt>Model</dt><dd>{res.model}</dd><dt>Latency</dt><dd>{fmtMs(res.latencyMs)}</dd>
                </dl>
              </div>
            </WobblyBox>

            <WobblyBox as="section" className="panel" aria-label="Shift numbers" seed="digest-numbers">
              <header><Banner as="h2" tone="section">Numbers behind it</Banner><span className="hint">{res.stats.date} · {res.stats.shift ? `shift ${res.stats.shift}` : "all shifts"}</span></header>
              <div className="body stack">
                <dl className="kv">
                  <dt>Inspections</dt><dd>{res.stats.totals.inspections}</dd>
                  <dt>Pass / पास</dt><dd>{res.stats.totals.pass}</dd><dt>Fail / फेल</dt><dd>{res.stats.totals.fail}</dd>
                  <dt>Review / जाँचें</dt><dd>{res.stats.totals.review}</dd><dt>Cloud jobs waiting</dt><dd>{res.stats.totals.queuedJobs}</dd>
                  <dt>On-device share</dt><dd>{Math.round(res.stats.onDeviceShare * 100)}%</dd>
                </dl>
                {Object.keys(res.stats.byDefectClass).length > 0 && (
                  <div><h3>Failures by defect class</h3>
                    <ul className="list">{Object.entries(res.stats.byDefectClass).map(([k, v]) => <li key={k}>{DEFECT_LABELS[k as DefectClass] ?? "Unclassified"}: {v}</li>)}</ul></div>
                )}
              </div>
            </WobblyBox>
          </div>
        </div>
      )}
    </>
  );
}
