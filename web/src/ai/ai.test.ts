import { describe, expect, it } from "vitest";
import { bytesSentToCloud, mapInferenceSource, modelLabel, ON_DEVICE_MODEL_LABEL } from "./inferenceSource";
import { fillPrompt, promptTemplate } from "./prompts";
import { cloudSchema, onDeviceSchema } from "./schemas";
import { cloudModelFor, parseT4, summariseInspections, t1Prompt, t2Prompt, t4Prompt, t6Prompt } from "./tasks";
import { mapAvailability } from "./deviceModel";
import { DEFAULT_CONFIG } from "./routingPolicy";

describe("inferenceSource mapping", () => {
  it("maps SDK strings", () => {
    expect(mapInferenceSource("on_device")).toBe("ON_DEVICE");
    expect(mapInferenceSource("in_cloud")).toBe("IN_CLOUD");
    expect(mapInferenceSource(undefined)).toBe("IN_CLOUD");
  });
  it("labels the model", () => {
    expect(modelLabel("ON_DEVICE", "gemini-x")).toBe(ON_DEVICE_MODEL_LABEL);
    expect(modelLabel("IN_CLOUD", "gemini-x")).toBe("gemini-x");
  });
  it("counts bytes only for cloud runs, in UTF-8", () => {
    expect(bytesSentToCloud("ON_DEVICE", "abc", 100)).toBe(0);
    expect(bytesSentToCloud("IN_CLOUD", "abc", 100)).toBe(103);
    expect(bytesSentToCloud("IN_CLOUD", "é", 0)).toBe(2);
  });
  it("maps Chrome availability", () => {
    expect(mapAvailability("downloadable")).toBe("downloadable");
    expect(mapAvailability("unavailable")).toBe("unavailable");
    expect(mapAvailability("weird")).toBe("unknown");
  });
});

describe("prompt filling", () => {
  it("fills T1 and keeps the short variant", () => {
    const sku = { name: "Sunrise Oat Cookies 200 g", netQty: "200 g" };
    const full = t1Prompt(sku, DEFAULT_CONFIG);
    expect(full).toContain("SKU: Sunrise Oat Cookies 200 g. Expected net quantity: 200 g.");
    expect(full).not.toMatch(/\{[a-z_]+\}/);
    expect(t1Prompt(sku, DEFAULT_CONFIG, true)).toBe("Read the pack label. Return JSON only. Use null for anything not visible. SKU: Sunrise Oat Cookies 200 g.");
  });
  it("fills T2, T4, T6 and does not expand $ patterns", () => {
    expect(t2Prompt("seal $& leaking")).toContain('Note: "seal $& leaking"');
    const t4 = t4Prompt({ id: "b1" }, [{ id: "i1", clientCreatedAt: 1, verdict: "FAIL", failedChecks: [], defectClass: null, note: null }]);
    expect(t4).toContain('Batch: {"id":"b1"}');
    expect(t4).toContain('"id":"i1"');
    const t6 = t6Prompt([{ id: "legible", pass: false, evidence: "poor", severity: "MINOR" }, { id: "x", pass: true, evidence: "", severity: null }], "Oat");
    expect(t6).toContain('"id":"legible"');
    expect(t6).not.toContain('"id":"x"');
    expect(t6).toContain("SKU: Oat.");
  });
  it("throws on an unfilled placeholder and leaves literal braces", () => {
    expect(() => fillPrompt("hi {name}", {})).toThrow(/name/);
    expect(promptTemplate("T3", "v1")).toContain("{field, deviceValue, yourValue}");
  });
});

describe("schemas and tasks", () => {
  it("converts nullable for on-device constraints", () => {
    const t1 = onDeviceSchema("T1") as { properties: Record<string, { type: unknown; nullable?: boolean }> };
    expect(t1.properties.batchCode!.type).toEqual(["string", "null"]);
    expect(t1.properties.batchCode!.nullable).toBeUndefined();
    expect((cloudSchema("T1") as { properties: Record<string, { nullable?: boolean }> }).properties.batchCode!.nullable).toBe(true);
    expect(onDeviceSchema("T2")).toEqual(cloudSchema("T2"));
  });
  it("picks the cloud model per task", () => {
    for (const t of ["T1", "T2", "T5"] as const) expect(cloudModelFor(t, DEFAULT_CONFIG)).toBe(DEFAULT_CONFIG.cloud_lite_model_name);
    for (const t of ["T3", "T4", "T6"] as const) expect(cloudModelFor(t, DEFAULT_CONFIG)).toBe(DEFAULT_CONFIG.cloud_model_name);
  });
  it("summarises at most 200 inspections", () => {
    const many = Array.from({ length: 250 }, (_, i) => ({
      id: `i${i}`, clientCreatedAt: i, verdict: "FAIL" as const, defectClass: null, note: null,
      checks: [{ id: "legible", pass: false, evidence: "", severity: "MINOR" as const }, { id: "ok", pass: true, evidence: "", severity: null }],
    }));
    const s = summariseInspections(many);
    expect(s).toHaveLength(200);
    expect(s[0]!.failedChecks).toEqual(["legible"]);
  });
  it("parses T4 output", () => {
    const good = { problemStatement: "p", suspectedRootCauses: [{ cause: "c", evidenceInspectionIds: ["i1"], likelihood: "HIGH" }],
      containment: [], correctiveActions: [{ action: "a", owner: "o", dueInDays: 2 }], preventiveActions: [], holdBatch: true, rationale: "r" };
    expect(parseT4("```json\n" + JSON.stringify(good) + "\n```")).toEqual({ ok: true, value: good });
    expect(parseT4("nope").ok).toBe(false);
    expect(parseT4(JSON.stringify({ ...good, holdBatch: "yes" })).ok).toBe(false);
  });
});
