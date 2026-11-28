import { NavLink, Outlet } from "react-router-dom";
import { api, demoControls, isMock } from "../data";
import { useApp } from "../hooks/app";
import { ModelStatus } from "./ModelStatus";
import { OfflineBanner } from "./OfflineBanner";
import { Icon, LogoLockup, Tag, type IconName } from "./doodle";

const NAV: { to: string; label: string; icon: IconName; end?: boolean }[] = [
  { to: "/", label: "Feed", icon: "feed", end: true },
  { to: "/capa", label: "CAPA", icon: "clipboard" },
  { to: "/digest", label: "Digest", icon: "digest" },
  { to: "/ledger", label: "Ledger", icon: "ledger" },
  { to: "/routing", label: "Routing", icon: "routing" },
  { to: "/eval", label: "Eval", icon: "flask" },
  { to: "/about", label: "About", icon: "info" },
];

export function Shell() {
  const { session, online, drainer, waitingJobs } = useApp();
  return (
    <div className="shell">
      <a className="skip" href="#main">Skip to content</a>
      <header className="topbar">
        <NavLink to="/" className="brand" aria-label="Nirikshak, live feed"><LogoLockup /></NavLink>
        <div className="who" aria-label="Organisation and role">
          <strong>{session?.orgId ?? "-"}</strong>
          <span className="muted">{session?.role ?? "signed out"}</span>
        </div>
        <div className="grow" />
        <ModelStatus />
        <span title={drainer.lastError ?? "Claims queued CAPA jobs while a supervisor is online"}>
          <Tag kind="neutral" icon="sync">
            {drainer.lastError ? "CAPA queue error" : drainer.running ? "CAPA queue: running" : `CAPA queue: idle${drainer.processed ? `, ${drainer.processed} done` : ""}`}
          </Tag>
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
        <button type="button" className="btn sm" onClick={() => void api.signOut()}><Icon name="signout" size={16} />Sign out</button>
      </header>
      <div className="banner-row"><OfflineBanner /></div>
      <nav className="sidenav" aria-label="Main">
        <ul>
          {NAV.map((n) => (
            <li key={n.to}>
              <NavLink to={n.to} end={n.end}>
                <Icon name={n.icon} size={19} />
                <span>{n.label}{n.to === "/" && waitingJobs > 0 ? <span className="faint"> ({waitingJobs})</span> : null}</span>
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
      <main id="main" className="main" tabIndex={-1}><Outlet /></main>
    </div>
  );
}
