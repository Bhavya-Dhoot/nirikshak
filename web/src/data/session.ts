import { onAuthStateChanged, signInAnonymously, signOut as fbSignOut } from "firebase/auth";
import { doc, getDoc, serverTimestamp, setDoc } from "firebase/firestore";
import type { Session } from "./api";
import { getServices } from "./firebase";

const LS_KEY = "nirikshak.session";
type SessionCb = (s: Session | null, loading: boolean) => void;

let session: Session | null = null;
let loading = true;
let booted = false;
let seq = 0;
const subs = new Set<SessionCb>();

function publish(s: Session | null, l: boolean) {
  session = s;
  loading = l;
  subs.forEach((cb) => cb(session, loading));
}

function readStored(): { orgId: string; role: Session["role"] } | null {
  try {
    const v = JSON.parse(localStorage.getItem(LS_KEY) ?? "null");
    if (v && typeof v.orgId === "string" && (v.role === "inspector" || v.role === "supervisor")) return v;
  } catch { /* storage unavailable */ }
  return null;
}
function writeStored(v: { orgId: string; role: Session["role"] } | null) {
  try {
    if (v) localStorage.setItem(LS_KEY, JSON.stringify(v));
    else localStorage.removeItem(LS_KEY);
  } catch { /* storage unavailable */ }
}

const code = (e: unknown) => (e as { code?: string } | null)?.code ?? "";
const isOfflineError = (e: unknown) => code(e) === "unavailable" || code(e).endsWith("/unavailable") || code(e) === "auth/network-request-failed";

export function friendlyError(e: unknown, fallback: string): Error {
  if (isOfflineError(e)) return new Error("You appear to be offline. Connect to the internet to continue.");
  if (code(e) === "permission-denied") return new Error("Permission denied. Check your invite code or role.");
  if (e instanceof Error && e.message) return new Error(`${fallback}: ${e.message}`);
  return new Error(fallback);
}

async function resolve(uid: string | null, mySeq: number) {
  if (mySeq !== seq) return;
  const { auth, db } = getServices();
  if (!uid) {
    publish(null, true);
    try {
      await signInAnonymously(auth);
    } catch {
      if (mySeq === seq) publish(null, false);
    }
    return;
  }
  const stored = readStored();
  if (!stored) return publish(null, false);
  try {
    const snap = await getDoc(doc(db, "orgs", stored.orgId, "members", uid));
    if (mySeq !== seq) return;
    if (snap.exists()) {
      const role = snap.data().role === "supervisor" ? "supervisor" : "inspector";
      writeStored({ orgId: stored.orgId, role });
      publish({ uid, orgId: stored.orgId, role }, false);
    } else {
      writeStored(null);
      publish(null, false);
    }
  } catch (e) {
    if (mySeq !== seq) return;
    // Offline with no cached member doc: trust the stored session so the console still opens.
    if (isOfflineError(e)) publish({ uid, ...stored }, false);
    else publish(null, false);
  }
}

export function bootSession() {
  if (booted) return;
  booted = true;
  onAuthStateChanged(getServices().auth, (user) => void resolve(user?.uid ?? null, ++seq));
}

export function onSession(cb: SessionCb): () => void {
  bootSession();
  subs.add(cb);
  cb(session, loading);
  return () => subs.delete(cb);
}

export function currentSession(): Session | null { return session; }

export function requireSession(): Session {
  if (!session) throw new Error("Not signed in. Join with an invite code first.");
  return session;
}

export async function join(inviteCode: string): Promise<Session> {
  const { auth, db } = getServices();
  bootSession();
  const c = inviteCode.trim().toUpperCase();
  if (!c) throw new Error("Enter an invite code.");
  if (typeof navigator !== "undefined" && !navigator.onLine) throw friendlyError({ code: "unavailable" }, "Join failed");
  try {
    await auth.authStateReady();
    const user = auth.currentUser ?? (await signInAnonymously(auth)).user;
    const inv = await getDoc(doc(db, "invites", c));
    if (!inv.exists()) throw new Error("That invite code was not recognised.");
    const { orgId, role } = inv.data() as { orgId?: string; role?: string };
    if (!orgId || (role !== "inspector" && role !== "supervisor")) throw new Error("That invite code is invalid.");

    const memberRef = doc(db, "orgs", orgId, "members", user.uid);
    const existing = await getDoc(memberRef).catch(() => null);
    let finalRole: Session["role"] = role;
    if (existing?.exists()) finalRole = existing.data().role === "supervisor" ? "supervisor" : "inspector";
    else await setDoc(memberRef, { role, inviteCode: c, joinedAt: serverTimestamp() });

    writeStored({ orgId, role: finalRole });
    const s: Session = { uid: user.uid, orgId, role: finalRole };
    publish(s, false);
    return s;
  } catch (e) {
    if (e instanceof Error && !(e as { code?: string }).code) throw e;
    throw friendlyError(e, "Join failed");
  }
}

export async function signOut(): Promise<void> {
  writeStored(null);
  publish(null, false);
  await fbSignOut(getServices().auth); // auth listener signs in a fresh anonymous user
}

// ---- online state ----
const onlineSubs = new Set<(o: boolean) => void>();
let onlineBound = false;
export const isOnline = () => (typeof navigator === "undefined" ? true : navigator.onLine);

export function onOnline(cb: (o: boolean) => void): () => void {
  if (!onlineBound && typeof window !== "undefined") {
    onlineBound = true;
    const fire = () => onlineSubs.forEach((f) => f(isOnline()));
    window.addEventListener("online", fire);
    window.addEventListener("offline", fire);
  }
  onlineSubs.add(cb);
  cb(isOnline());
  return () => onlineSubs.delete(cb);
}
