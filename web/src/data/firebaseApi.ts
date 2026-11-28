// Placeholder so the UI compiles before the Firebase implementation lands. Replaced by the data layer.
import type { ConsoleApi } from "./api";

const notYet = () => { throw new Error("firebaseApi not implemented yet"); };
export const firebaseApi: ConsoleApi = new Proxy({} as ConsoleApi, { get: () => notYet });
