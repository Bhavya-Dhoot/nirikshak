import { describe, expect, it } from "vitest";
import type { EvalRow } from "../data/api";
import { evalMarkdown, summarize } from "./evalSummary";

const row = (o: Partial<EvalRow>): EvalRow => ({
  file: "label_01.png", skuId: "sku-a", expectedVerdict: "PASS", expectedFailedCheck: null, verdict: "PASS", failedChecks: [],
  fieldsCorrect: 8, fieldsTotal: 8, inferenceSource: "ON_DEVICE", model: "Chrome built-in", latencyMs: 1000, error: null, ...o,
});

describe("summarize", () => {
  it("computes accuracy and per-path latency", () => {
    const s = summarize([
      row({ latencyMs: 1000 }),
      row({ latencyMs: 2000, fieldsCorrect: 6 }),
      row({ inferenceSource: "IN_CLOUD", latencyMs: 3000, verdict: "FAIL" }),
      row({ inferenceSource: "IN_CLOUD", latencyMs: 5000 }),
    ]);
    expect(s.fieldAccuracy).toBeCloseTo(30 / 32);
    expect(s.verdictAccuracy).toBe(0.75);
    expect(s.perPath.ON_DEVICE).toEqual({ runs: 2, medianMs: 1500, p90Ms: 2000 });
    expect(s.perPath.IN_CLOUD).toEqual({ runs: 2, medianMs: 4000, p90Ms: 5000 });
  });
  it("counts errors as wrong and leaves them out of latency", () => {
    const s = summarize([row({}), row({ error: "boom", verdict: null, latencyMs: 9999 })]);
    expect(s.errors).toBe(1);
    expect(s.verdictAccuracy).toBe(0.5);
    expect(s.perPath.ON_DEVICE.runs).toBe(1);
  });
  it("handles no rows", () => {
    const s = summarize([]);
    expect(s.fieldAccuracy).toBeNull();
    expect(evalMarkdown("Empty", [])).toContain("n/a");
  });
});
