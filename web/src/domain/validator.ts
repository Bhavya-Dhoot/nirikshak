import type { Check, CheckSeverity, Extracted, Severity, Sku, ValidationResult, Verdict } from "./models";

interface Ymd { y: number; m: number; d: number }

const pad = (n: number, w: number) => String(n).padStart(w, "0");
const fmt = (t: Ymd) => `${pad(t.y, 4)}-${pad(t.m, 2)}-${pad(t.d, 2)}`;
const isLeap = (y: number) => (y % 4 === 0 && y % 100 !== 0) || y % 400 === 0;
const daysInMonth = (y: number, m: number) => [31, isLeap(y) ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][m - 1]!;

/** Calendar day number (days since 1970-01-01), timezone-free (UTC arithmetic only). */
function dayNumber({ y, m, d }: Ymd): number {
  return Date.UTC(y, m - 1, d) / 86_400_000;
}

function build(y: number, m: number, d: number | "last"): Ymd | null {
  if (m < 1 || m > 12 || y < 1) return null;
  const dim = daysInMonth(y, m);
  const day = d === "last" ? dim : d;
  if (day < 1 || day > dim) return null;
  return { y, m, d: day };
}

/** Accepted: YYYY-MM-DD, YYYY-MM, DD/MM/YYYY, DD-MM-YYYY, MM/YYYY. Month-only: day 1 (mfg) or last day (exp). */
export function parseDate(raw: string | null, monthOnly: "first" | "last"): Ymd | null {
  if (raw == null) return null;
  const s = raw.trim();
  const md: number | "last" = monthOnly === "first" ? 1 : "last";
  let r: RegExpMatchArray | null;
  if ((r = s.match(/^(\d{4})-(\d{2})-(\d{2})$/))) return build(+r[1]!, +r[2]!, +r[3]!);
  if ((r = s.match(/^(\d{4})-(\d{2})$/))) return build(+r[1]!, +r[2]!, md);
  if ((r = s.match(/^(\d{2})([/-])(\d{2})\2(\d{4})$/))) return build(+r[4]!, +r[3]!, +r[1]!);
  if ((r = s.match(/^(\d{2})\/(\d{4})$/))) return build(+r[2]!, +r[1]!, md);
  return null;
}

export function normaliseNetQty(s: string): string {
  return s
    .toLowerCase()
    .replace(/\s+/g, "")
    .replace(/(grams|gram|gms|gm)$/, "g")
    .replace(/kgs$/, "kg")
    .replace(/mls$/, "ml");
}

const RANK: Record<string, number> = { CRITICAL: 3, MAJOR: 2, MINOR: 1 };

export function validate(extracted: Extracted, sku: Sku, today: string): ValidationResult {
  const t = parseDate(today, "first");
  if (!t) throw new Error(`invalid today: ${today}`);
  const todayN = dayNumber(t);
  const poor = extracted.legibility === "POOR";
  const checks: Check[] = [];
  const add = (id: string, pass: boolean, evidence: string, severity: CheckSeverity, nullField = false) => {
    checks.push({ id, pass, evidence, severity: pass ? null : nullField && poor ? "REVIEW" : severity });
  };

  add("batch_present", extracted.batchCode != null,
    extracted.batchCode != null ? `batch ${extracted.batchCode}` : "batch code not read", "MAJOR", true);

  const mfg = parseDate(extracted.mfgDate, "first");
  add("mfg_present", mfg != null,
    mfg ? `MFG ${fmt(mfg)}` : `MFG not readable (read: ${extracted.mfgDate ?? "nothing"})`, "MAJOR", true);

  const exp = parseDate(extracted.expDate, "last");
  add("exp_present", exp != null,
    exp ? `EXP ${fmt(exp)}` : `EXP not readable (read: ${extracted.expDate ?? "nothing"})`, "CRITICAL", true);

  if (mfg && exp) {
    add("exp_after_mfg", dayNumber(exp) > dayNumber(mfg), `EXP ${fmt(exp)} vs MFG ${fmt(mfg)}`, "CRITICAL");
  }
  if (exp) {
    const left = dayNumber(exp) - todayN;
    add("not_expired", left >= 0,
      left >= 0 ? `EXP ${fmt(exp)} is on or after today ${fmt(t)}` : `EXP ${fmt(exp)} is before today ${fmt(t)}`,
      "CRITICAL");
    add("shelf_life", left >= sku.minShelfLifeDays, `${left} days left, need ${sku.minShelfLifeDays}`, "MAJOR");
  }

  const fssai = extracted.fssaiLicence == null ? null : extracted.fssaiLicence.replace(/\s+/g, "");
  add("fssai_format", fssai != null && /^\d{14}$/.test(fssai),
    fssai == null ? "FSSAI licence not read" : `read: ${fssai} (${fssai.length} digits)`,
    fssai == null ? "CRITICAL" : "MAJOR", fssai == null);

  add("mrp_present", extracted.mrp != null,
    extracted.mrp != null ? `MRP ${extracted.mrp}` : "MRP not read", "MAJOR", true);

  const qty = extracted.netQty == null ? null : normaliseNetQty(extracted.netQty);
  const skuQty = normaliseNetQty(sku.netQty);
  add("net_qty_match", qty != null && qty === skuQty,
    qty == null ? "net quantity not read" : `read ${qty}, expected ${skuQty}`, "MAJOR", qty == null);

  add("veg_mark", extracted.vegMark === "PRESENT", `veg mark ${extracted.vegMark}`,
    extracted.vegMark === "ABSENT" ? "MAJOR" : "REVIEW");
  add("seal_intact", extracted.seal === "INTACT", `seal ${extracted.seal}`,
    extracted.seal === "DAMAGED" ? "CRITICAL" : "REVIEW");
  add("legible", extracted.legibility === "GOOD", `legibility ${extracted.legibility}`, "MINOR");

  const failed = checks.filter((c) => !c.pass);
  const verdict: Verdict = failed.some((c) => c.severity === "CRITICAL" || c.severity === "MAJOR")
    ? "FAIL"
    : failed.some((c) => c.severity === "REVIEW")
      ? "NEEDS_REVIEW"
      : "PASS";
  let best = 0;
  let severity: Severity = "NONE";
  for (const c of failed) {
    const r = RANK[c.severity ?? ""] ?? 0;
    if (r > best) { best = r; severity = c.severity as Severity; }
  }
  return { checks, verdict, severity };
}
