import { createContext, useContext, useEffect, useState, type ReactNode } from "react";
import { api } from "../data";
import type { DeviceModelState, DrainerState, RoutingSnapshot, Session, WithId } from "../data/api";
import type { CloudJob } from "../domain/models";

export interface AppState {
  session: Session | null;
  sessionLoading: boolean;
  online: boolean;
  deviceModel: DeviceModelState;
  drainer: DrainerState;
  jobs: WithId<CloudJob>[];
  routing: RoutingSnapshot | null;
  /** Cloud jobs not finished yet (queued or running). */
  waitingJobs: number;
}

const Ctx = createContext<AppState | null>(null);

export function AppProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(null);
  const [sessionLoading, setSessionLoading] = useState(true);
  const [online, setOnline] = useState(true);
  const [deviceModel, setDeviceModel] = useState<DeviceModelState>({ availability: "unknown", progress: null });
  const [drainer, setDrainer] = useState<DrainerState>({ running: false, processed: 0, lastError: null });
  const [jobs, setJobs] = useState<WithId<CloudJob>[]>([]);
  const [routing, setRouting] = useState<RoutingSnapshot | null>(null);

  useEffect(() => api.onSession((s, loading) => { setSession(s); setSessionLoading(loading); }), []);
  useEffect(() => api.onOnline(setOnline), []);
  useEffect(() => api.onDeviceModel(setDeviceModel), []);
  useEffect(() => api.onDrainer(setDrainer), []);
  useEffect(() => api.onRouting(setRouting), []);
  const uid = session?.uid;
  useEffect(() => {
    if (!uid) { setJobs([]); return; }
    return api.onCloudJobs(setJobs, () => setJobs([]));
  }, [uid]);

  const waitingJobs = jobs.filter((j) => j.status === "queued" || j.status === "running").length;
  return (
    <Ctx.Provider value={{ session, sessionLoading, online, deviceModel, drainer, jobs, routing, waitingJobs }}>
      {children}
    </Ctx.Provider>
  );
}

export function useApp(): AppState {
  const v = useContext(Ctx);
  if (!v) throw new Error("useApp must be used inside AppProvider");
  return v;
}
