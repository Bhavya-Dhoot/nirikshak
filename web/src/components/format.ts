import type { Inspection, Reason } from "../domain/models";
import type { ChipInput } from "./chipLogic";

/** Firestore timestamps arrive opaque; accept epoch ms, Date, or {toMillis()} / {seconds}. */
export function tsToMs(t: unknown): number | null {
  if (t == null) return null;
  if (typeof t === "number") return t;
  if (t instanceof Date) return t.getTime();
  const o = t as { toMillis?: () => number; seconds?: number };
  if (typeof o.toMillis === "function") return o.toMillis();
  if (typeof o.seconds === "number") return o.seconds * 1000;
  return null;
}

export const fmtTime = (ms: number | null) =>
  ms == null ? "-" : new Date(ms).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", second: "2-digit" });
export const fmtDateTime = (ms: number | null) =>
  ms == null ? "-" : new Date(ms).toLocaleString([], { day: "2-digit", month: "short", hour: "2-digit", minute: "2-digit" });
export const fmtMs = (ms: number | null | undefined) =>
  ms == null ? "-" : ms >= 1000 ? `${(ms / 1000).toFixed(1)} s` : `${Math.round(ms)} ms`;
export const fmtPct = (x: number | null | undefined, digits = 0) => (x == null ? "-" : `${(x * 100).toFixed(digits)}%`);
export function fmtBytes(n: number): string {
  if (n < 1024) return `${n} B`;
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`;
  return `${(n / 1024 / 1024).toFixed(2)} MB`;
}

export const CHECK_LABELS: Record<string, string> = {
  batch_present: "Batch code printed",
  mfg_present: "Manufacture date readable",
  exp_present: "Expiry date readable",
  exp_after_mfg: "Expiry after manufacture",
  not_expired: "Not expired",
  shelf_life: "Minimum shelf life",
  fssai_format: "FSSAI licence format",
  mrp_present: "MRP printed",
  net_qty_match: "Net quantity matches SKU",
  veg_mark: "Veg mark present",
  seal_intact: "Seal intact",
  legible: "Label legible",
};
export const checkLabel = (id: string) => CHECK_LABELS[id] ?? id.replace(/_/g, " ");

export const REASON_TEXT: Record<Reason, string> = {
  CAPABILITY: "The task needs a capability the on-device model lacks, so it ran in the cloud.",
  SIZE: "The estimated input is over the on-device token budget, so it ran in the cloud.",
  POLICY: "Policy sends this task type to the cloud.",
  DEFAULT_LOCAL: "Within budget and allowed on-device, so the on-device model ran it.",
  OFFLINE_QUEUED: "Offline and cloud-only, so a job was queued.",
  FORCED_CLOUD: "Cloud was forced for testing.",
  SCHEMA_RETRY: "The first output did not match the schema, so it was retried once.",
  SCHEMA_ESCALATE: "The output failed the schema twice, so it was escalated.",
  LOW_CONFIDENCE: "On-device confidence was below the threshold, so a cloud second opinion ran.",
  CRITICAL: "A critical result always gets a cloud second opinion.",
  NO_LOCAL_MODEL: "There is no on-device model on this device, so the cloud ran it.",
  BUSY_FALLBACK: "The on-device model was busy, so the cloud ran it.",
  QUOTA_FALLBACK: "The on-device quota was used up, so the cloud ran it.",
  OFFLINE_PERIOD: "Connectivity record.",
};

/** Inputs for SourceChip derived from a stored inspection (never hard-coded text). */
export function inspectionChip(i: Inspection): ChipInput {
  return {
    inferenceSource: i.inferenceSource,
    model: i.model,
    hasLocalModel: i.routingReason !== "NO_LOCAL_MODEL",
    queued: i.secondOpinion?.status === "queued" || i.secondOpinion?.status === "running",
  };
}

export function secondOpinionSummary(i: Inspection): string {
  const so = i.secondOpinion;
  if (!so) return "-";
  if (so.status === "queued" || so.status === "running") return "Waiting for cloud";
  if (so.status === "error") return "Failed";
  return so.result?.agreesWithDevice ? "Cloud agrees" : `Cloud differs (${so.result?.disagreements.length ?? 0})`;
}
