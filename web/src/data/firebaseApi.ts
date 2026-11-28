// Real Firebase implementation of ConsoleApi. When the Firebase config is missing every method fails
// with a clear error (promises reject, listeners call onError) instead of crashing.
import {
  collection, doc, getDocs, limit, onSnapshot, orderBy, query, serverTimestamp, where, writeBatch,
  type Query, type QueryConstraint,
} from "firebase/firestore";
import { downloadDeviceModel } from "../ai/hybridRouter";
import { friendlyAiError, quotaRetryMs } from "../ai/quota";
import { subscribeDeviceState } from "../ai/deviceModel";
import type { Batch, BatchStatus, Capa, CloudJob, Inspection, RoutingEvent, Sku } from "../domain/models";
import type { ConsoleApi, InspectionFilter, Session, Unsub, WithId } from "./api";
import { classifyNote, explainHindi, generateCapaCore, generateDigest } from "./aiTasks";
import { mapDoc } from "./convert";
import { onDrainer, startDrainer } from "./drainer";
import { runEval } from "./evalRunner";
import { CONFIG_MISSING_MESSAGE, getServices, isFirebaseConfigured } from "./firebase";
import * as rcfg from "./remoteConfig";
import * as sess from "./session";

const noop: Unsub = () => {};
/** Quota (429) errors become a short message; everything else passes through unchanged. */
const friendly = (e: unknown): never => { throw quotaRetryMs(e) === null ? e : new Error(friendlyAiError(e)); };
type OnErr = ((e: Error) => void) | undefined;

function ensure(): void {
  if (!isFirebaseConfigured) throw new Error(CONFIG_MISSING_MESSAGE);
  sess.bootSession();
  rcfg.bootConfig();
  startDrainer();
}

/** Runs `setup` whenever a session exists, re-running it if the session (org) changes. */
function scoped(onError: OnErr, setup: (s: Session, fail: (e: Error) => void) => Unsub): Unsub {
  try { ensure(); } catch (e) { onError?.(e as Error); return noop; }
  let inner: Unsub = noop;
  let orgKey: string | null = null;
  const fail = (e: Error) => onError?.(e);
  const outer = sess.onSession((s) => {
    const key = s ? `${s.orgId}:${s.uid}` : null;
    if (key === orgKey) return;
    orgKey = key;
    inner();
    inner = s ? setup(s, fail) : noop;
  });
  return () => { outer(); inner(); };
}

const col = (orgId: string, name: string) => collection(getServices().db, "orgs", orgId, name);

function live<T>(q: Query, cb: (d: WithId<T>[]) => void, fail: (e: Error) => void, sort?: (a: WithId<T>, b: WithId<T>) => number): Unsub {
  return onSnapshot(q, { includeMetadataChanges: true }, (snap) => {
    const rows = snap.docs.map((d) => mapDoc<T>(d));
    cb(sort ? rows.sort(sort) : rows);
  }, fail);
}

const stamp = (b: Partial<Batch> | undefined) => (typeof b?.updatedAt === "number" ? b.updatedAt : typeof b?.createdAt === "number" ? b.createdAt : 0);

function requireSupervisor(): Session {
  const s = sess.requireSession();
  if (s.role !== "supervisor") throw new Error("Only supervisors can do this.");
  return s;
}

export const firebaseApi: ConsoleApi = {
  onSession(cb) {
    if (!isFirebaseConfigured) { cb(null, false); return noop; }
    ensure();
    return sess.onSession(cb);
  },
  async join(code) { ensure(); return sess.join(code); },
  async signOut() { ensure(); await sess.signOut(); },
  onOnline(cb) { return sess.onOnline(cb); },

  onBatches(cb, onError) {
    return scoped(onError, (s, fail) => live<Batch>(col(s.orgId, "batches"), cb, fail, (a, b) => stamp(b) - stamp(a)));
  },
  onBatch(batchId, cb, onError) {
    return scoped(onError, (s, fail) =>
      onSnapshot(doc(getServices().db, "orgs", s.orgId, "batches", batchId), { includeMetadataChanges: true },
        (d) => cb(d.exists() ? mapDoc<Batch>(d) : null), fail));
  },
  onInspections(f: InspectionFilter, cb, onError) {
    return scoped(onError, (s, fail) => {
      // One equality filter runs server-side (composite index with clientCreatedAt); the rest filter locally.
      const keys = (["batchId", "verdict", "skuId", "line"] as const).filter((k) => f[k] != null);
      const [server, ...local] = keys;
      const cons: QueryConstraint[] = [];
      if (server) cons.push(where(server, "==", f[server]));
      cons.push(orderBy("clientCreatedAt", "desc"));
      cons.push(limit(local.length ? 500 : (f.limit ?? 500)));
      return live<Inspection>(query(col(s.orgId, "inspections"), ...cons), (rows) => {
        const kept = local.length ? rows.filter((r) => local.every((k) => r[k] === f[k])) : rows;
        cb(f.limit ? kept.slice(0, f.limit) : kept);
      }, fail);
    });
  },
  onCapas(batchId, cb, onError) {
    return scoped(onError, (s, fail) => {
      const cons: QueryConstraint[] = batchId ? [where("batchId", "==", batchId)] : [];
      return live<Capa>(query(col(s.orgId, "capas"), ...cons, orderBy("clientCreatedAt", "desc")), cb, fail);
    });
  },
  onCloudJobs(cb, onError) {
    return scoped(onError, (s, fail) =>
      live<CloudJob>(query(col(s.orgId, "cloudJobs"), orderBy("clientCreatedAt", "desc"), limit(200)), cb, fail));
  },
  onRoutingEvents(n, cb, onError) {
    return scoped(onError, (s, fail) =>
      live<RoutingEvent>(query(col(s.orgId, "routingEvents"), orderBy("clientCreatedAt", "desc"), limit(n)), cb, fail));
  },
  async getSkus() {
    ensure();
    const s = sess.requireSession();
    const snap = await getDocs(col(s.orgId, "skus"));
    return snap.docs.map((d) => mapDoc<Sku>(d));
  },

  async approveCapa(capaId, batchId, decision) {
    ensure();
    const s = requireSupervisor();
    const { db } = getServices();
    const wb = writeBatch(db);
    wb.update(doc(db, "orgs", s.orgId, "capas", capaId), {
      status: "approved", approvedBy: s.uid, approvedAt: serverTimestamp(), decision,
    });
    wb.update(doc(db, "orgs", s.orgId, "batches", batchId), {
      status: decision, statusChangedBy: s.uid, statusChangedAt: serverTimestamp(), updatedAt: serverTimestamp(),
    });
    await wb.commit();
  },
  async setBatchStatus(batchId, status: BatchStatus) {
    ensure();
    const s = requireSupervisor();
    const wb = writeBatch(getServices().db);
    wb.update(doc(getServices().db, "orgs", s.orgId, "batches", batchId), {
      status, statusChangedBy: s.uid, statusChangedAt: serverTimestamp(), updatedAt: serverTimestamp(),
    });
    await wb.commit();
  },

  async generateCapa(batchId) { ensure(); return generateCapaCore(batchId).catch(friendly); },
  async generateDigest(shift) { ensure(); return generateDigest(shift).catch(friendly); },
  async classifyNote(note) { ensure(); return classifyNote(note).catch(friendly); },
  async explainHindi(id) { ensure(); return explainHindi(id).catch(friendly); },
  async runEval(opts) { ensure(); return runEval(opts); },

  onRouting(cb) {
    if (isFirebaseConfigured) { try { ensure(); } catch { /* reported by other calls */ } }
    return rcfg.onRouting(cb);
  },
  async refreshConfig() { ensure(); await rcfg.refreshConfig(); },
  setDemoOverride(o) { rcfg.setDemoOverride(o); },

  onDeviceModel(cb) { return subscribeDeviceState(cb); },
  async downloadDeviceModel() { ensure(); await downloadDeviceModel(); },

  onDrainer(cb) {
    if (!isFirebaseConfigured) { cb({ running: false, processed: 0, lastError: CONFIG_MISSING_MESSAGE }); return noop; }
    ensure();
    return onDrainer(cb);
  },
};
