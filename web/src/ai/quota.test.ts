import { describe, expect, it } from "vitest";
import { friendlyAiError, quotaRetryMs } from "./quota";

describe("quota", () => {
  it("reads the retry delay from a 429", () => {
    expect(quotaRetryMs(new Error("[429 ] You exceeded your current quota ... Please retry in 44.897256319s."))).toBe(44898);
    expect(quotaRetryMs(new Error('429 {"retryDelay":"31s"}'))).toBe(31000);
  });
  it("ignores other errors", () => {
    expect(quotaRetryMs(new Error("[403 ] permission denied"))).toBeNull();
  });
  it("shortens messages", () => {
    expect(friendlyAiError(new Error("429 ... retry in 9.2s"))).toBe("Cloud quota reached (free tier). Try again in 10 s.");
  });
});
