import type { ConsoleApi } from "./api";
import { firebaseApi } from "./firebaseApi";
import { mockApi, mockControls } from "./mockApi";

/** True when the console runs on synthetic in-memory data (VITE_USE_MOCK=1). The UI shows a "Demo data" badge. */
export const isMock: boolean = import.meta.env.VITE_USE_MOCK === "1";

export const api: ConsoleApi = import.meta.env.VITE_USE_MOCK === "1" ? mockApi : firebaseApi;

/** Simulated-connectivity switch, only defined for mock data. */
export const demoControls = isMock ? mockControls : null;
