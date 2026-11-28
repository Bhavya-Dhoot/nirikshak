import { describe, expect, it } from "vitest";
import { buildShiftStats, localDate } from "./stats";
import type { Check } from "./models";

const chk = (id: string, pass: boolean): Check => ({ id, pass, evidence: "", severity: pass ? null : "MAJOR" });
const ins = (o: Record<string, unknown>) => ({
  verdict: "PASS", line: "L1", shift: "A", checks: [], defectClass: null, inferenceSource: "ON_DEVICE", ...o,
}) as never;

describe("buildShiftStats", () => {
  const list = [
    ins({}),
    ins({ verdict: "FAIL", checks: [chk("seal_intact", false), chk("legible", true)], defectClass: "SEAL_LEAK", inferenceSource: "IN_CLOUD" }),
    ins({ verdict: "FAIL", line: "L2", checks: [chk("seal_intact", false)], defectClass: "SEAL_LEAK" }),
    ins({ verdict: "NEEDS_REVIEW", line: "L2", shift: "B", inferenceSource: "NONE", checks: [chk("batch_present", false)] }),
  ];

  it("aggregates a day", () => {
    const s = buildShiftStats({ inspections: list, queuedJobs: 2, date: "2026-11-29", shift: null });
    expect(s.totals).toEqual({ inspections: 4, pass: 1, fail: 2, review: 1, queuedJobs: 2 });
    expect(s.byDefectClass).toEqual({ SEAL_LEAK: 2 });
    expect(s.byFailedCheck).toEqual({ seal_intact: 2, batch_present: 1 });
    expect(s.byLine).toEqual({ L1: { inspections: 2, fail: 1, review: 0 }, L2: { inspections: 2, fail: 1, review: 1 } });
    expect(s.onDeviceShare).toBe(0.67); // 2 of 3 runs; NONE excluded
  });

  it("filters by shift", () => {
    const s = buildShiftStats({ inspections: list, queuedJobs: 0, date: "2026-11-29", shift: "B" });
    expect(s.totals.inspections).toBe(1);
    expect(s.shift).toBe("B");
    expect(s.onDeviceShare).toBe(0);
  });

  it("handles an empty day", () => {
    const s = buildShiftStats({ inspections: [], queuedJobs: 0, date: "2026-11-29", shift: null });
    expect(s.totals.inspections).toBe(0);
    expect(s.onDeviceShare).toBe(0);
  });

  it("formats local dates", () => {
    expect(localDate(new Date(2026, 0, 5))).toBe("2026-01-05");
  });
});
