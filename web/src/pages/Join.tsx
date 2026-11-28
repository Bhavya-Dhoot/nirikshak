import { useState, type FormEvent } from "react";
import { api, isMock } from "../data";
import { LogoLockup, WobblyBox } from "../components/doodle";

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
      <WobblyBox as="div" className="cover" seed="join-cover" radius={16}>
        <div className="cover-rings" aria-hidden="true">{Array.from({ length: 7 }, (_, i) => <i key={i} />)}</div>
        <div className="cover-logo"><LogoLockup draw size={64} /></div>
        <form onSubmit={submit} style={{ display: "grid", gap: 18 }}>
          <WobblyBox as="div" className="cover-label soft flat" seed="join-label" radius={8}>
            <h1>Join as supervisor</h1>
            <div className="hi-title" lang="hi">सुपरवाइज़र के रूप में जुड़ें</div>
            <p className="muted" style={{ marginTop: 8, marginBottom: 0 }}>
              Watch the floor, review batches and approve corrective actions. Inspections keep working on the phones even when this console is offline.
            </p>
          </WobblyBox>
          <div className="field">
            <label htmlFor="invite">This notebook belongs to (invite code)</label>
            <input id="invite" type="text" value={code} onChange={(e) => setCode(e.target.value)} autoComplete="off" spellCheck={false} aria-describedby={error ? "join-error" : undefined} />
          </div>
          {error && <div id="join-error" className="callout warn" role="alert" style={{ color: "var(--fail)" }}>{error}</div>}
          <button type="submit" className="btn primary" disabled={busy || !code.trim()}>
            {busy ? "Joining" : <>Join as supervisor <span lang="hi">जुड़ें</span></>}
          </button>
          {busy && <div className="progress indeterminate" role="progressbar" aria-label="Joining"><span /></div>}
          <p className="note-aside" style={{ margin: 0 }}>
            Joining needs a network connection once. {isMock ? "This build uses synthetic demo data." : "Demo org: demo-plant."}
          </p>
        </form>
      </WobblyBox>
    </div>
  );
}
