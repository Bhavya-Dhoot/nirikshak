import { useState } from "react";
import { api } from "../data";
import { useApp } from "../hooks/app";

/** Chrome built-in model status chip with a Download button. */
export function ModelStatus() {
  const { deviceModel: m } = useApp();
  const [err, setErr] = useState<string | null>(null);

  // Called straight from the click handler: the download needs user activation.
  function download() {
    setErr(null);
    api.downloadDeviceModel().catch((e: unknown) => setErr(e instanceof Error ? e.message : String(e)));
  }

  const pct = m.progress == null ? null : Math.round(m.progress * 100);
  let text: string;
  let kind = "neutral";
  switch (m.availability) {
    case "available": text = "On-device model ready"; kind = "ondevice"; break;
    case "downloading": text = pct == null ? "Downloading model" : `Downloading model ${pct}%`; kind = "queued"; break;
    case "downloadable": text = "On-device model not downloaded"; kind = "queued"; break;
    case "unsupported": text = "No built-in AI in this browser. Using cloud."; kind = "nolocal"; break;
    case "unavailable": text = "Chrome has no on-device model for this device. Using cloud."; kind = "nolocal"; break;
    default: text = "Checking on-device model"; break;
  }
  return (
    <div className="status-cluster" aria-label="Chrome on-device model">
      <span className={`chip ${kind}`} role="status">
        <i aria-hidden="true" />
        {text}
      </span>
      {m.availability === "downloading" && (
        <div className={`progress${pct == null ? " indeterminate" : ""}`} style={{ width: 90 }} role="progressbar" aria-label="Model download" aria-valuenow={pct ?? undefined} aria-valuemin={0} aria-valuemax={100}>
          <span style={pct == null ? undefined : { width: `${pct}%` }} />
        </div>
      )}
      {m.availability === "downloadable" && (
        <button type="button" className="btn sm" onClick={download}>Download model</button>
      )}
      {err && <span className="hint" role="alert" style={{ color: "var(--fail)" }}>{err}</span>}
    </div>
  );
}
