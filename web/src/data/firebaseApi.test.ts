import { it, expect, vi } from "vitest";
it("rejects clearly without Firebase config", async () => {
  vi.stubEnv("VITE_FIREBASE_API_KEY", "");
  vi.resetModules();
  const { firebaseApi } = await import("./firebaseApi");
  await expect(firebaseApi.getSkus()).rejects.toThrow(/Firebase config missing/);
  await expect(firebaseApi.runEval({ forceCloud: true, onProgress: () => {} })).rejects.toThrow(/config missing/);
  await expect(firebaseApi.join("X")).rejects.toThrow(/config missing/);
  let err = "";
  firebaseApi.onBatches(() => {}, (e) => (err = e.message));
  expect(err).toMatch(/config missing/);
});
