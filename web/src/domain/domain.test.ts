import { describe, expect, it } from "vitest";
import vectors from "../../../shared/test_vectors.json";
import rc from "../../../firebase/remoteconfig.template.json";
import { validate } from "./validator";
import { parseT1, parseT2 } from "./parse";
import { estimateTokens } from "../ai/tokenEstimator";
import { DEFAULT_CONFIG, afterT1, decide, onSchemaFailure, shouldQueueCapa, type RoutingConfig } from "../ai/routingPolicy";
import type { Extracted, Sku } from "./models";
import { resolvedFailedChecks, resolvedVerdict } from "./resolved";

/* eslint-disable @typescript-eslint/no-explicit-any */
const V = vectors as any;
const cfg: RoutingConfig = { ...DEFAULT_CONFIG, ...V.cfg };

describe("DEFAULT_CONFIG matches remoteconfig.template.json", () => {
  for (const [k, p] of Object.entries<any>(rc.parameters)) {
    it(k, () => {
      const raw: string = p.defaultValue.value;
      const typed = p.valueType === "NUMBER" ? Number(raw) : p.valueType === "BOOLEAN" ? raw === "true" : raw;
      expect((DEFAULT_CONFIG as any)[k]).toBe(typed);
    });
  }
});

describe("validator", () => {
  for (const c of V.validator.cases) {
    it(c.name, () => {
      const extracted = { ...V.validator.baseExtracted, ...c.override } as Extracted;
      const sku = V.skus[c.sku ?? "oat"] as Sku;
      const r = validate(extracted, sku, V.validator.today);
      expect(r.checks.filter((x) => !x.pass).map((x) => x.id)).toEqual(c.expect.failedChecks);
      expect(r.verdict).toBe(c.expect.verdict);
      expect(r.severity).toBe(c.expect.severity);
    });
  }
});

describe("decide", () => {
  for (const c of V.decide) {
    it(c.name, () => expect(decide(c.in, cfg)).toEqual(c.expect));
  }
});

describe("afterT1", () => {
  for (const c of V.afterT1) {
    it(c.name, () => expect(afterT1(c.in, { ...cfg, ...(c.cfg ?? {}) })).toEqual(c.expect));
  }
});

describe("onSchemaFailure", () => {
  for (const c of V.onSchemaFailure) {
    it(c.name, () => expect(onSchemaFailure(c.in)).toEqual(c.expect));
  }
});

describe("shouldQueueCapa", () => {
  V.shouldQueueCapa.forEach((c: any, i: number) => {
    it(`#${i} ${JSON.stringify(c.in)}`, () => expect(shouldQueueCapa(c.in)).toBe(c.expect));
  });
});

describe("tokenEstimate", () => {
  V.tokenEstimate.forEach((c: any, i: number) => {
    it(`#${i} ${JSON.stringify(c.in)}`, () => expect(estimateTokens(c.in.text, c.in.images)).toBe(c.expect));
  });
});

describe("parse", () => {
  for (const c of V.parse) {
    it(c.name, () => {
      const r = parseT1(c.raw);
      expect(r.ok).toBe(c.expect.ok);
      if (c.expect.ok && r.ok) expect(r.extracted).toEqual(c.expect.extracted);
    });
  }
});

describe("parseT2", () => {
  for (const c of V.parseT2) {
    it(c.raw, () => expect(parseT2(c.raw)).toBe(c.expect));
  }
});

describe("resolvedVerdict", () => {
  for (const c of V.resolvedVerdict) {
    it(c.name, () => {
      expect(resolvedVerdict(c.in)).toBe(c.expect.verdict);
      expect(resolvedFailedChecks(c.in)).toEqual(c.expect.failedChecks);
    });
  }
});
