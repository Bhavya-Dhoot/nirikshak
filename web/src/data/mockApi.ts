// In-memory ConsoleApi for UI development and demos (VITE_USE_MOCK=1). All data is synthetic.
// URL switches (mock only): ?mock=error (listeners fail), ?mock=empty (no data), ?mock=downloadable
// (Chrome model not yet downloaded). The "Demo data" badge toggles simulated offline.
import type {
  ConsoleApi, DeviceModelState, DrainerState, EvalRow, InspectionFilter, RouterRun, RoutingSnapshot, Session,
  ShiftStats, Unsub, WithId,
} from "./api";
import { DEFAULT_CONFIG, decide, type RoutingConfig } from "../ai/routingPolicy";
import { estimateTokens } from "../ai/tokenEstimator";
import { validate } from "../domain/validator";
import { median } from "../domain/ledger";
import type {
  Batch, BatchStatus, Capa, CapaReport, CloudJob, DefectClass, Extracted, Inspection, Reason, RoutingEvent, Sku,
  Verdict, SecondOpinion, InferenceSource,
} from "../domain/models";
import skusSeed from "../../../seed/skus.json";
import batchesSeed from "../../../seed/batches.json";
import labelManifest from "../../../seed/label_manifest.json";

const scenario = (() => {
  try { return new URLSearchParams(globalThis.location?.search ?? "").get("mock") ?? ""; } catch { return ""; }
})();

// ---------- small utilities ----------
function mulberry32(seed: number) {
  let a = seed;
  return () => {
    a |= 0; a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
const rng = mulberry32(20261129);
const rint = (lo: number, hi: number) => Math.floor(lo + rng() * (hi - lo + 1));
const pick = <T,>(xs: readonly T[]): T => xs[Math.floor(rng() * xs.length)]!;
const sleep = (ms: number) => new Promise<void>((r) => setTimeout(r, ms));
const ID_CHARS = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const newId = () => Array.from({ length: 12 }, () => ID_CHARS[Math.floor(rng() * ID_CHARS.length)]).join("");
const isoDay = (ms: number) => {
  const d = new Date(ms);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
};
const MIN = 60_000;
const DAY = 86_400_000;

// ---------- reference data ----------
const org = { id: "demo-plant" };
const skus: WithId<Sku>[] = (skusSeed as (Sku & { id: string })[]).map((s) => ({ ...s }));
const skuById = new Map(skus.map((s) => [s.id, s]));
const SKU_PREFIX: Record<string, string> = { "sku-oat-cookies-200": "OA", "sku-millet-bar-40": "MI", "sku-multigrain-400": "MU" };
const MRP: Record<string, string> = { "sku-oat-cookies-200": "Rs 45.00", "sku-millet-bar-40": "Rs 20.00", "sku-multigrain-400": "Rs 85.00" };
const ANDROID_MODEL = "Gemini Nano";
const WEB_MODEL = "Chrome built-in";

type Scn =
  | "pass" | "expiryMissing" | "sealDamaged" | "netQty" | "fssai" | "vegAbsent" | "expired" | "reviewPoor" | "reviewSeal";

const SCN_DEFECT: Partial<Record<Scn, DefectClass | null>> = {
  expiryMissing: "EXPIRY_MISSING", sealDamaged: "SEAL_LEAK", netQty: "UNDERFILL", fssai: "LABEL_MISPRINT",
  vegAbsent: "LABEL_MISPRINT", expired: null,
};

function truthFor(skuId: string, batchId: string, now: number): Extracted {
  const sku = skuById.get(skuId)!;
  const mfg = isoDay(now - rint(0, 1) * DAY);
  const expMs = now + (sku.minShelfLifeDays + rint(20, 150)) * DAY;
  return {
    batchCode: `${SKU_PREFIX[skuId]}${batchId.slice(-5, -1)}${rint(10, 99)}`,
    mfgDate: mfg,
    expDate: isoDay(expMs),
    mrp: MRP[skuId]!,
    fssaiLicence: "1" + String(rint(0, 99_999_999)).padStart(11, "0") + String(rint(10, 99)),
    netQty: sku.netQty,
    vegMark: "PRESENT",
    seal: "INTACT",
    legibility: "GOOD",
    confidence: 0.9,
  };
}

function applyScenario(e: Extracted, s: Scn, now: number): Extracted {
  const x = { ...e };
  switch (s) {
    case "expiryMissing": x.expDate = null; break;
    case "sealDamaged": x.seal = "DAMAGED"; break;
    case "netQty": x.netQty = x.netQty === "200 g" ? "185 g" : x.netQty === "40 g" ? "36 g" : "360 g"; break;
    case "fssai": x.fssaiLicence = (x.fssaiLicence ?? "").slice(0, 11); break;
    case "vegAbsent": x.vegMark = "ABSENT"; break;
    case "expired": x.expDate = isoDay(now - 3 * DAY); x.mfgDate = isoDay(now - 40 * DAY); break;
    case "reviewPoor": x.legibility = "POOR"; x.mrp = null; break;
    case "reviewSeal": x.seal = "UNCLEAR"; break;
    default: break;
  }
  return x;
}

// ---------- state ----------
let online = (() => { try { return globalThis.navigator?.onLine ?? true; } catch { return true; } })();
let deviceModel: DeviceModelState = { availability: scenario === "downloadable" ? "downloadable" : "available", progress: null };
let drainer: DrainerState = { running: false, processed: 0, lastError: null };
let remote: RoutingConfig = { ...DEFAULT_CONFIG };
let routingSource: "remote" | "default" = "default";
let fetchedAt: number | null = null;
let override: Partial<RoutingConfig> | null = null;
let session: Session | null = (() => {
  try { const s = localStorage.getItem("nirikshak-mock-session"); return s ? (JSON.parse(s) as Session) : null; } catch { return null; }
})();

const batches: WithId<Batch>[] = [];
const inspections: WithId<Inspection>[] = [];
const capas: WithId<Capa>[] = [];
const jobs: WithId<CloudJob>[] = [];
const events: WithId<RoutingEvent>[] = [];
const seededQueued = new Set<string>(); // job ids waiting for the first reconnect
const listeners = new Set<() => void>();
const emit = () => listeners.forEach((l) => l());

const effective = (): RoutingConfig => ({ ...remote, ...(override ?? {}) });

function addEvent(p: Partial<RoutingEvent> & Pick<RoutingEvent, "task" | "inferenceSource" | "reason" | "latencyMs">, at: number) {
  events.push({
    id: newId(), modeRequested: "PREFER_ON_DEVICE", tokensEst: 0, model: "", online: true, platform: "android",
    bytesToCloud: 0, imageSentToCloud: false, refId: null, uid: "uid-inspector-1", clientCreatedAt: at, ...p,
  });
}

function recount(b: WithId<Batch>) {
  const mine = inspections.filter((i) => i.batchId === (b as { id: string }).id);
  b.passCount = mine.filter((i) => i.verdict === "PASS").length;
  b.failCount = mine.filter((i) => i.verdict === "FAIL").length;
  b.reviewCount = mine.filter((i) => i.verdict === "NEEDS_REVIEW").length;
}

function cloudExtracted(device: Extracted, skuId: string, disagree: string[]): Extracted {
  const c = { ...device, confidence: 0.96 };
  const truth = truthFor(skuId, "B-XX-0000A", Date.now());
  for (const f of disagree) {
    if (f === "mrp") c.mrp = MRP[skuId]!;
    else if (f === "batchCode") c.batchCode = (device.batchCode ?? "XX0000").replace(/0/g, "8").replace(/1/g, "7");
    else if (f === "legibility") c.legibility = "GOOD";
    else if (f === "seal") c.seal = "INTACT";
    else if (f === "fssaiLicence") c.fssaiLicence = truth.fssaiLicence;
  }
  return c;
}

function buildSecondOpinion(
  insp: Inspection, reason: SecondOpinion["reason"], status: "done" | "queued", disagree: string[], at: number,
): SecondOpinion {
  const base: SecondOpinion = { status, reason, imageSent: false, queuedAt: at };
  if (status === "queued") return base;
  const sku = skuById.get(insp.skuId)!;
  const ce = cloudExtracted(insp.extracted!, insp.skuId, disagree);
  const v = validate(ce, sku, isoDay(at));
  const dis = disagree.map((f) => ({
    field: f,
    deviceValue: String((insp.extracted as unknown as Record<string, unknown>)[f] ?? "") || null,
    yourValue: String((ce as unknown as Record<string, unknown>)[f] ?? "") || null,
  }));
  return {
    ...base, status: "done",
    result: {
      extracted: ce, agreesWithDevice: dis.length === 0, disagreements: dis,
      recommendation: v.verdict === "FAIL" ? "HOLD_PACK" : v.verdict === "NEEDS_REVIEW" ? "REINSPECT" : "ACCEPT",
      reason: dis.length === 0 ? "Cloud reading matches the on-device reading." : "Cloud read the label differently on the listed fields.",
    },
    checks: v.checks, verdict: v.verdict, severity: v.severity,
    model: effective().cloud_model_name, latencyMs: rint(1700, 3100), completedAt: at + rint(20, 90) * 1000,
  };
}

function makeInspection(
  batch: WithId<Batch>, scn: Scn, at: number,
  o: { conf?: number; offline?: boolean; noModel?: boolean; so?: "done" | "queued"; disagree?: string[]; platform?: "android" | "web" } = {},
): WithId<Inspection> {
  const bid = (batch as { id: string }).id;
  const sku = skuById.get(batch.skuId)!;
  const platform = o.platform ?? "android";
  const conf = o.conf ?? Math.round((0.8 + rng() * 0.17) * 100) / 100;
  const id = newId();
  const mk = (partial: Partial<Inspection>): WithId<Inspection> => ({
    id, batchId: bid, skuId: batch.skuId, line: batch.line, shift: batch.shift, platform, inspectorUid: "uid-inspector-1",
    extracted: null, checks: [], verdict: "NEEDS_REVIEW", severity: "NONE", confidence: null,
    inferenceSource: "ON_DEVICE", model: platform === "web" ? WEB_MODEL : ANDROID_MODEL, latencyMs: rint(700, 1600), tokensEst: rint(380, 620),
    promptVersion: "v1", routingReason: "DEFAULT_LOCAL", createdOffline: !!o.offline, defectClass: null, note: null,
    secondOpinion: null, clientCreatedAt: at, ...partial,
  });
  if (o.noModel) {
    return mk({ inferenceSource: "NONE", model: "", latencyMs: 0, routingReason: "NO_LOCAL_MODEL", createdOffline: true,
      secondOpinion: { status: "queued", reason: "NO_LOCAL_MODEL", imageSent: false, queuedAt: at } });
  }
  const extracted = { ...applyScenario(truthFor(batch.skuId, bid, at), scn, at), confidence: conf };
  const v = validate(extracted, sku, isoDay(at));
  const insp = mk({
    extracted, checks: v.checks, verdict: v.verdict, severity: v.severity, confidence: conf,
    defectClass: v.verdict === "FAIL" ? (SCN_DEFECT[scn] ?? null) : null,
    note: v.verdict === "FAIL" && scn === "sealDamaged" ? "Seal torn at left edge, product visible" : null,
  });
  const reason: SecondOpinion["reason"] | null = conf < effective().ondevice_conf_threshold ? "LOW_CONFIDENCE"
    : v.severity === "CRITICAL" && effective().critical_always_cloud ? "CRITICAL" : null;
  if (reason) insp.secondOpinion = buildSecondOpinion(insp, reason, o.so ?? "done", o.disagree ?? [], at);
  return insp;
}

function addJobFor(insp: WithId<Inspection>, at: number) {
  if (!insp.secondOpinion) return;
  const st = insp.secondOpinion.status;
  jobs.push({
    id: `so_${insp.id}`, type: "secondOpinion", refId: insp.id, status: st, attempts: st === "done" ? 1 : 0, claimedBy: null,
    createdBy: "uid-inspector-1", platform: "android", reason: insp.secondOpinion.reason, resultId: null, error: null, clientCreatedAt: at,
  });
  if (st === "queued") seededQueued.add(`so_${insp.id}`);
}

function logInspectionEvents(insp: WithId<Inspection>, at: number) {
  addEvent({
    task: "T1", inferenceSource: insp.inferenceSource, reason: insp.routingReason, latencyMs: insp.latencyMs,
    tokensEst: insp.tokensEst, model: insp.model, refId: insp.id, online: !insp.createdOffline,
    modeRequested: insp.inferenceSource === "NONE" ? "QUEUE" : "PREFER_ON_DEVICE",
  }, at);
  const so = insp.secondOpinion;
  if (!so) return;
  if (so.status === "done") {
    addEvent({
      task: "T3", modeRequested: "ONLY_IN_CLOUD", inferenceSource: "IN_CLOUD", reason: so.reason === "NO_LOCAL_MODEL" ? "NO_LOCAL_MODEL" : so.reason,
      latencyMs: so.latencyMs ?? 2200, tokensEst: 520, model: so.model ?? "", bytesToCloud: rint(1800, 3200), refId: insp.id,
    }, so.completedAt ?? at);
  } else {
    addEvent({ task: "T3", modeRequested: "QUEUE", inferenceSource: "NONE", reason: "OFFLINE_QUEUED", latencyMs: 0, online: false, refId: insp.id }, at);
  }
}

// ---------- seed ----------
function seed() {
  const now = Date.now();
  for (const b of batchesSeed.batches) {
    batches.push({ id: b.id, skuId: b.skuId, line: b.line, shift: b.shift, status: "open", passCount: 0, failCount: 0, reviewCount: 0 } as WithId<Batch>);
  }
  if (scenario === "empty") return;
  const N = 42;
  const plan: Record<number, { s: Scn; conf?: number; disagree?: string[]; so?: "queued" }> = {
    3: { s: "expiryMissing" }, 6: { s: "expiryMissing" }, 12: { s: "sealDamaged" }, 21: { s: "netQty" },
    8: { s: "sealDamaged" }, 17: { s: "fssai", conf: 0.63, disagree: ["batchCode"] }, 10: { s: "vegAbsent" },
    4: { s: "reviewPoor", conf: 0.58, disagree: ["mrp", "legibility"] }, 13: { s: "reviewSeal", conf: 0.66, disagree: ["seal"] },
    25: { s: "reviewPoor", conf: 0.71, disagree: ["mrp", "legibility"] }, 29: { s: "reviewPoor", conf: 0.69 },
    33: { s: "expired", so: "queued" }, 36: { s: "sealDamaged", so: "queued" },
  };
  for (let i = 0; i < N; i++) {
    const b = batches[i % 3]!;
    const at = now - (N - i) * 7.5 * MIN + rint(-90, 90) * 1000;
    const p = plan[i];
    const offline = i >= 22 && i <= 27;
    const insp = i === 40
      ? makeInspection(b, "pass", at, { noModel: true })
      : makeInspection(b, p?.s ?? "pass", at, { conf: p?.conf, disagree: p?.disagree, so: p?.so, offline, platform: i % 11 === 5 ? "web" : "android" });
    // Offline-window second opinions waited for the reconnect: move completion to after it.
    if (offline && insp.secondOpinion?.status === "done") insp.secondOpinion.completedAt = now - 15 * 7.5 * MIN;
    inspections.push(insp);
    addJobFor(insp, at);
    logInspectionEvents(insp, at);
  }
  // One web-run inspection that went to the cloud because the on-device model was busy.
  addEvent({ task: "T1", inferenceSource: "IN_CLOUD", reason: "BUSY_FALLBACK", latencyMs: 2300, tokensEst: 540, model: effective().cloud_lite_model_name, bytesToCloud: 2100, platform: "web" }, now - 50 * MIN);
  addEvent({ task: "T1", inferenceSource: "ON_DEVICE", reason: "SCHEMA_RETRY", latencyMs: 1900, tokensEst: 380, model: ANDROID_MODEL }, now - 95 * MIN);
  addEvent({ task: "T2", inferenceSource: "ON_DEVICE", reason: "DEFAULT_LOCAL", latencyMs: 420, tokensEst: 60, model: ANDROID_MODEL }, now - 70 * MIN);
  addEvent({ task: "T6", modeRequested: "ONLY_IN_CLOUD", inferenceSource: "IN_CLOUD", reason: "POLICY", latencyMs: 2700, tokensEst: 340, model: effective().cloud_model_name, bytesToCloud: 1400 }, now - 40 * MIN);
  addEvent({ task: "T3", modeRequested: "ONLY_IN_CLOUD", inferenceSource: "IN_CLOUD", reason: "QUOTA_FALLBACK", latencyMs: 3300, tokensEst: 500, model: effective().cloud_model_name, bytesToCloud: 2600 }, now - 130 * MIN);
  // Offline periods (NET records are connectivity, not AI calls).
  addEvent({ task: "NET", inferenceSource: "NONE", reason: "OFFLINE_PERIOD", latencyMs: 14 * MIN, online: true }, now - 15 * 7.5 * MIN);
  addEvent({ task: "NET", inferenceSource: "NONE", reason: "OFFLINE_PERIOD", latencyMs: 6.5 * MIN, online: true }, now - 4.2 * 60 * MIN);
  for (const b of batches) recount(b);

  // A draft CAPA on the batch with the most failures, plus its finished job and an earlier digest job.
  const oc = batches[0]!;
  const fails = inspections.filter((i) => i.batchId === (oc as { id: string }).id && i.verdict === "FAIL");
  const capaId = newId();
  capas.push({
    id: capaId, batchId: (oc as { id: string }).id, report: capaReportFor((oc as { id: string }).id, fails), status: "draft",
    model: effective().cloud_model_name, inferenceSource: "IN_CLOUD", latencyMs: 3150, inspectionIds: fails.map((f) => f.id),
    createdBy: "uid-web-1", approvedBy: null, approvedAt: null, decision: null, clientCreatedAt: now - 11 * MIN,
  });
  jobs.push({ id: `capa_${(oc as { id: string }).id}`, type: "capa", refId: (oc as { id: string }).id, status: "done", attempts: 1, claimedBy: "uid-web-1",
    createdBy: "uid-inspector-1", platform: "android", reason: "capa_trigger_fail_count", resultId: capaId, error: null, clientCreatedAt: now - 12 * MIN });
  addEvent({ task: "T4", modeRequested: "ONLY_IN_CLOUD", inferenceSource: "IN_CLOUD", reason: "POLICY", latencyMs: 3150, tokensEst: 1450, model: effective().cloud_model_name, bytesToCloud: 6100, platform: "web", refId: (oc as { id: string }).id }, now - 11 * MIN);
  jobs.push({ id: `digest_${isoDay(now - DAY).replace(/-/g, "")}_A`, type: "digest", refId: "A", status: "error", attempts: 1, claimedBy: null,
    createdBy: "uid-web-1", platform: "web", reason: "shift_close", resultId: null, error: "Network error while calling the cloud model", clientCreatedAt: now - DAY });
  events.sort((a, b) => a.clientCreatedAt - b.clientCreatedAt);
}

const CHECK_PHRASE: Record<string, string> = {
  exp_present: "expiry date missing or unreadable", seal_intact: "damaged seal", net_qty_match: "net quantity below the declared value",
  fssai_format: "malformed FSSAI licence number", veg_mark: "veg mark absent", not_expired: "expired pack", shelf_life: "short remaining shelf life",
  batch_present: "batch code missing", mrp_present: "MRP missing",
};

function capaReportFor(batchId: string, fails: WithId<Inspection>[]): CapaReport {
  const counts: Record<string, string[]> = {};
  for (const f of fails) for (const c of f.checks) if (!c.pass && c.severity !== "REVIEW") (counts[c.id] ??= []).push(f.id);
  const top = Object.entries(counts).sort((a, b) => b[1].length - a[1].length);
  const [first, second] = top;
  const phrase = (id: string) => CHECK_PHRASE[id] ?? id.replace(/_/g, " ");
  const ids = (xs?: [string, string[]]) => (xs ? Array.from(new Set(xs[1])) : fails.slice(0, 1).map((f) => f.id));
  return {
    problemStatement: `${fails.length} packs failed inspection on batch ${batchId}. The most frequent failure was ${first ? phrase(first[0]) : "a label check"} (${first?.[1].length ?? 0} packs)${second ? `, followed by ${phrase(second[0])} (${second[1].length})` : ""}. Failures are spread over the last shift, which points at a process drift rather than a single bad pack.`,
    suspectedRootCauses: [
      { cause: "Date coder ink or nozzle starved, so the expiry print drops out intermittently", evidenceInspectionIds: ids(first), likelihood: "HIGH" },
      { cause: "Film tension on the sealing jaw drifting after the roll change, leaving weak or torn seals", evidenceInspectionIds: ids(second ?? first), likelihood: "MEDIUM" },
      { cause: "Hopper dosing set-point not rechecked after the SKU changeover", evidenceInspectionIds: fails.slice(-1).map((f) => f.id), likelihood: "LOW" },
    ],
    containment: [
      `Hold batch ${batchId} and tag all unpacked cartons from the last two hours.`,
      "Re-inspect every pack from the same pallet before release.",
      "Stop the line for a coder and sealing-jaw check before the next run.",
    ],
    correctiveActions: [
      { action: "Clean and re-prime the date coder, then print 20 test packs", owner: "Line 1 maintenance", dueInDays: 1 },
      { action: "Reset sealing-jaw temperature and film tension to the SOP values", owner: "Line 1 supervisor", dueInDays: 1 },
      { action: "Weigh a 10-pack sample every 30 minutes until three clean samples", owner: "QA lead", dueInDays: 2 },
    ],
    preventiveActions: [
      "Add a coder print check to the start-of-shift checklist.",
      "Record film roll changes against the batch so seal drift can be traced.",
    ],
    holdBatch: fails.length >= 3,
    rationale: `${fails.length} failures with at least two critical findings exceed the trigger count. Holding the batch limits exposure until the line is re-verified; the evidence links point to the specific packs.`,
  };
}

// ---------- background simulation ----------
function weightedScenario(): Scn {
  const r = rng();
  if (r < 0.72) return "pass";
  return pick<Scn>(["expiryMissing", "sealDamaged", "netQty", "fssai", "vegAbsent", "reviewPoor", "reviewSeal"]);
}

function arrival() {
  if (scenario === "empty" || scenario === "error") return;
  const b = pick(batches);
  const at = Date.now();
  const s = weightedScenario();
  const insp = makeInspection(b, s, at, {
    offline: !online, so: "queued", conf: s === "reviewPoor" || s === "reviewSeal" ? 0.6 : undefined, platform: rng() < 0.15 ? "web" : "android",
  });
  inspections.unshift(insp);
  addJobFor(insp, at);
  if (insp.secondOpinion) insp.secondOpinion.status = "queued";
  seededQueued.delete(`so_${insp.id}`); // live jobs drain on their own
  logInspectionEvents(insp, at);
  recount(b);
  emit();
}

function drainQueue() {
  if (!online) return;
  const todo = jobs.filter((j) => j.type === "secondOpinion" && j.status === "queued" && !seededQueued.has(j.id));
  if (todo.length === 0) return;
  drainer = { ...drainer, running: true }; emit();
  for (const j of todo) {
    const insp = inspections.find((i) => i.id === j.refId);
    if (!insp || !insp.secondOpinion) continue;
    const at = Date.now();
    const disagree = insp.verdict === "NEEDS_REVIEW" && insp.extracted ? ["mrp", "legibility"].filter((f) => f === "legibility" ? insp.extracted!.legibility === "POOR" : insp.extracted!.mrp === null) : [];
    if (insp.inferenceSource === "NONE" || !insp.extracted) {
      const b = batches.find((x) => (x as { id: string }).id === insp.batchId)!;
      const cloud = makeInspection(b, "pass", at, { conf: 0.96 });
      insp.extracted = cloud.extracted; insp.checks = []; insp.secondOpinion = {
        status: "done", reason: "NO_LOCAL_MODEL", imageSent: true, queuedAt: insp.secondOpinion.queuedAt, completedAt: at, model: effective().cloud_model_name,
        latencyMs: 2900, checks: cloud.checks, verdict: cloud.verdict, severity: cloud.severity,
        result: { extracted: cloud.extracted!, agreesWithDevice: false, disagreements: [], recommendation: "ACCEPT", reason: "Deferred cloud read: no on-device model was available offline." },
      };
      addEvent({ task: "T1", modeRequested: "ONLY_IN_CLOUD", inferenceSource: "IN_CLOUD", reason: "NO_LOCAL_MODEL", latencyMs: 2900, tokensEst: 640, model: effective().cloud_model_name, bytesToCloud: 184_000, imageSentToCloud: true, refId: insp.id }, at);
    } else {
      insp.secondOpinion = buildSecondOpinion(insp, insp.secondOpinion.reason, "done", disagree, at);
      addEvent({ task: "T3", modeRequested: "ONLY_IN_CLOUD", inferenceSource: "IN_CLOUD", reason: insp.secondOpinion.reason, latencyMs: insp.secondOpinion.latencyMs ?? 2200, tokensEst: 520, model: insp.secondOpinion.model ?? "", bytesToCloud: rint(1800, 3200), refId: insp.id }, at);
    }
    j.status = "done"; j.attempts += 1;
    drainer = { ...drainer, processed: drainer.processed + 1 };
  }
  drainer = { ...drainer, running: false };
  emit();
}

let started = false;
function start() {
  if (started) return;
  started = true;
  seed();
  if (scenario !== "empty" && scenario !== "error") {
    setInterval(arrival, 8000);
    setInterval(drainQueue, 4000);
  }
}

// ---------- subscription helper ----------
function listen<T>(get: () => T, cb: (v: T) => void, onError?: (e: Error) => void): Unsub {
  start();
  if (scenario === "error") {
    const t = setTimeout(() => onError?.(new Error("Mock error: the Firestore listener failed (permission-denied).")), 400);
    return () => clearTimeout(t);
  }
  let alive = true;
  const fire = () => { if (alive) cb(get()); };
  const t = setTimeout(fire, 350);
  listeners.add(fire);
  return () => { alive = false; clearTimeout(t); listeners.delete(fire); };
}

function bus<T>(get: () => T, cb: (v: T) => void): Unsub {
  let alive = true;
  const fire = () => { if (alive) cb(get()); };
  setTimeout(fire, 0);
  listeners.add(fire);
  return () => { alive = false; listeners.delete(fire); };
}

const sorted = (xs: WithId<Inspection>[]) => [...xs].sort((a, b) => b.clientCreatedAt - a.clientCreatedAt);

function run<T>(data: T, source: InferenceSource, latencyMs: number, reason: Reason, tokensEst: number): RouterRun<T> {
  const cfg = effective();
  return {
    data, inferenceSource: source, latencyMs, reason, tokensEst, mode: source === "ON_DEVICE" ? "PREFER_ON_DEVICE" : "ONLY_IN_CLOUD",
    model: source === "ON_DEVICE" ? WEB_MODEL : cfg.cloud_model_name,
  };
}

function shiftStats(shift: string | null): ShiftStats {
  const day = isoDay(Date.now());
  const rows = inspections.filter((i) => i.clientCreatedAt > Date.now() - DAY && (!shift || i.shift === shift));
  const byLine: ShiftStats["byLine"] = {};
  const byDefectClass: Record<string, number> = {};
  const byFailedCheck: Record<string, number> = {};
  for (const i of rows) {
    const l = (byLine[i.line] ??= { inspections: 0, fail: 0, review: 0 });
    l.inspections++;
    if (i.verdict === "FAIL") { l.fail++; const k = i.defectClass ?? "UNCLASSIFIED"; byDefectClass[k] = (byDefectClass[k] ?? 0) + 1; }
    if (i.verdict === "NEEDS_REVIEW") l.review++;
    for (const c of i.checks) if (!c.pass) byFailedCheck[c.id] = (byFailedCheck[c.id] ?? 0) + 1;
  }
  const t1 = rows.filter((i) => i.inferenceSource !== "NONE");
  return {
    date: day, shift,
    totals: {
      inspections: rows.length, pass: rows.filter((i) => i.verdict === "PASS").length, fail: rows.filter((i) => i.verdict === "FAIL").length,
      review: rows.filter((i) => i.verdict === "NEEDS_REVIEW").length, queuedJobs: jobs.filter((j) => j.status === "queued").length,
    },
    byDefectClass, byFailedCheck, byLine,
    onDeviceShare: t1.length ? t1.filter((i) => i.inferenceSource === "ON_DEVICE").length / t1.length : 0,
  };
}

function digestText(s: ShiftStats): string {
  const pct = s.totals.inspections ? Math.round((s.totals.pass / s.totals.inspections) * 100) : 0;
  const worst = Object.entries(s.byLine).sort((a, b) => b[1].fail - a[1].fail)[0];
  const topCheck = Object.entries(s.byFailedCheck).sort((a, b) => b[1] - a[1])[0];
  return [
    `Shift ${s.shift ?? "all"}, ${s.date}: ${s.totals.inspections} packs inspected, ${pct}% passed, ${s.totals.fail} failed and ${s.totals.review} need review.`,
    worst ? `${worst[0]} carried most of the failures (${worst[1].fail} of ${worst[1].inspections} packs).` : "No failures by line.",
    topCheck ? `The most common failed check was ${topCheck[0].replace(/_/g, " ")} (${topCheck[1]} packs).` : "No failed checks recorded.",
    `${Math.round(s.onDeviceShare * 100)}% of label reads ran on the device. ${s.totals.queuedJobs} cloud job(s) are still waiting for a connection.`,
    "Suggested follow-up: confirm the date coder on Line 1 before the next shift and review the queued second opinions.",
  ].join("\n\n");
}

// ---------- the API ----------
export const mockControls = {
  isOnline: () => online,
  setOnline(v: boolean) {
    const was = online;
    online = v;
    if (v && !was) {
      const at = Date.now();
      addEvent({ task: "NET", inferenceSource: "NONE", reason: "OFFLINE_PERIOD", latencyMs: 3 * MIN, online: true }, at);
      seededQueued.clear();
    }
    onlineCbs.forEach((c) => c(online));
    emit();
  },
};
const onlineCbs = new Set<(o: boolean) => void>();
const modelCbs = new Set<(s: DeviceModelState) => void>();
const drainerCbs = new Set<(s: DrainerState) => void>();
const routingCbs = new Set<() => void>();

const snapshot = (): RoutingSnapshot => ({ config: effective(), remote: { ...remote }, source: routingSource, fetchedAt, override: override ? { ...override } : null });
const sessionCbs = new Set<(s: Session | null, loading: boolean) => void>();

export const mockApi: ConsoleApi = {
  onSession(cb) {
    cb(null, true);
    const t = setTimeout(() => cb(session, false), 250);
    sessionCbs.add(cb);
    return () => { clearTimeout(t); sessionCbs.delete(cb); };
  },
  async join(code) {
    await sleep(500);
    const c = code.trim().toUpperCase();
    if (c !== "DEMO-SUPERVISOR" && c !== "DEMO-PLANT") throw new Error("That invite code was not recognised. Use DEMO-SUPERVISOR.");
    session = { uid: "uid-web-1", orgId: org.id, role: c === "DEMO-SUPERVISOR" ? "supervisor" : "inspector" };
    try { localStorage.setItem("nirikshak-mock-session", JSON.stringify(session)); } catch { /* storage may be blocked */ }
    sessionCbs.forEach((cb) => cb(session, false));
    return session;
  },
  async signOut() {
    session = null;
    try { localStorage.removeItem("nirikshak-mock-session"); } catch { /* ignore */ }
    sessionCbs.forEach((cb) => cb(null, false));
  },
  onOnline(cb) { onlineCbs.add(cb); cb(online); return () => { onlineCbs.delete(cb); }; },

  onBatches: (cb, onError) => listen(() => batches.map((b) => ({ ...b })), cb, onError),
  onBatch: (id, cb, onError) => listen(() => { const b = batches.find((x) => (x as { id: string }).id === id); return b ? { ...b } : null; }, cb, onError),
  onInspections(f: InspectionFilter, cb, onError) {
    return listen(() => sorted(inspections)
      .filter((i) => (!f.batchId || i.batchId === f.batchId) && (!f.line || i.line === f.line) && (!f.skuId || i.skuId === f.skuId) && (!f.verdict || i.verdict === f.verdict))
      .slice(0, f.limit ?? 500).map((i) => ({ ...i })), cb, onError);
  },
  onCapas: (batchId, cb, onError) => listen(() => capas.filter((c) => !batchId || c.batchId === batchId).map((c) => ({ ...c })).sort((a, b) => b.clientCreatedAt - a.clientCreatedAt), cb, onError),
  onCloudJobs: (cb, onError) => listen(() => jobs.map((j) => ({ ...j })), cb, onError),
  onRoutingEvents: (limit, cb, onError) => listen(() => [...events].sort((a, b) => b.clientCreatedAt - a.clientCreatedAt).slice(0, limit).map((e) => ({ ...e })), cb, onError),
  async getSkus() { await sleep(150); return skus.map((s) => ({ ...s })); },

  async approveCapa(capaId, batchId, decision) {
    await sleep(500);
    if (session?.role !== "supervisor") throw new Error("Only supervisors can approve a CAPA.");
    const c = capas.find((x) => x.id === capaId);
    const b = batches.find((x) => (x as { id: string }).id === batchId);
    if (!c || !b) throw new Error("CAPA or batch not found.");
    c.status = "approved"; c.approvedBy = session.uid; c.approvedAt = Date.now(); c.decision = decision;
    b.status = decision; b.statusChangedBy = session.uid; b.statusChangedAt = Date.now();
    emit();
  },
  async setBatchStatus(batchId, status: BatchStatus) {
    await sleep(350);
    const b = batches.find((x) => (x as { id: string }).id === batchId);
    if (!b) throw new Error("Batch not found.");
    b.status = status; b.statusChangedBy = session?.uid; b.statusChangedAt = Date.now();
    emit();
  },

  async generateCapa(batchId) {
    start();
    const cfg = effective();
    if (!online) {
      const id = `capa_${batchId}`;
      if (!jobs.some((j) => j.id === id)) jobs.push({ id, type: "capa", refId: batchId, status: "queued", attempts: 0, claimedBy: null, createdBy: session?.uid ?? "uid-web-1", platform: "web", reason: "manual", resultId: null, error: null, clientCreatedAt: Date.now() });
      addEvent({ task: "T4", modeRequested: "QUEUE", inferenceSource: "NONE", reason: "OFFLINE_QUEUED", latencyMs: 0, online: false, platform: "web", refId: batchId }, Date.now());
      emit();
      throw new Error("Offline. The CAPA needs the cloud, so it was queued and will run when you are back online.");
    }
    const fails = inspections.filter((i) => i.batchId === batchId && i.verdict === "FAIL");
    if (fails.length === 0) throw new Error("This batch has no failed inspections yet, so there is nothing to analyse.");
    const latency = rint(1900, 3100);
    await sleep(latency);
    const report = capaReportFor(batchId, fails);
    const id = newId();
    const prompt = JSON.stringify(fails.map((f) => ({ id: f.id, checks: f.checks.filter((c) => !c.pass) })));
    const tokensEst = estimateTokens(prompt);
    capas.push({ id, batchId, report, status: "draft", model: cfg.cloud_model_name, inferenceSource: "IN_CLOUD", latencyMs: latency, inspectionIds: fails.map((f) => f.id), createdBy: session?.uid ?? "uid-web-1", approvedBy: null, approvedAt: null, decision: null, clientCreatedAt: Date.now() });
    addEvent({ task: "T4", modeRequested: "ONLY_IN_CLOUD", inferenceSource: "IN_CLOUD", reason: "POLICY", latencyMs: latency, tokensEst, model: cfg.cloud_model_name, bytesToCloud: prompt.length, platform: "web", refId: batchId }, Date.now());
    emit();
    return { ...run(report, "IN_CLOUD", latency, "POLICY", tokensEst), capaId: id };
  },

  async generateDigest(shift) {
    start();
    const cfg = effective();
    const stats = shiftStats(shift);
    const rows = inspections.filter((i) => i.clientCreatedAt > Date.now() - DAY && (!shift || i.shift === shift));
    const prompt = JSON.stringify(rows.map((i) => ({ id: i.id, line: i.line, v: i.verdict, sev: i.severity, x: i.extracted, checks: i.checks.map((c) => `${c.id}:${c.evidence}`) })));
    const tokensEst = estimateTokens(prompt);
    const d = decide({ task: "T5", platform: "web", online, tokensEst }, cfg);
    const modelReady = deviceModel.availability === "available";
    let source: InferenceSource = d.mode === "PREFER_ON_DEVICE" ? "ON_DEVICE" : "IN_CLOUD";
    let reason: Reason = d.reason;
    if (source === "ON_DEVICE" && !modelReady) { source = "IN_CLOUD"; reason = "NO_LOCAL_MODEL"; }
    if (d.mode === "QUEUE") {
      addEvent({ task: "T5", modeRequested: "QUEUE", inferenceSource: "NONE", reason: "OFFLINE_QUEUED", latencyMs: 0, online: false, platform: "web", tokensEst }, Date.now());
      emit();
      throw new Error("Offline. The digest is too large for the on-device model, so it was queued for the cloud.");
    }
    const latency = source === "ON_DEVICE" ? rint(2100, 3400) : rint(1600, 2900);
    await sleep(latency);
    addEvent({
      task: "T5", modeRequested: d.mode, inferenceSource: source, reason, latencyMs: latency, tokensEst, model: source === "ON_DEVICE" ? WEB_MODEL : cfg.cloud_model_name,
      bytesToCloud: source === "IN_CLOUD" ? prompt.length : 0, platform: "web", online,
    }, Date.now());
    emit();
    return { ...run(digestText(stats), source, latency, reason, tokensEst), mode: d.mode, stats };
  },

  async classifyNote(note) {
    const n = note.toLowerCase();
    const c: DefectClass = /seal|leak/.test(n) ? "SEAL_LEAK" : /label|print/.test(n) ? "LABEL_MISPRINT" : /expiry|date/.test(n) ? "EXPIRY_MISSING" : /fill|weight/.test(n) ? "UNDERFILL" : /hair|insect|foreign/.test(n) ? "FOREIGN_MATTER" : /dent|torn|damage/.test(n) ? "PACK_DAMAGE" : "OTHER";
    const l = rint(300, 600);
    await sleep(l);
    return run(c, "ON_DEVICE", l, "DEFAULT_LOCAL", estimateTokens(note));
  },
  async explainHindi(id) {
    const l = rint(1800, 2800);
    await sleep(l);
    return run(`निरीक्षण ${id}: इस पैक को रोका गया है क्योंकि लेबल पर समाप्ति तिथि पढ़ी नहीं जा सकी। कृपया पैक अलग रखें और सुपरवाइज़र को बताएं।`, "IN_CLOUD", l, "POLICY", 340);
  },

  async runEval({ forceCloud, onProgress }) {
    const cfg = effective();
    const useLocal = !forceCloud && deviceModel.availability === "available";
    const total = labelManifest.length;
    const out: EvalRow[] = [];
    const r = mulberry32(forceCloud ? 7 : 11);
    for (let i = 0; i < total; i++) {
      const m = labelManifest[i]!;
      await sleep(useLocal ? 90 : 160);
      const slip = r() < (useLocal ? 0.2 : 0.07);
      const verdictWrong = r() < (useLocal ? 0.07 : 0.03);
      const expected = m.expectedVerdict as Verdict;
      const verdict: Verdict = verdictWrong ? (expected === "PASS" ? "NEEDS_REVIEW" : "PASS") : expected;
      out.push({
        file: m.file, skuId: m.skuId, expectedVerdict: expected, expectedFailedCheck: m.expectedFailedCheck,
        verdict, failedChecks: verdict === "FAIL" && m.expectedFailedCheck ? [m.expectedFailedCheck] : verdict === "NEEDS_REVIEW" ? ["legible"] : [],
        fieldsCorrect: slip ? 8 - rint(1, 2) : 8, fieldsTotal: 8,
        inferenceSource: useLocal ? "ON_DEVICE" : "IN_CLOUD", model: useLocal ? WEB_MODEL : cfg.cloud_lite_model_name,
        latencyMs: useLocal ? Math.round(900 + r() * 900 + (r() < 0.1 ? 1200 : 0)) : Math.round(1700 + r() * 1400 + (r() < 0.1 ? 1500 : 0)), error: null,
      });
      onProgress(i + 1, total);
    }
    addEvent({ task: "T1", inferenceSource: useLocal ? "ON_DEVICE" : "IN_CLOUD", reason: forceCloud ? "FORCED_CLOUD" : "DEFAULT_LOCAL", latencyMs: median(out.map((x) => x.latencyMs)) ?? 0, platform: "web", model: out[0]?.model ?? "" }, Date.now());
    emit();
    return out;
  },

  onRouting(cb) { const h = () => cb(snapshot()); routingCbs.add(h); setTimeout(h, 200); return () => { routingCbs.delete(h); }; },
  async refreshConfig() {
    await sleep(700);
    remote = { ...DEFAULT_CONFIG }; routingSource = "remote"; fetchedAt = Date.now();
    routingCbs.forEach((h) => h());
  },
  setDemoOverride(o) { override = o && Object.keys(o).length ? { ...o } : null; routingCbs.forEach((h) => h()); emit(); },

  onDeviceModel(cb) { modelCbs.add(cb); cb(deviceModel); return () => { modelCbs.delete(cb); }; },
  async downloadDeviceModel() {
    if (deviceModel.availability === "available") return;
    for (let p = 0; p <= 1.001; p += 0.1) {
      deviceModel = { availability: "downloading", progress: Math.min(p, 1) };
      modelCbs.forEach((c) => c(deviceModel));
      await sleep(350);
    }
    deviceModel = { availability: "available", progress: null };
    modelCbs.forEach((c) => c(deviceModel));
  },

  onDrainer(cb) {
    const h = (s: DrainerState) => cb(s);
    drainerCbs.add(h);
    const unbus = bus(() => drainer, cb);
    return () => { drainerCbs.delete(h); unbus(); };
  },
};

