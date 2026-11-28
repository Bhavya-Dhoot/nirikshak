// The ONLY module that imports firebase/ai. Every model call in the console goes through runTask().
import {
  getAI, getGenerativeModel, GoogleAIBackend, InferenceMode, type AI, type GenerationConfig,
} from "firebase/ai";
import { addDoc, collection, doc, getDocFromCache, serverTimestamp, setDoc } from "firebase/firestore";
import type { DeviceModelState, RouterRun } from "../data/api";
import { getServices } from "../data/firebase";
import type { InferenceSource, Mode, Reason, Task } from "../domain/models";
import { DEVICE_CREATE_OPTIONS, refreshDeviceState, setDownloadProgress, TEXT_CREATE_OPTIONS } from "./deviceModel";
import { bytesSentToCloud, mapInferenceSource, modelLabel } from "./inferenceSource";
import { decide, onSchemaFailure, type RoutingConfig } from "./routingPolicy";
import { cloudSchema, onDeviceSchema, type SchemaTask } from "./schemas";
import { cloudModelFor, estimateTokens, type Parsed } from "./tasks";

export type { DeviceModelState };

export interface RouterCtx {
  cfg: RoutingConfig;
  online: boolean;
  uid: string;
  orgId: string;
  /** Eval mode: no routingEvents and no queued job are written. */
  dryRun?: boolean;
}

export interface ImagePart { base64: string; mimeType: "image/png" | "image/jpeg"; bytes: number; }

export interface QueueJob { id: string; type: "capa" | "digest"; refId: string; }

export interface TaskRequest<T> {
  task: Task;
  prompt: string;
  /** Short variant used for the schema-failure retry. */
  shortPrompt?: string;
  kind: "json" | "enum" | "text";
  parse: (text: string) => Parsed<T>;
  image?: ImagePart;
  forceCloud?: boolean;
  needsCapability?: boolean;
  refId?: string | null;
  /** Cloud job written instead of calling when the decision is QUEUE (offline). */
  queueJob?: QueueJob;
}

/** Thrown when the call was not made because the device is offline; a cloud job may have been written. */
export class QueuedForCloudError extends Error {
  constructor(public readonly jobId: string | null, task: Task) {
    super(jobId
      ? `Offline: ${task} was queued for the cloud (job ${jobId}) and will run when a supervisor is online.`
      : `Offline: ${task} needs the cloud and cannot run now.`);
    this.name = "QueuedForCloudError";
  }
}

/** Thrown when output failed schema parsing after retry and escalation (see onSchemaFailure). */
export class SchemaFailureError extends Error {
  constructor(public readonly action: string, detail: string) {
    super(`Model output did not match the schema (${action}): ${detail}`);
    this.name = "SchemaFailureError";
  }
}

let aiInstance: AI | null = null;
function getAi(): AI {
  return (aiInstance ??= getAI(getServices().app, { backend: new GoogleAIBackend() }));
}

function expectedInputs(withImage: boolean) {
  return withImage ? DEVICE_CREATE_OPTIONS.expectedInputs : DEVICE_CREATE_OPTIONS.expectedInputs.slice(0, 1);
}

function buildModel(mode: Mode, req: TaskRequest<unknown>, cloudModel: string) {
  const schemaTask = req.task as SchemaTask;
  let generationConfig: GenerationConfig | undefined;
  let responseConstraint: object | undefined;
  if (req.kind === "json") {
    generationConfig = {
      responseMimeType: "application/json",
      responseSchema: cloudSchema(schemaTask) as unknown as GenerationConfig["responseSchema"],
    };
    responseConstraint = onDeviceSchema(schemaTask);
  } else if (req.kind === "enum") {
    generationConfig = {
      responseMimeType: "text/x.enum",
      responseSchema: cloudSchema(schemaTask) as unknown as GenerationConfig["responseSchema"],
    };
    responseConstraint = onDeviceSchema(schemaTask);
  }
  return getGenerativeModel(getAi(), {
    mode: mode === "ONLY_IN_CLOUD" ? InferenceMode.ONLY_IN_CLOUD : InferenceMode.PREFER_ON_DEVICE,
    inCloudParams: { model: cloudModel, ...(generationConfig ? { generationConfig } : {}) },
    onDeviceParams: {
      createOptions: { ...DEVICE_CREATE_OPTIONS, expectedInputs: expectedInputs(Boolean(req.image)) } as never,
      ...(responseConstraint ? { promptOptions: { responseConstraint } } : {}),
    },
  });
}

function writeEvent(ctx: RouterCtx, e: {
  task: Task; modeRequested: Mode; inferenceSource: InferenceSource; reason: Reason; latencyMs: number;
  tokensEst: number; model: string; bytesToCloud: number; imageSentToCloud: boolean; refId: string | null;
}) {
  if (ctx.dryRun) return;
  const { db } = getServices();
  // Fire-and-forget: never awaited so an offline write cannot block the UI.
  void addDoc(collection(db, "orgs", ctx.orgId, "routingEvents"), {
    ...e, online: ctx.online, platform: "web", uid: ctx.uid,
    createdAt: serverTimestamp(), clientCreatedAt: Date.now(),
  }).catch((err) => console.warn("routingEvent write failed", err));
}

async function queueCloudJob(ctx: RouterCtx, job: QueueJob): Promise<void> {
  const { db } = getServices();
  const ref = doc(db, "orgs", ctx.orgId, "cloudJobs", job.id);
  try {
    const cached = await getDocFromCache(ref);
    const st = cached.data()?.status;
    if (cached.exists() && (st === "running" || st === "done")) return; // never reset a claimed or finished job
  } catch { /* not in cache */ }
  void setDoc(ref, {
    type: job.type, refId: job.refId, status: "queued", attempts: 0, claimedBy: null, createdBy: ctx.uid,
    platform: "web", reason: "OFFLINE_QUEUED", resultId: null, error: null,
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(), clientCreatedAt: Date.now(),
  }).catch((err) => console.warn("queue job write failed", err));
}

/** Estimate, decide, call, time, parse, retry/escalate on schema failure, and log every call. */
export async function runTask<T>(req: TaskRequest<T>, ctx: RouterCtx): Promise<RouterRun<T>> {
  const tokensEst = estimateTokens(req.prompt, req.image ? 1 : 0);
  const refId = req.refId ?? null;
  const cloudModel = cloudModelFor(req.task, ctx.cfg);
  const d = decide(
    { task: req.task, platform: "web", online: ctx.online, tokensEst, needsCapability: req.needsCapability, forceCloud: req.forceCloud },
    ctx.cfg,
  );

  if (d.mode === "QUEUE") {
    writeEvent(ctx, {
      task: req.task, modeRequested: "QUEUE", inferenceSource: "NONE", reason: d.reason, latencyMs: 0, tokensEst,
      model: "", bytesToCloud: 0, imageSentToCloud: false, refId,
    });
    if (req.queueJob && !ctx.dryRun) await queueCloudJob(ctx, req.queueJob);
    throw new QueuedForCloudError(req.queueJob && !ctx.dryRun ? req.queueJob.id : null, req.task);
  }

  let mode: Mode = d.mode;
  let reason: Reason = d.reason;
  let prompt = req.prompt;
  let attempt = 1;

  for (;;) {
    const t0 = performance.now();
    let text: string;
    let source: InferenceSource;
    try {
      const model = buildModel(mode, req as TaskRequest<unknown>, cloudModel);
      // `type` is required by the Part typings in @firebase/ai 3.1.0 (the SDK adds and strips it itself).
      const parts = req.image
        ? [prompt, { type: "inlineData" as const, inlineData: { data: req.image.base64, mimeType: req.image.mimeType } }]
        : prompt;
      const result = await model.generateContent(parts);
      source = mapInferenceSource(result.response.inferenceSource);
      text = result.response.text();
    } catch (err) {
      writeEvent(ctx, {
        task: req.task, modeRequested: mode, inferenceSource: "NONE", reason, latencyMs: Math.round(performance.now() - t0),
        tokensEst, model: "", bytesToCloud: 0, imageSentToCloud: false, refId,
      });
      throw err;
    }
    const latencyMs = Math.round(performance.now() - t0);
    const modelName = modelLabel(source, cloudModel);
    writeEvent(ctx, {
      task: req.task, modeRequested: mode, inferenceSource: source, reason, latencyMs, tokensEst, model: modelName,
      bytesToCloud: bytesSentToCloud(source, prompt, req.image?.bytes ?? 0),
      imageSentToCloud: source === "IN_CLOUD" && Boolean(req.image), refId,
    });

    const parsed = req.parse(text);
    if (parsed.ok) {
      return { data: parsed.value, inferenceSource: source, model: modelName, latencyMs, mode, reason, tokensEst };
    }

    const f = onSchemaFailure({ attempt, online: ctx.online, alreadyCloud: source === "IN_CLOUD" });
    if (f.action === "RETRY_SHORT") {
      prompt = req.shortPrompt ?? prompt;
    } else if (f.action === "CLOUD") {
      mode = "ONLY_IN_CLOUD";
    } else {
      throw new SchemaFailureError(f.action, parsed.error);
    }
    reason = f.reason;
    attempt = 2;
  }
}

// ---- Chrome on-device model ----

/** Triggers the Chrome model download via the SDK. Call from a click handler (needs user activation). */
export async function downloadDeviceModel(): Promise<void> {
  const model = getGenerativeModel(getAi(), {
    mode: InferenceMode.PREFER_ON_DEVICE,
    onDeviceParams: { createOptions: TEXT_CREATE_OPTIONS as never },
  });
  setDownloadProgress(0);
  try {
    await model.initializeDeviceModel((p) => setDownloadProgress(p));
  } finally {
    await refreshDeviceState();
  }
}
