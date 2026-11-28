import { describe, expect, it } from "vitest";
import { computeLedger, median, percentile } from "./ledger";
import type { RoutingEvent } from "./models";

type E = Pick<RoutingEvent, "task" | "inferenceSource" | "reason" | "latencyMs" | "bytesToCloud" | "imageSentToCloud">;
const ev = (o: Partial<E>): E => ({
  task: "T1", inferenceSource: "ON_DEVICE", reason: "DEFAULT_LOCAL", latencyMs: 1000, bytesToCloud: 0, imageSentToCloud: false, ...o,
});

describe("median / percentile", () => {
  it("handles empty, odd and even lists", () => {
    expect(median([])).toBeNull();
    expect(median([5, 1, 3])).toBe(3);
    expect(median([1, 2, 3, 4])).toBe(2.5);
    expect(percentile([], 90)).toBeNull();
    expect(percentile([1, 2, 3, 4, 5, 6, 7, 8, 9, 10], 90)).toBe(9);
    expect(percentile([7], 90)).toBe(7);
  });
});

describe("computeLedger", () => {
  it("returns zeros and nulls for no events", () => {
    const l = computeLedger([]);
    expect(l.onDeviceShare).toBeNull();
    expect(l.offlineMinutes).toBe(0);
    expect(l.medianLatencyMs).toEqual({ ON_DEVICE: null, IN_CLOUD: null });
    expect(l.photosUploaded).toBe(0);
  });

  it("excludes NET from AI counts and sums its latency as offline minutes", () => {
    const l = computeLedger([
      ev({}),
      ev({ task: "NET", inferenceSource: "NONE", reason: "OFFLINE_PERIOD", latencyMs: 90_000 }),
      ev({ task: "NET", inferenceSource: "NONE", reason: "OFFLINE_PERIOD", latencyMs: 30_000 }),
    ]);
    expect(l.aiEvents).toBe(1);
    expect(l.offlineMinutes).toBe(2);
    expect(l.reasonCounts).toEqual({ DEFAULT_LOCAL: 1 });
  });

  it("computes share, reasons, median latency per path, bytes, photos and avoided calls", () => {
    const l = computeLedger([
      ev({ latencyMs: 900 }),
      ev({ latencyMs: 1100 }),
      ev({ latencyMs: 1300 }),
      ev({ task: "T3", inferenceSource: "IN_CLOUD", reason: "POLICY", latencyMs: 2400, bytesToCloud: 3000 }),
      ev({ task: "T4", inferenceSource: "IN_CLOUD", reason: "SIZE", latencyMs: 3600, bytesToCloud: 5000, imageSentToCloud: true }),
      ev({ task: "T3", inferenceSource: "NONE", reason: "OFFLINE_QUEUED", latencyMs: 0 }),
    ]);
    expect(l.aiEvents).toBe(6);
    expect(l.onDevice).toBe(3);
    expect(l.inCloud).toBe(2);
    expect(l.notRun).toBe(1);
    expect(l.onDeviceShare).toBeCloseTo(0.6);
    expect(l.reasonCounts).toEqual({ DEFAULT_LOCAL: 3, POLICY: 1, SIZE: 1, OFFLINE_QUEUED: 1 });
    expect(l.medianLatencyMs).toEqual({ ON_DEVICE: 1100, IN_CLOUD: 3000 });
    expect(l.cloudCallsAvoided).toBe(3);
    expect(l.bytesToCloud).toBe(8000);
    expect(l.photosUploaded).toBe(1);
  });
});
