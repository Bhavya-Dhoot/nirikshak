import { useApp } from "../hooks/app";

export function OfflineBanner() {
  const { online, waitingJobs } = useApp();
  if (online) return null;
  return (
    <div className="offline-banner" role="status">
      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" aria-hidden="true">
        <path d="M2 8.8a15 15 0 0 1 20 0M5 12.5a10 10 0 0 1 14 0M8.5 16a5 5 0 0 1 7 0M12 20h.01M3 3l18 18" />
      </svg>
      <span>
        Offline. Inspections continue on this device. {waitingJobs} cloud {waitingJobs === 1 ? "job" : "jobs"} waiting.
      </span>
    </div>
  );
}
