import { runTask } from "../ai/hybridRouter";
import { friendlyAiError, quotaRetryMs } from "../ai/quota";
import { t1Prompt } from "../ai/tasks";
import { compareFields, type EvalTruth } from "../domain/evalCompare";
import { parseT1 } from "../domain/parse";
import { validate } from "../domain/validator";
import { localDate } from "../domain/stats";
import type { Extracted, Sku, Verdict } from "../domain/models";
import manifest from "../../../seed/label_manifest.json";
import skusJson from "../../../seed/skus.json";
import type { EvalRow } from "./api";
import { effectiveConfig } from "./remoteConfig";
import { currentSession, isOnline } from "./session";

const CLOUD_SPACING_MS = 4500;
const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

const labelUrls =import.meta.glob("../../../seed/labels/*.png", { eager: true, query: "?url", import: "default" }) as Record<string, string>;
const urlByFile = new Map(Object.entries(labelUrls).map(([p, u]) => [p.split("/").pop()!, u]));

interface ManifestEntry {
  file: string; skuId: string; expectedVerdict: Verdict; expectedFailedCheck: string | null; truth: EvalTruth;
}

function toBase64(buf: ArrayBuffer): string {
  const bytes = new Uint8Array(buf);
  let bin = "";
  for (let i = 0; i < bytes.length; i += 0x8000) bin += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  return btoa(bin);
}

/** T1 on the 30 seed labels. Nothing is written to Firestore (dryRun). */
export async function runEval(opts: { forceCloud: boolean; onProgress: (done: number, total: number) => void }): Promise<EvalRow[]> {
  const entries = manifest as unknown as ManifestEntry[];
  const skus = new Map((skusJson as unknown as Sku[]).map((s) => [s.id!, s]));
  const cfg = effectiveConfig();
  const today = localDate(new Date());
  const s = currentSession();
  const rows: EvalRow[] = [];
  let lastStart = 0;

  for (const e of entries) {
    const base = {
      file: e.file, skuId: e.skuId, expectedVerdict: e.expectedVerdict, expectedFailedCheck: e.expectedFailedCheck,
    };
    try {
      const sku = skus.get(e.skuId);
      const url = urlByFile.get(e.file);
      if (!sku) throw new Error(`Unknown SKU ${e.skuId}`);
      if (!url) throw new Error(`Label image ${e.file} not bundled`);
      const res = await fetch(url);
      if (!res.ok) throw new Error(`Could not load ${e.file} (${res.status})`);
      const buf = await res.arrayBuffer();
      const call = () => runTask<Extracted>({
        task: "T1", prompt: t1Prompt(sku, cfg), shortPrompt: t1Prompt(sku, cfg, true), kind: "json",
        image: { base64: toBase64(buf), mimeType: "image/png", bytes: buf.byteLength },
        forceCloud: opts.forceCloud, refId: e.file,
        parse: (t) => { const p = parseT1(t); return p.ok ? { ok: true, value: p.extracted } : p; },
      }, { cfg, online: isOnline(), uid: s?.uid ?? "", orgId: s?.orgId ?? "", dryRun: true });
      // ponytail: fixed pacing keeps cloud calls under the 15/min free-tier limit; on a 429, wait Google's delay once.
      const wait = Math.max(0, lastStart + CLOUD_SPACING_MS - Date.now());
      if (wait) await sleep(wait);
      lastStart = Date.now();
      let run;
      try { run = await call(); } catch (err) {
        const retryMs = quotaRetryMs(err);
        if (retryMs === null) throw err;
        await sleep(retryMs + 500);
        lastStart = Date.now();
        run = await call();
      }
      const v = validate(run.data, sku, today);
      const cmp = compareFields(run.data, e.truth);
      rows.push({
        ...base, verdict: v.verdict, failedChecks: v.checks.filter((c) => !c.pass).map((c) => c.id),
        fieldsCorrect: cmp.correct, fieldsTotal: cmp.total,
        inferenceSource: run.inferenceSource, model: run.model, latencyMs: run.latencyMs, error: null,
      });
    } catch (err) {
      rows.push({
        ...base, verdict: null, failedChecks: [], fieldsCorrect: 0, fieldsTotal: 8,
        inferenceSource: "NONE", model: "", latencyMs: 0, error: friendlyAiError(err),
      });
    }
    opts.onProgress(rows.length, entries.length);
  }
  return rows;
}
