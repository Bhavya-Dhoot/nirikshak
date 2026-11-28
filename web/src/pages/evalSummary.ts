import type { EvalRow } from "../data/api";
import { median, percentile } from "../domain/ledger";

export interface PathStats { runs: number; medianMs: number | null; p90Ms: number | null }
export interface EvalSummary {
  rows: number;
  errors: number;
  fieldAccuracy: number | null;
  verdictAccuracy: number | null;
  perPath: { ON_DEVICE: PathStats; IN_CLOUD: PathStats };
}

function path(rows: EvalRow[], src: "ON_DEVICE" | "IN_CLOUD"): PathStats {
  const ms = rows.filter((r) => r.inferenceSource === src && !r.error).map((r) => r.latencyMs);
  return { runs: ms.length, medianMs: median(ms), p90Ms: percentile(ms, 90) };
}

/** Errored rows count as wrong for accuracy (they stay in the denominator) and are excluded from latency. */
export function summarize(rows: EvalRow[]): EvalSummary {
  const fieldsTotal = rows.reduce((s, r) => s + r.fieldsTotal, 0);
  return {
    rows: rows.length,
    errors: rows.filter((r) => r.error).length,
    fieldAccuracy: fieldsTotal ? rows.reduce((s, r) => s + (r.error ? 0 : r.fieldsCorrect), 0) / fieldsTotal : null,
    verdictAccuracy: rows.length ? rows.filter((r) => !r.error && r.verdict === r.expectedVerdict).length / rows.length : null,
    perPath: { ON_DEVICE: path(rows, "ON_DEVICE"), IN_CLOUD: path(rows, "IN_CLOUD") },
  };
}

const pct = (x: number | null) => (x == null ? "n/a" : `${(x * 100).toFixed(1)}%`);
const ms = (x: number | null) => (x == null ? "n/a" : `${Math.round(x)} ms`);

/** Markdown block for docs/RESULTS.md. */
export function evalMarkdown(title: string, rows: EvalRow[]): string {
  const s = summarize(rows);
  const lines = [
    `### ${title}`,
    "",
    `| Metric | Value |`,
    `|---|---|`,
    `| Labels | ${s.rows}${s.errors ? ` (${s.errors} errored)` : ""} |`,
    `| Field accuracy | ${pct(s.fieldAccuracy)} |`,
    `| Verdict accuracy | ${pct(s.verdictAccuracy)} |`,
    `| On-device latency (median / P90) | ${s.perPath.ON_DEVICE.runs ? `${ms(s.perPath.ON_DEVICE.medianMs)} / ${ms(s.perPath.ON_DEVICE.p90Ms)} over ${s.perPath.ON_DEVICE.runs} runs` : "n/a"} |`,
    `| Cloud latency (median / P90) | ${s.perPath.IN_CLOUD.runs ? `${ms(s.perPath.IN_CLOUD.medianMs)} / ${ms(s.perPath.IN_CLOUD.p90Ms)} over ${s.perPath.IN_CLOUD.runs} runs` : "n/a"} |`,
    "",
    "| File | SKU | Expected | Got | Failed checks | Fields | Path | Latency |",
    "|---|---|---|---|---|---|---|---|",
    ...rows.map((r) =>
      `| ${r.file} | ${r.skuId} | ${r.expectedVerdict} | ${r.error ? `error: ${r.error}` : r.verdict} | ${r.failedChecks.join(", ") || "-"} | ${r.fieldsCorrect}/${r.fieldsTotal} | ${r.inferenceSource} (${r.model || "-"}) | ${r.latencyMs} ms |`),
  ];
  return lines.join("\n");
}
