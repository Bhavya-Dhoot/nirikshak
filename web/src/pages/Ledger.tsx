import { useMemo } from "react";
import { Bar, BarChart, CartesianGrid, Cell, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { api } from "../data";
import type { WithId } from "../data/api";
import { computeLedger } from "../domain/ledger";
import { useLive } from "../hooks/useLive";
import { EmptyState, ErrorState, LoadingState, PageHead } from "../components/States";
import { REASON_TEXT, fmtBytes, fmtMs, fmtPct } from "../components/format";
import type { Reason, RoutingEvent } from "../domain/models";

const tip = { background: "var(--panel)", border: "1px solid var(--line-strong)", color: "var(--ink)" };

export default function Ledger() {
  const ev = useLive<WithId<RoutingEvent>[]>((cb, err) => api.onRoutingEvents(1000, cb, err), []);
  const l = useMemo(() => (ev.data ? computeLedger(ev.data) : null), [ev.data]);
  if (ev.loading && !ev.data) return <LoadingState label="Loading routing events" />;
  if (ev.error && !ev.data) return <ErrorState error={ev.error} onRetry={ev.retry} />;
  if (!l || (l.aiEvents === 0 && l.offlineMinutes === 0)) {
    return (<><PageHead title="Routing ledger" /><div className="panel"><EmptyState title="No routing events yet">Every AI call and offline period is logged here once inspections start.</EmptyState></div></>);
  }

  const split = [
    { name: "On-device", value: l.onDevice, fill: "var(--ondevice)" },
    { name: "Cloud", value: l.inCloud, fill: "var(--cloud)" },
  ];
  const reasons = Object.entries(l.reasonCounts).map(([name, value]) => ({ name, value })).sort((a, b) => b.value - a.value);
  const lat = [
    { name: "On-device", ms: l.medianLatencyMs.ON_DEVICE, fill: "var(--ondevice)" },
    { name: "Cloud", ms: l.medianLatencyMs.IN_CLOUD, fill: "var(--cloud)" },
  ];

  return (
    <>
      <PageHead title="Routing ledger">
        Where every AI call ran, and why. Share is counted over calls that ran; connectivity records are excluded.
      </PageHead>

      <div className="stats" style={{ marginBottom: 16 }}>
        <div className="panel stat"><div className="l">Cloud calls avoided</div><div className="n">{l.cloudCallsAvoided}</div><div className="s">one per on-device run</div></div>
        <div className="panel stat"><div className="l">Offline time</div><div className="n">{l.offlineMinutes.toFixed(1)} min</div><div className="s">inspections kept working</div></div>
        <div className="panel stat"><div className="l">Bytes sent to cloud</div><div className="n">{fmtBytes(l.bytesToCloud)}</div><div className="s">prompt text, plus images if sent</div></div>
        <div className="panel stat"><div className="l">Photos uploaded</div><div className="n" style={{ color: l.photosUploaded === 0 ? "var(--pass)" : "var(--review)" }}>{l.photosUploaded}</div><div className="s">{l.photosUploaded === 0 ? "no pack photo left a device" : "a deferred cloud read sent a photo"}</div></div>
      </div>

      <div className="grid two" style={{ marginBottom: 16 }}>
        <section className="panel" aria-label="On-device share">
          <header><h2>On-device share</h2><span className="hint">{l.onDevice + l.inCloud} calls ran{l.notRun ? `, ${l.notRun} queued or failed` : ""}</span></header>
          <div className="body" style={{ display: "grid", gridTemplateColumns: "minmax(180px, 1fr) 1fr", gap: 16, alignItems: "center" }}>
            <div className="chart-box" style={{ position: "relative", height: 200 }} aria-hidden="true">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={split} dataKey="value" nameKey="name" innerRadius="62%" outerRadius="92%" startAngle={90} endAngle={-270} stroke="var(--panel)" isAnimationActive={false}>
                    {split.map((s) => <Cell key={s.name} fill={s.fill} />)}
                  </Pie>
                  <Tooltip contentStyle={tip} />
                </PieChart>
              </ResponsiveContainer>
              <div style={{ position: "absolute", inset: 0, display: "grid", placeItems: "center", pointerEvents: "none", textAlign: "center" }}>
                <div><div style={{ fontSize: 28, fontWeight: 650 }}>{fmtPct(l.onDeviceShare)}</div><div className="hint">on-device</div></div>
              </div>
            </div>
            <ul className="list" style={{ listStyle: "none", padding: 0 }}>
              <li><span className="chip ondevice"><i aria-hidden="true" />On-device</span> <strong>{l.onDevice}</strong> calls</li>
              <li><span className="chip cloud"><i aria-hidden="true" />Cloud</span> <strong>{l.inCloud}</strong> calls</li>
              {l.notRun > 0 && <li><span className="chip queued"><i aria-hidden="true" />Did not run</span> <strong>{l.notRun}</strong> queued</li>}
            </ul>
          </div>
        </section>

        <section className="panel" aria-label="Median latency">
          <header><h2>Median latency per path</h2></header>
          <div className="body">
            <div className="chart-box" style={{ height: 160 }} aria-hidden="true">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={lat} layout="vertical" margin={{ left: 8, right: 40 }}>
                  <CartesianGrid horizontal={false} stroke="var(--line)" />
                  <XAxis type="number" tick={{ fill: "var(--muted)", fontSize: 12 }} stroke="var(--line-strong)" unit=" ms" />
                  <YAxis type="category" dataKey="name" width={80} tick={{ fill: "var(--ink)", fontSize: 12 }} stroke="var(--line-strong)" />
                  <Tooltip contentStyle={tip} cursor={{ fill: "var(--panel-2)" }} />
                  <Bar dataKey="ms" name="Median ms" isAnimationActive={false} radius={[0, 3, 3, 0]} label={{ position: "right", fill: "var(--ink)", fontSize: 12 }}>
                    {lat.map((s) => <Cell key={s.name} fill={s.fill} />)}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
            <p className="hint" style={{ marginTop: 8 }}>On-device {fmtMs(l.medianLatencyMs.ON_DEVICE)} · Cloud {fmtMs(l.medianLatencyMs.IN_CLOUD)}</p>
          </div>
        </section>
      </div>

      <section className="panel" aria-label="Reasons">
        <header><h2>Why calls were routed this way</h2><span className="hint">Count by reason</span></header>
        <div className="body grid two">
          <div className="chart-box" style={{ height: 40 + reasons.length * 30 }} aria-hidden="true">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={reasons} layout="vertical" margin={{ left: 8, right: 30 }}>
                <CartesianGrid horizontal={false} stroke="var(--line)" />
                <XAxis type="number" allowDecimals={false} tick={{ fill: "var(--muted)", fontSize: 12 }} stroke="var(--line-strong)" />
                <YAxis type="category" dataKey="name" width={130} tick={{ fill: "var(--ink)", fontSize: 11 }} stroke="var(--line-strong)" />
                <Tooltip contentStyle={tip} cursor={{ fill: "var(--panel-2)" }} />
                <Bar dataKey="value" name="Calls" fill="var(--cloud)" isAnimationActive={false} radius={[0, 3, 3, 0]} label={{ position: "right", fill: "var(--ink)", fontSize: 12 }} />
              </BarChart>
            </ResponsiveContainer>
          </div>
          <table>
            <thead><tr><th>Reason</th><th className="num">Calls</th><th className="wrap">Meaning</th></tr></thead>
            <tbody>{reasons.map((r) => (
              <tr key={r.name}><td className="mono">{r.name}</td><td className="num">{r.value}</td><td className="wrap muted">{REASON_TEXT[r.name as Reason] ?? ""}</td></tr>
            ))}</tbody>
          </table>
        </div>
      </section>
    </>
  );
}
