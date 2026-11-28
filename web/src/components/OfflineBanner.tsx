import { useApp } from "../hooks/app";
import { StickyNote } from "./doodle";

/** Offline is a normal state: a sticky note on the page, not an error bar. */
export function OfflineBanner() {
  const { online, waitingJobs } = useApp();
  if (online) return null;
  return (
    <div className="offline-wrap">
      <StickyNote icon="cloudOff" role="status" seed="offline">
        Offline. Inspections continue on this device. {waitingJobs} cloud {waitingJobs === 1 ? "job" : "jobs"} waiting.
      </StickyNote>
    </div>
  );
}
