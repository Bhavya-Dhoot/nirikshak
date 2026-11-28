import { Timestamp, type DocumentSnapshot } from "firebase/firestore";
import type { WithId } from "./api";

/** Deep-converts Firestore Timestamps to epoch milliseconds. Pending server timestamps are read as local estimates. */
export function plain(v: unknown): unknown {
  if (v instanceof Timestamp) return v.toMillis();
  if (Array.isArray(v)) return v.map(plain);
  if (v && typeof v === "object") {
    const out: Record<string, unknown> = {};
    for (const [k, x] of Object.entries(v)) out[k] = plain(x);
    return out;
  }
  return v;
}

export function mapDoc<T>(d: DocumentSnapshot): WithId<T> {
  return { ...(plain(d.data({ serverTimestamps: "estimate" })) as T), id: d.id, hasPendingWrites: d.metadata.hasPendingWrites };
}
