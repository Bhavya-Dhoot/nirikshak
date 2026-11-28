import { activate, fetchAndActivate, getAll, getValue, onConfigUpdate } from "firebase/remote-config";
import template from "../../../firebase/remoteconfig.template.json";
import { DEFAULT_CONFIG, type RoutingConfig } from "../ai/routingPolicy";
import type { RoutingSnapshot } from "./api";
import { getServices } from "./firebase";

const OVERRIDE_KEY = "nirikshak.routingOverride";
const KEYS = Object.keys(DEFAULT_CONFIG) as (keyof RoutingConfig)[];

/** In-app defaults taken from the Remote Config template, typed per valueType. */
export function templateDefaults(): Record<string, string | number | boolean> {
  const out: Record<string, string | number | boolean> = {};
  for (const [k, p] of Object.entries(template.parameters as Record<string, { defaultValue: { value: string }; valueType: string }>)) {
    const raw = p.defaultValue.value;
    out[k] = p.valueType === "NUMBER" ? Number(raw) : p.valueType === "BOOLEAN" ? raw === "true" : raw;
  }
  return out;
}

function readOverride(): Partial<RoutingConfig> | null {
  try {
    const v = JSON.parse(localStorage.getItem(OVERRIDE_KEY) ?? "null");
    return v && typeof v === "object" ? (v as Partial<RoutingConfig>) : null;
  } catch { return null; }
}

let remote: RoutingConfig = { ...DEFAULT_CONFIG };
let source: RoutingSnapshot["source"] = "default";
let fetchedAt: number | null = null;
let override: Partial<RoutingConfig> | null = readOverride();
let booted = false;
const subs = new Set<(r: RoutingSnapshot) => void>();

export const effectiveConfig = (): RoutingConfig => ({ ...remote, ...(override ?? {}) });

function snapshot(): RoutingSnapshot {
  return { config: effectiveConfig(), remote, source, fetchedAt, override };
}
const emit = () => subs.forEach((cb) => cb(snapshot()));

function readRemote(): void {
  const { rc } = getServices();
  const next: Record<string, unknown> = { ...DEFAULT_CONFIG };
  for (const k of KEYS) {
    const v = getValue(rc, k);
    const d = DEFAULT_CONFIG[k];
    if (typeof d === "number") { const n = v.asNumber(); next[k] = Number.isFinite(n) ? n : d; }
    else if (typeof d === "boolean") next[k] = v.asBoolean();
    else next[k] = v.asString() || d;
  }
  remote = next as unknown as RoutingConfig;
  const fromServer = Object.values(getAll(rc)).some((v) => v.getSource() === "remote");
  source = fromServer ? "remote" : "default";
  fetchedAt = fromServer && rc.fetchTimeMillis > 0 ? rc.fetchTimeMillis : null;
}

export function bootConfig(): void {
  if (booted) return;
  booted = true;
  const { rc } = getServices();
  rc.defaultConfig = templateDefaults();
  rc.settings.minimumFetchIntervalMillis = import.meta.env.DEV ? 0 : 300_000;
  readRemote();
  void fetchAndActivate(rc)
    .catch((e) => console.warn("Remote Config fetch failed; using cached or default values", e))
    .finally(() => {
      readRemote();
      emit();
      try {
        onConfigUpdate(rc, {
          next: () => { void activate(rc).then(() => { readRemote(); emit(); }); },
          error: (e) => console.warn("Remote Config realtime listener error", e),
          complete: () => {},
        });
      } catch (e) {
        console.warn("Remote Config realtime updates unavailable", e);
      }
    });
}

export async function refreshConfig(): Promise<void> {
  const { rc } = getServices();
  bootConfig();
  const prev = rc.settings.minimumFetchIntervalMillis;
  rc.settings.minimumFetchIntervalMillis = 0; // manual refresh bypasses the throttle
  try {
    await fetchAndActivate(rc);
  } finally {
    rc.settings.minimumFetchIntervalMillis = prev;
    readRemote();
    emit();
  }
}

export function setDemoOverride(o: Partial<RoutingConfig> | null): void {
  override = o && Object.keys(o).length ? o : null;
  try {
    if (override) localStorage.setItem(OVERRIDE_KEY, JSON.stringify(override));
    else localStorage.removeItem(OVERRIDE_KEY);
  } catch { /* storage unavailable */ }
  emit();
}

export function onRouting(cb: (r: RoutingSnapshot) => void): () => void {
  subs.add(cb);
  cb(snapshot());
  return () => subs.delete(cb);
}
