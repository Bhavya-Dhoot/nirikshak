export const VERDICTS = ["PASS", "FAIL", "NEEDS_REVIEW"] as const;
export type Verdict = (typeof VERDICTS)[number];
export const SEVERITIES = ["CRITICAL", "MAJOR", "MINOR", "NONE"] as const;
export type Severity = (typeof SEVERITIES)[number];
export const CHECK_SEVERITIES = ["CRITICAL", "MAJOR", "MINOR", "REVIEW"] as const;
export type CheckSeverity = (typeof CHECK_SEVERITIES)[number];
export const INFERENCE_SOURCES = ["ON_DEVICE", "IN_CLOUD", "NONE"] as const;
export type InferenceSource = (typeof INFERENCE_SOURCES)[number];
export const TASKS = ["T1", "T2", "T3", "T4", "T5", "T6", "NET"] as const;
export type Task = (typeof TASKS)[number];
export const MODES = ["PREFER_ON_DEVICE", "ONLY_IN_CLOUD", "QUEUE"] as const;
export type Mode = (typeof MODES)[number];
export const REASONS = [
  "CAPABILITY", "SIZE", "POLICY", "DEFAULT_LOCAL", "OFFLINE_QUEUED", "FORCED_CLOUD", "SCHEMA_RETRY",
  "SCHEMA_ESCALATE", "LOW_CONFIDENCE", "CRITICAL", "NO_LOCAL_MODEL", "BUSY_FALLBACK", "QUOTA_FALLBACK",
  "OFFLINE_PERIOD",
] as const;
export type Reason = (typeof REASONS)[number];
export const VEG_MARKS = ["PRESENT", "ABSENT", "UNCLEAR"] as const;
export type VegMark = (typeof VEG_MARKS)[number];
export const SEALS = ["INTACT", "DAMAGED", "UNCLEAR"] as const;
export type Seal = (typeof SEALS)[number];
export const LEGIBILITIES = ["GOOD", "POOR"] as const;
export type Legibility = (typeof LEGIBILITIES)[number];
export const DEFECT_CLASSES = [
  "SEAL_LEAK", "LABEL_MISPRINT", "EXPIRY_MISSING", "UNDERFILL", "FOREIGN_MATTER", "PACK_DAMAGE", "OTHER",
] as const;
export type DefectClass = (typeof DEFECT_CLASSES)[number];
export const JOB_TYPES = ["secondOpinion", "capa", "digest"] as const;
export type JobType = (typeof JOB_TYPES)[number];
export const JOB_STATUSES = ["queued", "running", "done", "error"] as const;
export type JobStatus = (typeof JOB_STATUSES)[number];
export const BATCH_STATUSES = ["open", "hold", "released"] as const;
export type BatchStatus = (typeof BATCH_STATUSES)[number];
export const CAPA_STATUSES = ["draft", "approved"] as const;
export type CapaStatus = (typeof CAPA_STATUSES)[number];
export const RECOMMENDATIONS = ["HOLD_PACK", "REINSPECT", "ACCEPT"] as const;
export type Recommendation = (typeof RECOMMENDATIONS)[number];
export const LIKELIHOODS = ["HIGH", "MEDIUM", "LOW"] as const;
export type Likelihood = (typeof LIKELIHOODS)[number];
export const PLATFORMS = ["android", "web"] as const;
export type Platform = (typeof PLATFORMS)[number];

export interface Extracted {
  batchCode: string | null;
  mfgDate: string | null;
  expDate: string | null;
  mrp: string | null;
  fssaiLicence: string | null;
  netQty: string | null;
  vegMark: VegMark;
  seal: Seal;
  legibility: Legibility;
  confidence: number;
}

export interface Check {
  id: string;
  pass: boolean;
  evidence: string;
  severity: CheckSeverity | null;
}

export interface Sku {
  id?: string;
  name: string;
  netQty: string;
  minShelfLifeDays: number;
  requiredFields: string[];
}

export interface ValidationResult {
  checks: Check[];
  verdict: Verdict;
  severity: Severity;
}

/** Firestore timestamps are left opaque here (the data layer converts them). */
export type Timestamp = unknown;

export interface Disagreement {
  field: string;
  deviceValue: string | null;
  yourValue: string | null;
}

export interface SecondOpinion {
  status: JobStatus;
  reason: "LOW_CONFIDENCE" | "CRITICAL" | "SCHEMA_ESCALATE" | "NO_LOCAL_MODEL";
  imageSent: boolean;
  queuedAt: number;
  result?: {
    extracted: Extracted;
    agreesWithDevice: boolean;
    disagreements: Disagreement[];
    recommendation: Recommendation;
    reason: string;
  };
  checks?: Check[];
  verdict?: Verdict;
  severity?: Severity;
  model?: string;
  latencyMs?: number;
  completedAt?: number;
  error?: string;
}

export interface Inspection {
  batchId: string;
  skuId: string;
  line: string;
  shift: string;
  platform: Platform;
  inspectorUid: string;
  extracted: Extracted | null;
  checks: Check[];
  verdict: Verdict;
  severity: Severity;
  confidence: number | null;
  inferenceSource: InferenceSource;
  model: string;
  latencyMs: number;
  tokensEst: number;
  promptVersion: string;
  routingReason: Reason;
  createdOffline: boolean;
  defectClass: DefectClass | null;
  note: string | null;
  secondOpinion: SecondOpinion | null;
  createdAt?: Timestamp;
  clientCreatedAt: number;
}

export interface CloudJob {
  type: JobType;
  refId: string;
  status: JobStatus;
  attempts: number;
  claimedBy: string | null;
  createdBy: string;
  platform: Platform;
  reason: string;
  resultId: string | null;
  error: string | null;
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
  clientCreatedAt: number;
}

/** Mirrors the T4 schema in shared/schemas.json. */
export interface CapaReport {
  problemStatement: string;
  suspectedRootCauses: { cause: string; evidenceInspectionIds: string[]; likelihood: Likelihood }[];
  containment: string[];
  correctiveActions: { action: string; owner: string; dueInDays: number }[];
  preventiveActions: string[];
  holdBatch: boolean;
  rationale: string;
}

export interface Capa {
  batchId: string;
  report: CapaReport;
  status: CapaStatus;
  model: string;
  inferenceSource: "IN_CLOUD";
  latencyMs: number;
  inspectionIds: string[];
  createdBy: string;
  approvedBy: string | null;
  approvedAt: Timestamp | null;
  decision: "hold" | "released" | null;
  createdAt?: Timestamp;
  clientCreatedAt: number;
}

export interface Batch {
  skuId: string;
  line: string;
  shift: string;
  status: BatchStatus;
  passCount: number;
  failCount: number;
  reviewCount: number;
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
  statusChangedBy?: string;
  statusChangedAt?: Timestamp;
}

export interface RoutingEvent {
  task: Task;
  modeRequested: Mode | null;
  inferenceSource: InferenceSource;
  reason: Reason;
  latencyMs: number;
  tokensEst: number;
  model: string;
  online: boolean;
  platform: Platform;
  bytesToCloud: number;
  imageSentToCloud: boolean;
  refId: string | null;
  uid: string;
  createdAt?: Timestamp;
  clientCreatedAt: number;
}

export interface Member {
  role: "inspector" | "supervisor";
  inviteCode: string;
  joinedAt?: Timestamp;
}
