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
import { Banner, Icon, StickyNote, Tag, WobblyBox } from "../components/doodle";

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
    <WobblyBox as="section" className="panel" aria-label="Remote Config values" seed="routing-config">
      <header>
        <Banner as="h2" tone="section">Remote Config</Banner>
        <div className="actions">
          <Tag kind={r.source === "remote" ? "cloud" : "neutral"}>
            {r.source === "remote" ? `Fetched ${fmtDateTime(r.fetchedAt)}` : "In-app defaults, not fetched yet"}
          </Tag>
          <button type="button" className="btn" onClick={() => void refresh()} disabled={busy}><Icon name="sync" size={17} />{busy ? "Refreshing" : "Refresh config"}</button>
        </div>
      </header>
      {busy && <div className="progress indeterminate" role="progressbar" aria-label="Refreshing config" style={{ margin: "0 18px" }}><span /></div>}
      {err && <div className="callout warn" role="alert" style={{ color: "var(--fail)", margin: 16 }}>{err}</div>}
      <div className="body">
        <ul className="ruled-list">
          {KEYS.map((k) => {
            const overridden = r.override != null && k in r.override;
            return (
              <li key={k}>
                <span className="k">{k}</span>
                <span className="v">{String(r.config[k])}{overridden && <span style={{ marginLeft: 8 }}><Tag kind="queued">demo override, was {String(r.remote[k])}</Tag></span>}</span>
                <span className="muted hint">{overridden ? "Local demo override" : r.source === "remote" ? "Remote Config" : "In-app default"}</span>
              </li>
            );
          })}
        </ul>
        <p className="note-aside" style={{ margin: "12px 0 0" }}>Change real values in the Firebase console under Remote Config, publish, then choose Refresh config. Phones pick them up on their next fetch.</p>
      </div>
    </WobblyBox>
  );
}

function OverridePanel({ r }: { r: RoutingSnapshot }) {
  const o = r.override;
  const eff = r.config;
  const set = (patch: Partial<RoutingConfig>) => api.setDemoOverride({ ...(o ?? {}), ...patch });
  return (
    <section aria-label="Demo override" style={{ paddingTop: 10 }}>
      <StickyNote seed="demo-override" className="override" label="Demo override">
        <div style={{ display: "grid", gap: 14, width: "100%" }}>
          <div className="override-title">
            <h2>Demo override (local only)</h2>
            <button type="button" className="btn sm" disabled={!o} onClick={() => api.setDemoOverride(null)}>Clear override</button>
          </div>
          <div role="note" style={{ fontFamily: "var(--font-data)", fontWeight: 500, fontSize: 13.5 }}>For the demo video. This changes routing in this browser only. It never writes to Remote Config and phones are not affected.</div>
          <div className="field">
            <label htmlFor="thr">Confidence threshold: <strong>{eff.ondevice_conf_threshold.toFixed(2)}</strong></label>
            <input id="thr" type="range" min={0} max={1} step={0.05} value={eff.ondevice_conf_threshold} onChange={(e) => set({ ondevice_conf_threshold: Number(e.target.value) })} />
            <span className="hint">On-device results below this get a cloud second opinion. Remote value: {r.remote.ondevice_conf_threshold.toFixed(2)}.</span>
          </div>
          <label className="switch"><input type="checkbox" checked={eff.critical_always_cloud} onChange={(e) => set({ critical_always_cloud: e.target.checked })} /> <span style={{ fontFamily: "var(--font-data)", fontWeight: 500 }}>Critical results always get a cloud second opinion</span></label>
          <label className="switch"><input type="checkbox" checked={eff.second_opinion_send_image} onChange={(e) => set({ second_opinion_send_image: e.target.checked })} /> <span style={{ fontFamily: "var(--font-data)", fontWeight: 500 }}>Send the pack photo with a second opinion</span></label>
        </div>
      </StickyNote>
    </section>
  );
}

function LogTail() {
  const { online } = useApp();
  const ev = useLive<WithId<RoutingEvent>[]>((cb, err) => api.onRoutingEvents(40, cb, err), []);
  return (
    <WobblyBox as="section" className="panel" aria-label="Routing log" seed="routing-log">
      <header><Banner as="h2" tone="section">Live routing log</Banner><span className="hint">{online ? "Newest 40 events" : "Offline, showing saved events"}</span></header>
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
                  <td>{e.task === "NET" ? <Tag kind="neutral">Offline period</Tag> : <SourceChip inferenceSource={e.inferenceSource} model={e.model} hasLocalModel={e.reason !== "NO_LOCAL_MODEL"} queued={e.inferenceSource === "NONE"} />}</td>
                  <td className="mono">{e.reason}</td><td className="num">{e.task === "NET" ? `${(e.latencyMs / 60000).toFixed(1)} min` : fmtMs(e.latencyMs)}</td>
                  <td className="num">{e.tokensEst || "-"}</td><td>{e.online ? "online" : "offline"}</td><td>{e.platform}</td>
                </tr>))}</tbody>
            </table>
          </div>
        )}
    </WobblyBox>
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
