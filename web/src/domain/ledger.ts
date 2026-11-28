import type { RoutingEvent } from "./models";

/** Median of a list; null when empty. Even counts average the two middle values. */
export function median(xs: number[]): number | null {
  if (xs.length === 0) return null;
  const s = [...xs].sort((a, b) => a - b);
  const mid = Math.floor(s.length / 2);
  return s.length % 2 ? s[mid]! : (s[mid - 1]! + s[mid]!) / 2;
}

/** Nearest-rank percentile (p in 0..100); null when empty. */
export function percentile(xs: number[], p: number): number | null {
  if (xs.length === 0) return null;
  const s = [...xs].sort((a, b) => a - b);
  const rank = Math.max(1, Math.ceil((p / 100) * s.length));
  return s[Math.min(rank, s.length) - 1]!;
}

export interface Ledger {
  /** AI routing events (everything except NET). */
  aiEvents: number;
  onDevice: number;
  inCloud: number;
  /** Events that did not run (queued or failed): inferenceSource NONE. */
  notRun: number;
  /** onDevice / (onDevice + inCloud) among AI events that ran; null when none ran. */
  onDeviceShare: number | null;
  reasonCounts: Record<string, number>;
  medianLatencyMs: { ON_DEVICE: number | null; IN_CLOUD: number | null };
  offlineMinutes: number;
  /** One cloud call avoided per on-device run. */
  cloudCallsAvoided: number;
  bytesToCloud: number;
  photosUploaded: number;
}

/** Pure roll-up of routing events for the Ledger page. `NET` records are connectivity, not AI calls. */
export function computeLedger(events: readonly Pick<
  RoutingEvent,
  "task" | "inferenceSource" | "reason" | "latencyMs" | "bytesToCloud" | "imageSentToCloud"
>[]): Ledger {
  const ai = events.filter((e) => e.task !== "NET");
  const net = events.filter((e) => e.task === "NET");
  const onDevice = ai.filter((e) => e.inferenceSource === "ON_DEVICE");
  const inCloud = ai.filter((e) => e.inferenceSource === "IN_CLOUD");
  const reasonCounts: Record<string, number> = {};
  for (const e of ai) reasonCounts[e.reason] = (reasonCounts[e.reason] ?? 0) + 1;
  const ran = onDevice.length + inCloud.length;
  return {
    aiEvents: ai.length,
    onDevice: onDevice.length,
    inCloud: inCloud.length,
    notRun: ai.length - ran,
    onDeviceShare: ran === 0 ? null : onDevice.length / ran,
    reasonCounts,
    medianLatencyMs: {
      ON_DEVICE: median(onDevice.map((e) => e.latencyMs)),
      IN_CLOUD: median(inCloud.map((e) => e.latencyMs)),
    },
    offlineMinutes: net.reduce((s, e) => s + e.latencyMs, 0) / 60000,
    cloudCallsAvoided: onDevice.length,
    bytesToCloud: ai.reduce((s, e) => s + (e.bytesToCloud || 0), 0),
    photosUploaded: ai.filter((e) => e.imageSentToCloud).length,
  };
}
