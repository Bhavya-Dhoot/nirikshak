import { describe, expect, it } from "vitest";
import manifest from "../../../seed/label_manifest.json";
import { compareFields, fieldMatches } from "./evalCompare";
import type { Extracted } from "./models";

const truth = {
  batchCode: "MI2211A60", mfgDate: "2026-11-22", expDate: "2027-08-19", mrp: "Rs 20.00",
  fssaiLicence: "11815908301661", netQty: "40 g", vegMark: "PRESENT", seal: "INTACT",
};
const base: Extracted = {
  batchCode: "MI2211A60", mfgDate: "2026-11-22", expDate: "2027-08-19", mrp: "Rs 20.00",
  fssaiLicence: "11815908301661", netQty: "40 g", vegMark: "PRESENT", seal: "INTACT", legibility: "GOOD", confidence: 0.9,
};

describe("compareFields", () => {
  it("all correct", () => expect(compareFields(base, truth)).toEqual({ correct: 8, total: 8, wrong: [] }));
  it("trims and ignores case", () => {
    expect(fieldMatches("batchCode", "  mi2211a60 ", "MI2211A60")).toBe(true);
    expect(fieldMatches("mrp", "rs 20.00", "Rs 20.00")).toBe(true);
  });
  it("normalises net quantity", () => {
    expect(fieldMatches("netQty", "40 grams", "40 g")).toBe(true);
    expect(fieldMatches("netQty", "0.4 kg", "40 g")).toBe(false);
  });
  it("removes spaces in FSSAI", () => expect(fieldMatches("fssaiLicence", "1181 5908 3016 61", "11815908301661")).toBe(true));
  it("null handling", () => {
    expect(fieldMatches("expDate", null, null)).toBe(true);
    expect(fieldMatches("expDate", null, "2027-08-19")).toBe(false);
    expect(fieldMatches("expDate", "2027-08-19", null)).toBe(false);
  });
  it("lists wrong fields", () => {
    const r = compareFields({ ...base, seal: "DAMAGED", mrp: null }, truth);
    expect(r.correct).toBe(6);
    expect(r.wrong).toEqual(["mrp", "seal"]);
  });
  it("ground truth compared against itself is perfect for every manifest row", () => {
    for (const m of manifest as unknown as { truth: Record<string, string | null> }[]) {
      const ex = { ...base, ...m.truth } as unknown as Extracted;
      expect(compareFields(ex, m.truth).correct).toBe(8);
    }
  });
});
