import type { InferenceSource, Mode, Platform, Reason, Severity, Task } from "../domain/models";

/** Mirrors firebase/remoteconfig.template.json (typed). */
export interface RoutingConfig {
  cloud_model_name: string;
  cloud_lite_model_name: string;
  ondevice_model_category: string;
  ondevice_conf_threshold: number;
  critical_always_cloud: boolean;
  second_opinion_send_image: boolean;
  max_ondevice_tokens_android: number;
  max_ondevice_tokens_web: number;
  capa_trigger_fail_count: number;
  defect_taxonomy_version: string;
  prompt_t1_version: string;
}

export const DEFAULT_CONFIG: RoutingConfig = {
  cloud_model_name: "gemini-3.8-flash",
  cloud_lite_model_name: "gemini-3.5-flash-lite",
  ondevice_model_category: "PREVIEW",
  ondevice_conf_threshold: 0.75,
  critical_always_cloud: true,
  second_opinion_send_image: false,
  max_ondevice_tokens_android: 3000,
  max_ondevice_tokens_web: 6000,
  capa_trigger_fail_count: 3,
  defect_taxonomy_version: "v1",
  prompt_t1_version: "v1",
};

export interface DecideInput {
  task: Task;
  platform: Platform;
  online: boolean;
  tokensEst: number;
  needsCapability?: boolean;
  forceCloud?: boolean;
}

export function decide(i: DecideInput, cfg: RoutingConfig): { mode: Mode; reason: Reason } {
  let r: { mode: Mode; reason: Reason };
  const budget = i.platform === "android" ? cfg.max_ondevice_tokens_android : cfg.max_ondevice_tokens_web;
  if (i.forceCloud) r = { mode: "ONLY_IN_CLOUD", reason: "FORCED_CLOUD" };
  else if (i.needsCapability) r = { mode: "ONLY_IN_CLOUD", reason: "CAPABILITY" };
  else if (i.tokensEst > budget) r = { mode: "ONLY_IN_CLOUD", reason: "SIZE" };
  else if (i.task === "T3" || i.task === "T4" || i.task === "T6") r = { mode: "ONLY_IN_CLOUD", reason: "POLICY" };
  else r = { mode: "PREFER_ON_DEVICE", reason: "DEFAULT_LOCAL" };
  if (r.mode === "ONLY_IN_CLOUD" && !i.online) return { mode: "QUEUE", reason: "OFFLINE_QUEUED" };
  return r;
}

export function afterT1(
  i: { inferenceSource: InferenceSource; confidence: number; severity: Severity },
  cfg: RoutingConfig,
): { secondOpinion: boolean; reason: "LOW_CONFIDENCE" | "CRITICAL" | null } {
  if (i.inferenceSource !== "ON_DEVICE") return { secondOpinion: false, reason: null };
  if (i.confidence < cfg.ondevice_conf_threshold) return { secondOpinion: true, reason: "LOW_CONFIDENCE" };
  if (i.severity === "CRITICAL" && cfg.critical_always_cloud) return { secondOpinion: true, reason: "CRITICAL" };
  return { secondOpinion: false, reason: null };
}

export type SchemaFailureAction = "RETRY_SHORT" | "CLOUD" | "NEEDS_REVIEW" | "NEEDS_REVIEW_QUEUE";

export function onSchemaFailure(i: {
  attempt: number;
  online: boolean;
  alreadyCloud: boolean;
}): { action: SchemaFailureAction; reason: "SCHEMA_RETRY" | "SCHEMA_ESCALATE" } {
  if (i.attempt <= 1) return { action: "RETRY_SHORT", reason: "SCHEMA_RETRY" };
  if (i.alreadyCloud) return { action: "NEEDS_REVIEW", reason: "SCHEMA_ESCALATE" };
  if (i.online) return { action: "CLOUD", reason: "SCHEMA_ESCALATE" };
  return { action: "NEEDS_REVIEW_QUEUE", reason: "SCHEMA_ESCALATE" };
}

export function shouldQueueCapa(i: { failCount: number; threshold: number; capaJobExists: boolean }): boolean {
  return i.failCount >= i.threshold && !i.capaJobExists;
}
