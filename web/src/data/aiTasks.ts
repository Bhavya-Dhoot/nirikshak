import {
  collection, doc, getDoc, getDocs, limit, orderBy, query, serverTimestamp, where, writeBatch,
} from "firebase/firestore";
import { runTask, type RouterCtx } from "../ai/hybridRouter";
import {
  parseT4, parseText, summariseInspections, t2Prompt, t4Prompt, t5Prompt, t6Prompt, MAX_CAPA_INSPECTIONS,
} from "../ai/tasks";
import { buildShiftStats, localDate, startOfLocalDay } from "../domain/stats";
import { parseT2 } from "../domain/parse";
import type { Batch, CapaReport, DefectClass, Inspection, Sku } from "../domain/models";
import type { RouterRun, ShiftStats } from "./api";
import { getServices } from "./firebase";
import { effectiveConfig } from "./remoteConfig";
import { isOnline, requireSession } from "./session";

export function routerCtx(): RouterCtx {
  const s = requireSession();
  return { cfg: effectiveConfig(), online: isOnline(), uid: s.uid, orgId: s.orgId };
}

const org = (orgId: string, name: string) => collection(getServices().db, "orgs", orgId, name);

export async function classifyNote(note: string): Promise<RouterRun<DefectClass>> {
  const clean = note.trim();
  if (!clean) throw new Error("Enter a defect note to classify.");
  return runTask<DefectClass>({
    task: "T2", prompt: t2Prompt(clean), kind: "enum",
    parse: (t) => ({ ok: true, value: parseT2(t) }),
  }, routerCtx());
}

/** T4 core, shared by the manual button and the job drainer. Writes the capa and marks the job done in one batch. */
export async function generateCapaCore(batchId: string): Promise<RouterRun<CapaReport> & { capaId: string }> {
  const ctx = routerCtx();
  const { db } = getServices();
  const batchSnap = await getDoc(doc(db, "orgs", ctx.orgId, "batches", batchId));
  if (!batchSnap.exists()) throw new Error(`Batch ${batchId} not found.`);
  const b = batchSnap.data() as Batch;

  const insSnap = await getDocs(query(
    org(ctx.orgId, "inspections"), where("batchId", "==", batchId), orderBy("clientCreatedAt", "desc"), limit(MAX_CAPA_INSPECTIONS),
  ));
  const inspections = insSnap.docs.map((d) => ({ ...(d.data() as Inspection), id: d.id }));
  if (inspections.length === 0) throw new Error("This batch has no inspections to analyse.");
  const summaries = summariseInspections(inspections);

  const batchJson = {
    id: batchId, skuId: b.skuId, line: b.line, shift: b.shift, status: b.status,
    passCount: b.passCount, failCount: b.failCount, reviewCount: b.reviewCount,
  };
  const jobId = `capa_${batchId}`;
  const run = await runTask<CapaReport>({
    task: "T4", prompt: t4Prompt(batchJson, summaries), kind: "json", parse: parseT4, refId: batchId,
    queueJob: { id: jobId, type: "capa", refId: batchId },
  }, ctx);

  const capaRef = doc(org(ctx.orgId, "capas"));
  const jobRef = doc(db, "orgs", ctx.orgId, "cloudJobs", jobId);
  const jobSnap = await getDoc(jobRef).catch(() => null);
  const wb = writeBatch(db);
  wb.set(capaRef, {
    batchId, report: run.data, status: "draft", model: run.model, inferenceSource: "IN_CLOUD", latencyMs: run.latencyMs,
    inspectionIds: summaries.map((s) => s.id), createdBy: ctx.uid, approvedBy: null, approvedAt: null, decision: null,
    createdAt: serverTimestamp(), clientCreatedAt: Date.now(),
  });
  if (jobSnap?.exists()) {
    wb.update(jobRef, { status: "done", resultId: capaRef.id, error: null, updatedAt: serverTimestamp() });
  } else {
    wb.set(jobRef, {
      type: "capa", refId: batchId, status: "done", attempts: 1, claimedBy: ctx.uid, createdBy: ctx.uid, platform: "web",
      reason: "MANUAL", resultId: capaRef.id, error: null,
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(), clientCreatedAt: Date.now(),
    });
  }
  await wb.commit();
  return { ...run, capaId: capaRef.id };
}

export async function generateDigest(shift: string | null): Promise<RouterRun<string> & { stats: ShiftStats }> {
  const ctx = routerCtx();
  const now = new Date();
  const date = localDate(now);
  const [insSnap, jobSnap] = await Promise.all([
    getDocs(query(org(ctx.orgId, "inspections"), where("clientCreatedAt", ">=", startOfLocalDay(now)), orderBy("clientCreatedAt", "desc"), limit(1000))),
    getDocs(query(org(ctx.orgId, "cloudJobs"), where("status", "in", ["queued", "running"]))),
  ]);
  const stats = buildShiftStats({
    inspections: insSnap.docs.map((d) => d.data() as Inspection),
    queuedJobs: jobSnap.size, date, shift,
  });
  const key = `${date}_${shift ?? "all"}`;
  const run = await runTask<string>({
    task: "T5", prompt: t5Prompt(stats), kind: "text", parse: parseText, refId: key,
    queueJob: { id: `digest_${date.replaceAll("-", "")}_${shift ?? "all"}`, type: "digest", refId: key },
  }, ctx);
  return { ...run, stats };
}

export async function explainHindi(inspectionId: string): Promise<RouterRun<string>> {
  const ctx = routerCtx();
  const { db } = getServices();
  const snap = await getDoc(doc(db, "orgs", ctx.orgId, "inspections", inspectionId));
  if (!snap.exists()) throw new Error("Inspection not found.");
  const ins = snap.data() as Inspection;
  if (!(ins.checks ?? []).some((c) => !c.pass)) throw new Error("This inspection has no failed checks to explain.");
  const sku = await getDoc(doc(db, "orgs", ctx.orgId, "skus", ins.skuId));
  const skuName = sku.exists() ? (sku.data() as Sku).name : ins.skuId;
  return runTask<string>({
    task: "T6", prompt: t6Prompt(ins.checks, skuName), kind: "text", parse: parseText, refId: inspectionId,
  }, ctx);
}

