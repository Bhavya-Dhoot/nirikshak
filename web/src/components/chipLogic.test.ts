import { describe, expect, it } from "vitest";
import { chipFor } from "./chipLogic";

describe("chipFor (CONTRACT UI table)", () => {
  it("on-device shows the stored model name", () => {
    expect(chipFor({ inferenceSource: "ON_DEVICE", model: "Chrome built-in", hasLocalModel: true }))
      .toEqual({ text: "On-device · Chrome built-in", kind: "ondevice" });
    expect(chipFor({ inferenceSource: "ON_DEVICE", model: "Gemini Nano", hasLocalModel: true }).text).toBe("On-device · Gemini Nano");
  });
  it("cloud with a local model shows the model id", () => {
    expect(chipFor({ inferenceSource: "IN_CLOUD", model: "gemini-3.8-flash", hasLocalModel: true }))
      .toEqual({ text: "Cloud · gemini-3.8-flash", kind: "cloud" });
  });
  it("cloud without a local model is grey-blue", () => {
    expect(chipFor({ inferenceSource: "IN_CLOUD", model: "gemini-3.8-flash", hasLocalModel: false }))
      .toEqual({ text: "Cloud (no local model)", kind: "nolocal" });
  });
  it("NONE is queued only when a job waits", () => {
    expect(chipFor({ inferenceSource: "NONE", model: "", hasLocalModel: false, queued: true }))
      .toEqual({ text: "Queued for cloud", kind: "queued" });
    expect(chipFor({ inferenceSource: "NONE", model: "", hasLocalModel: false }).kind).toBe("neutral");
  });
});
