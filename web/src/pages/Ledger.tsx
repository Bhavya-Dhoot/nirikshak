import { useMemo } from "react";
import { Bar, BarChart, CartesianGrid, Cell, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { api } from "../data";
import type { WithId } from "../data/api";
import { computeLedger } from "../domain/ledger";
import { useLive } from "../hooks/useLive";
import { EmptyState, ErrorState, LoadingState, PageHead } from "../components/States";
import { REASON_TEXT, fmtBytes, fmtMs, fmtPct } from "../components/format";
import type { Reason, RoutingEvent } from "../domain/models";
import { Banner, FatArrow, Highlighter, Icon, MarkerBar, Tag, WobblyBox, axisCat, axisNum, gridProps, inkLine, tooltipStyle } from "../components/doodle";

const tip = tooltipStyle;

export default function Ledger() {
  const ev = useLive<WithId<RoutingEvent>[]>((cb, err) => api.onRoutingEvents(1000, cb, err), []);
  const l = useMemo(() => (ev.data ? computeLedger(ev.data) : null), [ev.data]);
  if (ev.loading && !ev.data) return <LoadingState label="Loading routing events" />;
  if (ev.error && !ev.data) return <ErrorState error={ev.error} onRetry={ev.retry} />;
  if (!l || (l.aiEvents === 0 && l.offlineMinutes === 0)) {
    return (<><PageHead title="Routing ledger" /><WobblyBox className="panel" seed="ledger-empty"><EmptyState title="No routing events yet">Every AI call and offline period is logged here once inspections start.</EmptyState></WobblyBox></>);
  }

  const split = [
    { name: "On-device", value: l.onDevice, fill: "var(--src-device)" },
    { name: "Cloud", value: l.inCloud, fill: "var(--src-cloud)" },
  ];
  const reasons = Object.entries(l.reasonCounts).map(([name, value]) => ({ name, value })).sort((a, b) => b.value - a.value);
  const lat = [
    { name: "On-device", ms: l.medianLatencyMs.ON_DEVICE, fill: "var(--src-device)" },
    { name: "Cloud", ms: l.medianLatencyMs.IN_CLOUD, fill: "var(--src-cloud)" },
  ];

  return (
    <>
      <PageHead title="Routing ledger">
        Where every AI call ran, and why. Share is counted over calls that ran; connectivity records are excluded.
      </PageHead>

      <WobblyBox className="panel section-gap" seed="ledger-flow">
        <div className="body route noborder">
          <WobblyBox className="stop plain" seed="flow-device" shadow={false} radius={8}><Icon name="phone" size={22} /><span>Device</span></WobblyBox>
          <FatArrow length={54} />
          <WobblyBox className="stop plain" seed="flow-queue" shadow={false} radius={8}><Icon name="hourglass" size={22} /><span>Queue</span></WobblyBox>
          <FatArrow length={54} />
          <WobblyBox className="stop plain" seed="flow-cloud" shadow={false} radius={8}><Icon name="cloud" size={22} /><span>Cloud</span></WobblyBox>
          <span className="note-aside" style={{ marginLeft: 8 }}>{l.photosUploaded === 0 ? "prompt text only; the photo stays on the phone" : "photos leave a phone only when it has no on-device model"}</span>
        </div>
      </WobblyBox>

      <div className="stats section-gap">
        <WobblyBox className="panel stat" seed="l-avoided"><div className="l">Cloud calls avoided</div><div className="n">{l.cloudCallsAvoided}</div><div className="s">one per on-device run</div></WobblyBox>
        <WobblyBox className="panel stat" seed="l-offline"><div className="l">Offline time</div><div className="n">{l.offlineMinutes.toFixed(1)} min</div><div className="s">inspections kept working</div></WobblyBox>
        <WobblyBox className="panel stat" seed="l-bytes"><div className="l">Bytes sent to cloud</div><div className="n">{fmtBytes(l.bytesToCloud)}</div><div className="s">prompt text, plus images if sent</div></WobblyBox>
        <WobblyBox className="panel stat" seed="l-photos"><div className="l">Photos uploaded</div><div className="n" style={{ color: l.photosUploaded === 0 ? "var(--pass)" : "var(--review)" }}>{l.photosUploaded === 0 ? <Highlighter>{l.photosUploaded}</Highlighter> : l.photosUploaded}</div><div className="s">{l.photosUploaded === 0 ? "no pack photo left a device" : "from phones without an on-device model"}</div></WobblyBox>
      </div>

      <div className="grid two section-gap">
        <WobblyBox as="section" className="panel" aria-label="On-device share" seed="l-share">
          <header><Banner as="h2" tone="section">On-device share</Banner><span className="hint">{l.onDevice + l.inCloud} calls ran{l.notRun ? `, ${l.notRun} queued or failed` : ""}</span></header>
          <div className="body" style={{ display: "grid", gridTemplateColumns: "minmax(180px, 1fr) 1fr", gap: 16, alignItems: "center" }}>
            <div className="chart-box" style={{ position: "relative", height: 200 }} aria-hidden="true">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={split} dataKey="value" nameKey="name" innerRadius="62%" outerRadius="92%" startAngle={90} endAngle={-270} stroke="var(--ink)" strokeWidth={1.8} isAnimationActive={false}>
                    {split.map((s) => <Cell key={s.name} fill={s.fill} fillOpacity={0.6} />)}
                  </Pie>
                  <Tooltip contentStyle={tip} />
                </PieChart>
              </ResponsiveContainer>
              <div style={{ position: "absolute", inset: 0, display: "grid", placeItems: "center", pointerEvents: "none", textAlign: "center" }}>
                <div><div className="hand" style={{ fontSize: 30, fontWeight: 700 }}>{fmtPct(l.onDeviceShare)}</div><div className="hint">on-device</div></div>
              </div>
            </div>
            <ul className="list" style={{ listStyle: "none", padding: 0 }}>
              <li><Tag kind="ondevice">On-device</Tag> <strong>{l.onDevice}</strong> calls</li>
              <li><Tag kind="cloud">Cloud</Tag> <strong>{l.inCloud}</strong> calls</li>
              {l.notRun > 0 && <li><Tag kind="queued">Did not run</Tag> <strong>{l.notRun}</strong> queued</li>}
            </ul>
          </div>
        </WobblyBox>

        <WobblyBox as="section" className="panel" aria-label="Median latency" seed="l-latency">
          <header><Banner as="h2" tone="section">Median latency per path</Banner></header>
          <div className="body">
            <div className="chart-box" style={{ height: 160 }} aria-hidden="true">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={lat} layout="vertical" margin={{ left: 8, right: 64 }}>
                  <CartesianGrid horizontal={false} {...gridProps} />
                  <XAxis type="number" tick={axisNum} stroke={inkLine} tickFormatter={(v: number) => fmtMs(v)} />
                  <YAxis type="category" dataKey="name" width={90} tick={axisCat} stroke={inkLine} />
                  <Tooltip contentStyle={tip} cursor={{ fill: "var(--marker-1)" }} />
                  <Bar dataKey="ms" name="Median ms" isAnimationActive={false} shape={<MarkerBar />} label={{ position: "right", formatter: (v) => fmtMs(Number(v)), fill: "var(--ink)", fontSize: 12, fontFamily: "var(--font-data)" }}>
                    {lat.map((s) => <Cell key={s.name} fill={s.fill} />)}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
            <p className="hint" style={{ marginTop: 8 }}>On-device {fmtMs(l.medianLatencyMs.ON_DEVICE)} · Cloud {fmtMs(l.medianLatencyMs.IN_CLOUD)}</p>
          </div>
        </WobblyBox>
      </div>

      <WobblyBox as="section" className="panel" aria-label="Reasons" seed="l-reasons">
        <header><Banner as="h2" tone="section">Why calls were routed this way</Banner><span className="hint">Count by reason</span></header>
        <div className="body grid two">
          <div className="chart-box" style={{ height: 40 + reasons.length * 30 }} aria-hidden="true">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={reasons} layout="vertical" margin={{ left: 8, right: 30 }}>
                <CartesianGrid horizontal={false} {...gridProps} />
                <XAxis type="number" allowDecimals={false} tick={axisNum} stroke={inkLine} />
                <YAxis type="category" dataKey="name" width={140} tick={{ ...axisNum, fill: "var(--ink)", fontSize: 11 }} stroke={inkLine} />
                <Tooltip contentStyle={tip} cursor={{ fill: "var(--marker-1)" }} />
                <Bar dataKey="value" name="Calls" fill="var(--src-cloud)" isAnimationActive={false} shape={<MarkerBar />} label={{ position: "right", fill: "var(--ink)", fontSize: 12, fontFamily: "var(--font-data)" }} />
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
      </WobblyBox>
    </>
  );
}
