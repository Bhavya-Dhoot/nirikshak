import { useState, type FormEvent } from "react";
import { api, isMock } from "../data";

export default function Join() {
  const [code, setCode] = useState("DEMO-SUPERVISOR");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await api.join(code.trim());
    } catch (err) {
      setError(err instanceof Error ? err.message : String(err));
      setBusy(false);
    }
  }

  return (
    <div className="center-page">
      <form className="panel join-card" onSubmit={submit}>
        <div>
          <h1>Join as supervisor</h1>
          <p className="muted" style={{ marginTop: 6 }}>
            Watch the floor, review batches and approve corrective actions. Inspections keep working on the phones even when this console is offline.
          </p>
        </div>
        <div className="field">
          <label htmlFor="invite">Invite code</label>
          <input id="invite" type="text" value={code} onChange={(e) => setCode(e.target.value)} autoComplete="off" spellCheck={false} aria-describedby={error ? "join-error" : undefined} />
        </div>
        {error && <div id="join-error" className="callout warn" role="alert" style={{ color: "var(--fail)" }}>{error}</div>}
        <button type="submit" className="btn primary" disabled={busy || !code.trim()}>
          {busy ? "Joining" : "Join as supervisor"}
        </button>
        {busy && <div className="progress indeterminate" role="progressbar" aria-label="Joining"><span /></div>}
        <p className="hint" style={{ margin: 0 }}>
          Joining needs a network connection once. {isMock ? "This build uses synthetic demo data." : "Demo org: demo-plant."}
        </p>
      </form>
    </div>
  );
}
