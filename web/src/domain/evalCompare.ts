import type { Extracted } from "./models";
import { normaliseNetQty } from "./validator";

export const EVAL_FIELDS = ["batchCode", "mfgDate", "expDate", "mrp", "fssaiLicence", "netQty", "vegMark", "seal"] as const;
export type EvalField = (typeof EVAL_FIELDS)[number];
export type EvalTruth = Partial<Record<EvalField, string | null>>;

/** Comparison form of a field: trimmed, lower-cased, empty -> null; netQty normalised; FSSAI spaces removed. */
export function normaliseField(field: EvalField, v: string | null | undefined): string | null {
  if (v == null) return null;
  let s = v.trim().toLowerCase();
  if (s === "") return null;
  if (field === "netQty") s = normaliseNetQty(s);
  else if (field === "fssaiLicence") s = s.replace(/\s+/g, "");
  return s;
}

export function fieldMatches(field: EvalField, got: string | null | undefined, truth: string | null | undefined): boolean {
  return normaliseField(field, got) === normaliseField(field, truth);
}

export function compareFields(
  extracted: Extracted,
  truth: EvalTruth,
): { correct: number; total: number; wrong: EvalField[] } {
  const wrong: EvalField[] = [];
  for (const f of EVAL_FIELDS) {
    if (!fieldMatches(f, extracted[f], truth[f])) wrong.push(f);
  }
  return { correct: EVAL_FIELDS.length - wrong.length, total: EVAL_FIELDS.length, wrong };
}
