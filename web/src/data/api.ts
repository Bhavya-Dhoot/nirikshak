// The one seam between the console UI and Firebase. UI code imports `api` from `./index` and only
// uses this interface; it never imports firebase/* or src/ai/* directly. Implementations:
//   firebaseApi.ts  - real Firebase (Auth, Firestore, Remote Config, App Check, AI Logic via ai/hybridRouter.ts)
//   mockApi.ts      - in-memory demo data for UI development (VITE_USE_MOCK=1)
import type { RoutingConfig } from "../ai/routingPolicy";
import type {
  Batch, BatchStatus, Capa, CapaReport, CloudJob, DefectClass, InferenceSource, Inspection, Mode, Reason,
  RoutingEvent, Sku, Verdict,
} from "../domain/models";

export type Unsub = () => void;
export type WithId<T> = T & { id: string; hasPendingWrites?: boolean };

export interface Session { uid: string; orgId: string; role: "inspector" | "supervisor"; }

/** Chrome built-in model state, from LanguageModel.availability() plus download progress. */
export interface DeviceModelState {
  availability: "unsupported" | "unavailable" | "downloadable" | "downloading" | "available" | "unknown";
  progress: number | null; // 0..1 while downloading
}

/** Result of any routed AI call. Every field comes from the actual run, never hard-coded. */
export interface RouterRun<T> {
  data: T;
  inferenceSource: InferenceSource; // from response.inferenceSource, mapped to the contract enum
  model: string;                    // cloud model id, or "Chrome built-in" when ON_DEVICE
  latencyMs: number;
  mode: Mode;
  reason: Reason;
  tokensEst: number;
}

export interface RoutingSnapshot {
  config: RoutingConfig;           // effective config (remote values + any demo override)
  remote: RoutingConfig;           // values as fetched from Remote Config (or in-app defaults)
  source: "remote" | "default";    // whether Remote Config has been fetched successfully
  fetchedAt: number | null;        // epoch ms of last successful fetch
  override: Partial<RoutingConfig> | null; // local demo override, clearly labelled in the UI
}

export interface InspectionFilter { batchId?: string; line?: string; skuId?: string; verdict?: Verdict; limit?: number; }

export interface ShiftStats {
  date: string;            // YYYY-MM-DD
  shift: string | null;
  totals: { inspections: number; pass: number; fail: number; review: number; queuedJobs: number };
  byDefectClass: Record<string, number>;
  byFailedCheck: Record<string, number>;
  byLine: Record<string, { inspections: number; fail: number; review: number }>;
  onDeviceShare: number;   // 0..1 of T1 runs
}

export interface EvalRow {
  file: string; skuId: string;
  expectedVerdict: Verdict; expectedFailedCheck: string | null;
  verdict: Verdict | null; failedChecks: string[];
  fieldsCorrect: number; fieldsTotal: number;
  inferenceSource: InferenceSource; model: string; latencyMs: number;
  error: string | null;
}

export interface DrainerState { running: boolean; processed: number; lastError: string | null; }

export interface ConsoleApi {
  // Session and connectivity
  onSession(cb: (s: Session | null, loading: boolean) => void): Unsub;
  join(inviteCode: string): Promise<Session>;
  signOut(): Promise<void>;
  onOnline(cb: (online: boolean) => void): Unsub;

  // Live data (Firestore listeners; cb fires from cache first when offline)
  onBatches(cb: (b: WithId<Batch>[]) => void, onError?: (e: Error) => void): Unsub;
  onBatch(batchId: string, cb: (b: WithId<Batch> | null) => void, onError?: (e: Error) => void): Unsub;
  onInspections(f: InspectionFilter, cb: (i: WithId<Inspection>[]) => void, onError?: (e: Error) => void): Unsub;
  onCapas(batchId: string | null, cb: (c: WithId<Capa>[]) => void, onError?: (e: Error) => void): Unsub;
  onCloudJobs(cb: (j: WithId<CloudJob>[]) => void, onError?: (e: Error) => void): Unsub;
  onRoutingEvents(limit: number, cb: (e: WithId<RoutingEvent>[]) => void, onError?: (e: Error) => void): Unsub;
  getSkus(): Promise<WithId<Sku>[]>;

  // Supervisor actions
  approveCapa(capaId: string, batchId: string, decision: "hold" | "released"): Promise<void>;
  setBatchStatus(batchId: string, status: BatchStatus): Promise<void>;

  // AI tasks (all go through ai/hybridRouter.ts and write a routingEvent)
  generateCapa(batchId: string): Promise<RouterRun<CapaReport> & { capaId: string }>;     // T4
  generateDigest(shift: string | null): Promise<RouterRun<string> & { stats: ShiftStats }>; // T5
  classifyNote(note: string): Promise<RouterRun<DefectClass>>;                           // T2
  explainHindi(inspectionId: string): Promise<RouterRun<string>>;                        // T6
  runEval(opts: { forceCloud: boolean; onProgress: (done: number, total: number) => void }): Promise<EvalRow[]>; // T1 on seed labels

  // Routing policy (Remote Config)
  onRouting(cb: (r: RoutingSnapshot) => void): Unsub;
  refreshConfig(): Promise<void>;
  setDemoOverride(o: Partial<RoutingConfig> | null): void;

  // Chrome on-device model
  onDeviceModel(cb: (s: DeviceModelState) => void): Unsub;
  downloadDeviceModel(): Promise<void>; // must be called from a click handler (user activation)

  // Background CAPA job drainer (claims queued capa jobs while a supervisor is online)
  onDrainer(cb: (s: DrainerState) => void): Unsub;
}
