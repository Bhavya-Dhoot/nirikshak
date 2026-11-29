import { z } from "zod";
import type { Check, Inspection, Sku, Task } from "../domain/models";
import type { CapaReport } from "../domain/models";
import { estimateTokens } from "./tokenEstimator";
import type { RoutingConfig } from "./routingPolicy";
import { resolvedFailedChecks, resolvedVerdict } from "../domain/resolved";
import { fillPrompt, promptTemplate } from "./prompts";

/** T1/T2/T5 are the on-device-preferred (lite) tasks; T3/T4/T6 use the full cloud model. */
export function cloudModelFor(task: Task, cfg: RoutingConfig): string {
  // Interactive tasks (T1, T2, T5, T6) use the fast model; background reasoning (T3 second opinion, T4 CAPA) the stronger one.
  return task === "T3" || task === "T4" ? cfg.cloud_model_name : cfg.cloud_lite_model_name;
}

export type Parsed<T> = { ok: true; value: T } | { ok: false; error: string };

export interface InspectionSummary {
  id: string;
  clientCreatedAt: number;
  verdict: string;
  failedChecks: string[];
  defectClass: string | null;
  note: string | null;
}

export const MAX_CAPA_INSPECTIONS = 200;

export function summariseInspections(
  list: Array<Pick<Inspection, "verdict" | "checks" | "defectClass" | "note" | "clientCreatedAt"> & Partial<Pick<Inspection, "extracted" | "secondOpinion">> & { id: string }>,
): InspectionSummary[] {
  return list.slice(0, MAX_CAPA_INSPECTIONS).map((i) => ({
    id: i.id,
    clientCreatedAt: i.clientCreatedAt,
    verdict: resolvedVerdict(i),
    failedChecks: resolvedFailedChecks(i),
    defectClass: i.defectClass ?? null,
    note: i.note ?? null,
  }));
}

export const t1Prompt = (sku: Pick<Sku, "name" | "netQty">, cfg: RoutingConfig, short = false) =>
  fillPrompt(promptTemplate("T1", short ? "short" : "default", cfg), { sku_name: sku.name, net_qty: sku.netQty });

export const t2Prompt = (note: string) => fillPrompt(promptTemplate("T2", "default"), { note });

export const t4Prompt = (batch: unknown, summaries: InspectionSummary[]) =>
  fillPrompt(promptTemplate("T4", "default"), {
    batch_json: JSON.stringify(batch),
    inspections_json: JSON.stringify(summaries),
  });

export const t5Prompt = (stats: unknown) =>
  fillPrompt(promptTemplate("T5", "default"), { shift_stats_json: JSON.stringify(stats) });

export function t6Prompt(checks: Check[], skuName: string): string {
  const failed = checks.filter((c) => !c.pass).map((c) => ({ id: c.id, evidence: c.evidence, severity: c.severity }));
  return fillPrompt(promptTemplate("T6", "default"), { failed_checks_json: JSON.stringify(failed), sku_name: skuName });
}

export { estimateTokens };

const capaSchema = z.object({
  problemStatement: z.string(),
  suspectedRootCauses: z.array(z.object({
    cause: z.string(),
    evidenceInspectionIds: z.array(z.string()),
    likelihood: z.enum(["HIGH", "MEDIUM", "LOW"]),
  })),
  containment: z.array(z.string()),
  correctiveActions: z.array(z.object({ action: z.string(), owner: z.string(), dueInDays: z.number() })),
  preventiveActions: z.array(z.string()),
  holdBatch: z.boolean(),
  rationale: z.string(),
});

function jsonText(raw: string): string {
  const text = raw.replace(/```[a-zA-Z]*/g, "").trim();
  const a = text.indexOf("{");
  const b = text.lastIndexOf("}");
  return a >= 0 && b > a ? text.slice(a, b + 1) : text;
}

export function parseT4(raw: string): Parsed<CapaReport> {
  let obj: unknown;
  try {
    obj = JSON.parse(jsonText(raw));
  } catch (e) {
    return { ok: false, error: `invalid JSON: ${(e as Error).message}` };
  }
  const r = capaSchema.safeParse(obj);
  return r.success ? { ok: true, value: r.data } : { ok: false, error: r.error.message };
}

export function parseText(raw: string): Parsed<string> {
  const t = raw.trim();
  return t ? { ok: true, value: t } : { ok: false, error: "empty response" };
}
