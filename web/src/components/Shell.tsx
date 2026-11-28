import { NavLink, Outlet } from "react-router-dom";
import { api, demoControls, isMock } from "../data";
import { useApp } from "../hooks/app";
import { ModelStatus } from "./ModelStatus";
import { OfflineBanner } from "./OfflineBanner";

const I = (d: string) => (
  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={d} /></svg>
);
const NAV = [
  { to: "/", label: "Feed", icon: I("M3 6h18M3 12h18M3 18h18"), end: true },
  { to: "/capa", label: "CAPA", icon: I("M9 11l3 3 8-8M20 12v7a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h9") },
  { to: "/digest", label: "Digest", icon: I("M4 5h16M4 10h16M4 15h10M4 20h7") },
  { to: "/ledger", label: "Ledger", icon: I("M4 20V10M10 20V4M16 20v-7M22 20H2") },
  { to: "/routing", label: "Routing", icon: I("M6 3v12a3 3 0 0 0 3 3h9M18 14l3 4-3 4M6 3L3 6M6 3l3 3") },
  { to: "/eval", label: "Eval", icon: I("M9 3h6M10 3v6l-5 9a2 2 0 0 0 2 3h10a2 2 0 0 0 2-3l-5-9V3") },
  { to: "/about", label: "About", icon: I("M12 16v-4M12 8h.01M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0z") },
];

export function Shell() {
  const { session, online, drainer, waitingJobs } = useApp();
  return (
    <div className="shell">
      <a className="skip" href="#main">Skip to content</a>
      <header className="topbar">
        <NavLink to="/" className="brand">
          <span className="brand-mark"><svg viewBox="0 0 24 24" fill="none" strokeWidth="3.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M5 12.5l5 5L19 7" /></svg></span>
          Nirikshak
        </NavLink>
        <div className="who" aria-label="Organisation and role">
          <strong>{session?.orgId ?? "-"}</strong>
          <span className="muted">{session?.role ?? "signed out"}</span>
        </div>
        <div className="grow" />
        <ModelStatus />
        <span className="chip neutral" title={drainer.lastError ?? "Claims queued CAPA jobs while a supervisor is online"}>
          <i aria-hidden="true" />
          {drainer.lastError ? "CAPA queue error" : drainer.running ? "CAPA queue: running" : `CAPA queue: idle${drainer.processed ? `, ${drainer.processed} done` : ""}`}
        </span>
        {isMock && (
          <button
            type="button" className="demo-badge" aria-pressed={!online}
            title="Synthetic data. Click to simulate going offline or back online."
            onClick={() => demoControls?.setOnline(!online)}
          >
            Demo data{!online ? " · offline" : ""}
          </button>
        )}
        <button type="button" className="btn sm" onClick={() => void api.signOut()}>Sign out</button>
      </header>
      <div className="banner-row"><OfflineBanner /></div>
      <nav className="sidenav" aria-label="Main">
        <ul>
          {NAV.map((n) => (
            <li key={n.to}><NavLink to={n.to} end={n.end}>{n.icon}{n.label}{n.to === "/" && waitingJobs > 0 ? <span className="faint"> ({waitingJobs})</span> : null}</NavLink></li>
          ))}
        </ul>
      </nav>
      <main id="main" className="main" tabIndex={-1}><Outlet /></main>
    </div>
  );
}
