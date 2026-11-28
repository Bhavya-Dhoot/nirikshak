import type { InferenceSource } from "../domain/models";

export type ChipKind = "ondevice" | "cloud" | "nolocal" | "queued" | "neutral";

export interface ChipInput {
  inferenceSource: InferenceSource;
  /** The model recorded with the result (cloud model id, or the on-device base model name). */
  model: string;
  /** Whether a local model was present on the device that produced the result. */
  hasLocalModel: boolean;
  /** For inferenceSource NONE: true when a cloud job is waiting. */
  queued?: boolean;
}

/** CONTRACT "UI contract" table. Text and colour are computed from stored fields only. */
export function chipFor(i: ChipInput): { text: string; kind: ChipKind } {
  switch (i.inferenceSource) {
    case "ON_DEVICE":
      return { text: i.model ? `On-device · ${i.model}` : "On-device", kind: "ondevice" };
    case "IN_CLOUD":
      return i.hasLocalModel
        ? { text: i.model ? `Cloud · ${i.model}` : "Cloud", kind: "cloud" }
        : { text: "Cloud (no local model)", kind: "nolocal" };
    default:
      return i.queued ? { text: "Queued for cloud", kind: "queued" } : { text: "Did not run", kind: "neutral" };
  }
}
