import type { DeviceModelState } from "../data/api";

type Availability = DeviceModelState["availability"];

interface ChromeLanguageModel {
  availability(options?: unknown): Promise<string>;
}

/** Same expected inputs the router passes as `createOptions`, so availability matches what a run needs. */
export const DEVICE_CREATE_OPTIONS = {
  expectedInputs: [{ type: "text", languages: ["en"] }, { type: "image" }],
  expectedOutputs: [{ type: "text", languages: ["en"] }],
};

/** Text-only options: the base model the console needs. Image input is checked per call by the router,
 *  so a Chrome without multimodal input still downloads and uses the model for text tasks (T2, T5). */
export const TEXT_CREATE_OPTIONS = {
  expectedInputs: DEVICE_CREATE_OPTIONS.expectedInputs.slice(0, 1),
  expectedOutputs: DEVICE_CREATE_OPTIONS.expectedOutputs,
};

export function mapAvailability(raw: string | undefined): Availability {
  switch (raw) {
    case "available":
    case "downloadable":
    case "downloading":
      return raw;
    case "unavailable":
      return "unavailable";
    default:
      return "unknown";
  }
}

function chromeLM(): ChromeLanguageModel | null {
  const g = globalThis as { LanguageModel?: ChromeLanguageModel };
  return typeof g.LanguageModel !== "undefined" ? g.LanguageModel : null;
}

export async function readAvailability(): Promise<Availability> {
  const lm = chromeLM();
  if (!lm) return "unsupported";
  try {
    return mapAvailability(await lm.availability(TEXT_CREATE_OPTIONS));
  } catch {
    return "unknown";
  }
}

let state: DeviceModelState = { availability: "unknown", progress: null };
const subs = new Set<(s: DeviceModelState) => void>();

function publish(next: DeviceModelState) {
  state = next;
  subs.forEach((cb) => cb(state));
}

/** Re-reads Chrome's availability (unless a download is in flight) and publishes it. */
export async function refreshDeviceState(): Promise<void> {
  const a = await readAvailability();
  if (state.availability === "downloading" && state.progress != null && a !== "available") return;
  publish({ availability: a, progress: a === "downloading" ? state.progress : null });
}

export function setDownloadProgress(p: number | null) {
  publish({ availability: "downloading", progress: p });
}

export function subscribeDeviceState(cb: (s: DeviceModelState) => void): () => void {
  subs.add(cb);
  cb(state);
  void refreshDeviceState();
  return () => subs.delete(cb);
}
