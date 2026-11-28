import type { DefectClass, Extracted, Legibility, Seal, VegMark } from "./models";
import { DEFECT_CLASSES, LEGIBILITIES, SEALS, VEG_MARKS } from "./models";

export type ParseResult = { ok: true; extracted: Extracted } | { ok: false; error: string };

const NULLISH = new Set(["", "null", "n/a", "na", "-"]);

function toNullableString(v: unknown): string | null {
  if (v == null) return null;
  let s: string;
  if (typeof v === "string") s = v;
  else if (typeof v === "number" || typeof v === "boolean") s = String(v);
  else return null;
  s = s.trim();
  return NULLISH.has(s.toLowerCase()) ? null : s;
}

function toEnum<T extends string>(v: unknown, allowed: readonly T[], fallback: T): T {
  if (typeof v !== "string") return fallback;
  const u = v.trim().toUpperCase();
  return allowed.find((a) => a === u) ?? fallback;
}

export function parseT1(raw: string): ParseResult {
  let text = raw.replace(/```[a-zA-Z]*/g, "").trim();
  if (!text.startsWith("{") || !text.endsWith("}")) {
    const a = text.indexOf("{");
    const b = text.lastIndexOf("}");
    if (a < 0 || b < a) return { ok: false, error: "no JSON object found" };
    text = text.slice(a, b + 1);
  }
  let obj: unknown;
  try {
    obj = JSON.parse(text);
  } catch (e) {
    return { ok: false, error: `invalid JSON: ${(e as Error).message}` };
  }
  if (obj === null || typeof obj !== "object" || Array.isArray(obj)) return { ok: false, error: "not a JSON object" };
  const o = obj as Record<string, unknown>;
  if (typeof o.confidence !== "number" || Number.isNaN(o.confidence)) {
    return { ok: false, error: "confidence missing or not a number" };
  }
  return {
    ok: true,
    extracted: {
      batchCode: toNullableString(o.batchCode),
      mfgDate: toNullableString(o.mfgDate),
      expDate: toNullableString(o.expDate),
      mrp: toNullableString(o.mrp),
      fssaiLicence: toNullableString(o.fssaiLicence),
      netQty: toNullableString(o.netQty),
      vegMark: toEnum<VegMark>(o.vegMark, VEG_MARKS, "UNCLEAR"),
      seal: toEnum<Seal>(o.seal, SEALS, "UNCLEAR"),
      legibility: toEnum<Legibility>(o.legibility, LEGIBILITIES, "POOR"),
      confidence: Math.min(1, Math.max(0, o.confidence)),
    },
  };
}

export function parseT2(raw: string): DefectClass {
  const t = raw.replace(/["'`]/g, "").trim().toUpperCase();
  const exact = DEFECT_CLASSES.find((c) => c === t);
  if (exact) return exact;
  const hits = DEFECT_CLASSES.filter((c) => t.includes(c));
  return hits.length === 1 ? hits[0]! : "OTHER";
}
