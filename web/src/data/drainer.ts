import { collection, doc, onSnapshot, query, runTransaction, serverTimestamp, updateDoc, where, type QueryDocumentSnapshot } from "firebase/firestore";
import type { DrainerState } from "./api";
import { generateCapaCore } from "./aiTasks";
import { getServices } from "./firebase";
import { isOnline, onOnline, onSession } from "./session";

const STALE_RUNNING_MS = 5 * 60_000;
const MAX_ATTEMPTS = 3;

let state: DrainerState = { running: false, processed: 0, lastError: null };
const subs = new Set<(s: DrainerState) => void>();
function set(patch: Partial<DrainerState>) {
  state = { ...state, ...patch };
  subs.forEach((cb) => cb(state));
}

/** CONTRACT claim protocol: queued, or error with attempts < 3, or running and untouched for 5 minutes. */
export function isClaimable(j: { status?: string; attempts?: number; updatedAtMs?: number | null }, now: number): boolean {
  if (j.status === "queued") return true;
  if (j.status === "error") return (j.attempts ?? 0) < MAX_ATTEMPTS;
  if (j.status === "running") return j.updatedAtMs != null && now - j.updatedAtMs > STALE_RUNNING_MS;
  return false;
}

const millis = (v: unknown): number | null => (v && typeof (v as { toMillis?: unknown }).toMillis === "function" ? (v as { toMillis(): number }).toMillis() : null);

let started = false;
let role: string | null = null;
let orgId: string | null = null;
let uid: string | null = null;
let online = isOnline();
let unsubJobs: (() => void) | null = null;
let timer: ReturnType<typeof setInterval> | null = null;
let lastDocs: QueryDocumentSnapshot[] = [];
const inFlight = new Set<string>();
let chain: Promise<void> = Promise.resolve();

async function claim(jobId: string): Promise<boolean> {
  const { db } = getServices();
  const ref = doc(db, "orgs", orgId!, "cloudJobs", jobId);
  return runTransaction(db, async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists()) return false;
    const d = snap.data();
    if (!isClaimable({ status: d.status, attempts: d.attempts, updatedAtMs: millis(d.updatedAt) }, Date.now())) return false;
    tx.update(ref, { status: "running", claimedBy: uid, attempts: (d.attempts ?? 0) + 1, updatedAt: serverTimestamp() });
    return true;
  });
}

async function process(jobId: string, batchId: string) {
  const { db } = getServices();
  const ref = doc(db, "orgs", orgId!, "cloudJobs", jobId);
  set({ running: true });
  try {
    if (!(await claim(jobId))) return;
    try {
      await generateCapaCore(batchId); // writes the capa and marks the job done in one batch
      set({ processed: state.processed + 1, lastError: null });
    } catch (e) {
      const msg = e instanceof Error ? e.message : String(e);
      await updateDoc(ref, { status: "error", error: msg, updatedAt: serverTimestamp() }).catch(() => {});
      set({ lastError: msg });
    }
  } catch (e) {
    set({ lastError: e instanceof Error ? e.message : String(e) });
  } finally {
    inFlight.delete(jobId);
    set({ running: inFlight.size > 0 });
  }
}

function scan() {
  if (role !== "supervisor" || !online) return;
  const now = Date.now();
  for (const d of lastDocs) {
    const j = d.data();
    if (inFlight.has(d.id) || j.type !== "capa") continue;
    if (!isClaimable({ status: j.status, attempts: j.attempts, updatedAtMs: millis(j.updatedAt) }, now)) continue;
    inFlight.add(d.id);
    chain = chain.then(() => process(d.id, j.refId as string));
  }
}

function rebuild() {
  unsubJobs?.(); unsubJobs = null;
  if (timer) clearInterval(timer);
  timer = null;
  lastDocs = [];
  if (role !== "supervisor" || !online || !orgId) { set({ running: false }); return; }
  const { db } = getServices();
  unsubJobs = onSnapshot(
    query(collection(db, "orgs", orgId, "cloudJobs"), where("type", "==", "capa")),
    (snap) => { lastDocs = snap.docs; scan(); },
    (e) => set({ lastError: e.message }),
  );
  timer = setInterval(scan, 60_000); // re-check for stale running jobs, which produce no snapshot event
}

function start() {
  if (started) return;
  started = true;
  onSession((s) => {
    const changed = s?.role !== role || s?.orgId !== orgId;
    role = s?.role ?? null; orgId = s?.orgId ?? null; uid = s?.uid ?? null;
    if (changed) rebuild();
  });
  onOnline((o) => {
    const changed = o !== online;
    online = o;
    if (changed) rebuild();
  });
}

export function onDrainer(cb: (s: DrainerState) => void): () => void {
  start();
  subs.add(cb);
  cb(state);
  return () => subs.delete(cb);
}

export const startDrainer = start;
