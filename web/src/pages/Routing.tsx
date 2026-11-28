import { useState } from "react";
import { api } from "../data";
import type { RoutingSnapshot, WithId } from "../data/api";
import type { RoutingEvent } from "../domain/models";
import type { RoutingConfig } from "../ai/routingPolicy";
import { useApp } from "../hooks/app";
import { useLive } from "../hooks/useLive";
import { SourceChip } from "../components/SourceChip";
import { EmptyState, ErrorState, LoadingState, PageHead } from "../components/States";
import { fmtDateTime, fmtMs, fmtTime } from "../components/format";

const KEYS: (keyof RoutingConfig)[] = [
  "cloud_model_name", "cloud_lite_model_name", "ondevice_model_category", "ondevice_conf_threshold", "critical_always_cloud",
  "second_opinion_send_image", "max_ondevice_tokens_android", "max_ondevice_tokens_web", "capa_trigger_fail_count",
  "defect_taxonomy_version", "prompt_t1_version",
];

function ConfigPanel({ r }: { r: RoutingSnapshot }) {
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState<string | null>(null);
  async function refresh() {
    setBusy(true); setErr(null);
    try { await api.refreshConfig(); } catch (e) { setErr(e instanceof Error ? e.message : String(e)); }
    setBusy(false);
  }
  return (
    <section className="panel" aria-label="Remote Config values">
      <header>
        <h2>Remote Config</h2>
        <div className="actions">
          <span className={`chip ${r.source === "remote" ? "cloud" : "neutral"}`}>
            <i aria-hidden="true" />
            {r.source === "remote" ? `Fetched ${fmtDateTime(r.fetchedAt)}` : "In-app defaults, not fetched yet"}
          </span>
          <button type="button" className="btn" onClick={() => void refresh()} disabled={busy}>{busy ? "Refreshing" : "Refresh config"}</button>
        </div>
      </header>
      {busy && <div className="progress indeterminate" role="progressbar" aria-label="Refreshing config"><span /></div>}
      {err && <div className="callout warn" role="alert" style={{ color: "var(--fail)", margin: 16 }}>{err}</div>}
      <div className="table-wrap">
        <table>
          <thead><tr><th>Key</th><th>Value in use</th><th>Source</th></tr></thead>
          <tbody>
            {KEYS.map((k) => {
              const overridden = r.override != null && k in r.override;
              return (
                <tr key={k}>
                  <td className="mono">{k}</td>
                  <td><strong>{String(r.config[k])}</strong>{overridden && <span className="chip queued" style={{ marginLeft: 8 }}>demo override, was {String(r.remote[k])}</span>}</td>
                  <td className="muted">{overridden ? "Local demo override" : r.source === "remote" ? "Remote Config" : "In-app default"}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <div className="body"><p className="hint" style={{ margin: 0 }}>Change real values in the Firebase console under Remote Config, publish, then choose Refresh config. Phones pick them up on their next fetch.</p></div>
    </section>
  );
}

function OverridePanel({ r }: { r: RoutingSnapshot }) {
  const o = r.override;
  const eff = r.config;
  const set = (patch: Partial<RoutingConfig>) => api.setDemoOverride({ ...(o ?? {}), ...patch });
  return (
    <section className="panel" aria-label="Demo override" style={{ borderStyle: "dashed", borderColor: "var(--review)" }}>
      <header>
        <h2>Demo override (local only)</h2>
        <button type="button" className="btn sm" disabled={!o} onClick={() => api.setDemoOverride(null)}>Clear override</button>
      </header>
      <div className="body stack">
        <div className="callout demo" role="note">For the demo video. This changes routing in this browser only. It never writes to Remote Config and phones are not affected.</div>
        <div className="field">
          <label htmlFor="thr">Confidence threshold: <strong>{eff.ondevice_conf_threshold.toFixed(2)}</strong></label>
          <input id="thr" type="range" min={0} max={1} step={0.05} value={eff.ondevice_conf_threshold} onChange={(e) => set({ ondevice_conf_threshold: Number(e.target.value) })} />
          <span className="hint">On-device results below this get a cloud second opinion. Remote value: {r.remote.ondevice_conf_threshold.toFixed(2)}.</span>
        </div>
        <label className="switch"><input type="checkbox" checked={eff.critical_always_cloud} onChange={(e) => set({ critical_always_cloud: e.target.checked })} /> Critical results always get a cloud second opinion</label>
        <label className="switch"><input type="checkbox" checked={eff.second_opinion_send_image} onChange={(e) => set({ second_opinion_send_image: e.target.checked })} /> Send the pack photo with a second opinion</label>
      </div>
    </section>
  );
}

function LogTail() {
  const { online } = useApp();
  const ev = useLive<WithId<RoutingEvent>[]>((cb, err) => api.onRoutingEvents(40, cb, err), []);
  return (
    <section className="panel" aria-label="Routing log">
      <header><h2>Live routing log</h2><span className="hint">{online ? "Newest 40 events" : "Offline, showing saved events"}</span></header>
      {ev.loading && !ev.data ? <LoadingState label="Loading routing events" />
        : ev.error && !ev.data ? <ErrorState error={ev.error} onRetry={ev.retry} />
        : (ev.data ?? []).length === 0 ? <EmptyState title="No routing events yet">Each AI call writes one line here.</EmptyState>
        : (
          <div className="table-wrap" style={{ maxHeight: 460, overflowY: "auto" }}>
            <table>
              <thead><tr><th>Time</th><th>Task</th><th>Where it ran</th><th>Reason</th><th className="num">Latency</th><th className="num">Tokens</th><th>Network</th><th>Platform</th></tr></thead>
              <tbody>{ev.data!.map((e) => (
                <tr key={e.id}>
                  <td>{fmtTime(e.clientCreatedAt)}</td><td>{e.task}</td>
                  <td>{e.task === "NET" ? <span className="chip neutral"><i aria-hidden="true" />Offline period</span> : <SourceChip inferenceSource={e.inferenceSource} model={e.model} hasLocalModel={e.reason !== "NO_LOCAL_MODEL"} queued={e.inferenceSource === "NONE"} />}</td>
                  <td className="mono">{e.reason}</td><td className="num">{e.task === "NET" ? `${(e.latencyMs / 60000).toFixed(1)} min` : fmtMs(e.latencyMs)}</td>
                  <td className="num">{e.tokensEst || "-"}</td><td>{e.online ? "online" : "offline"}</td><td>{e.platform}</td>
                </tr>))}</tbody>
            </table>
          </div>
        )}
    </section>
  );
}

export default function Routing() {
  const { routing } = useApp();
  return (
    <>
      <PageHead title="Routing policy">Routing is a policy in Remote Config, not hard-coded. Change a value and the next scan routes differently.</PageHead>
      {!routing ? <LoadingState label="Loading routing config" /> : (
        <div className="stack">
          <div className="grid two" style={{ alignItems: "start" }}><ConfigPanel r={routing} /><OverridePanel r={routing} /></div>
          <LogTail />
        </div>
      )}
    </>
  );
}
