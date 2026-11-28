import type { InferenceSource } from "../domain/models";

/** Chip `model` value for on-device runs on the web (CONTRACT UI table). */
export const ON_DEVICE_MODEL_LABEL = "Chrome built-in";

/**
 * Maps the SDK's `response.inferenceSource` ("on_device" | "in_cloud" | undefined) to the contract enum.
 * The SDK always sets the field at runtime and defaults to in_cloud internally, so a missing value means cloud.
 */
export function mapInferenceSource(raw: string | undefined | null): InferenceSource {
  if (raw === "on_device") return "ON_DEVICE";
  return "IN_CLOUD";
}

/** `model` stored on events and results: the device label when on-device, else the cloud model id. */
export function modelLabel(source: InferenceSource, cloudModel: string): string {
  return source === "ON_DEVICE" ? ON_DEVICE_MODEL_LABEL : cloudModel;
}

/** UTF-8 bytes of the prompt text plus the raw image bytes, counted only when the call ran in the cloud. */
export function bytesSentToCloud(source: InferenceSource, promptText: string, imageBytes: number): number {
  if (source !== "IN_CLOUD") return 0;
  return new TextEncoder().encode(promptText).length + imageBytes;
}
