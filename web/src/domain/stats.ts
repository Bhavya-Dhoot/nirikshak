import type { ShiftStats } from "../data/api";
import type { Inspection } from "./models";

type StatsInspection = Pick<Inspection, "verdict" | "line" | "shift" | "checks" | "defectClass" | "inferenceSource">;

export function localDate(d: Date): string {
  const p = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

export function startOfLocalDay(d: Date): number {
  return new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime();
}

/** Pure aggregation behind the T5 digest. Pass the day's inspections; `shift` filters them when not null. */
export function buildShiftStats(input: {
  inspections: StatsInspection[];
  queuedJobs: number;
  date: string;
  shift: string | null;
}): ShiftStats {
  const list = input.shift == null ? input.inspections : input.inspections.filter((i) => i.shift === input.shift);
  const totals = { inspections: list.length, pass: 0, fail: 0, review: 0, queuedJobs: input.queuedJobs };
  const byDefectClass: Record<string, number> = {};
  const byFailedCheck: Record<string, number> = {};
  const byLine: ShiftStats["byLine"] = {};
  let onDevice = 0;
  let t1Runs = 0;

  for (const i of list) {
    if (i.verdict === "PASS") totals.pass++;
    else if (i.verdict === "FAIL") totals.fail++;
    else totals.review++;

    if (i.defectClass) byDefectClass[i.defectClass] = (byDefectClass[i.defectClass] ?? 0) + 1;
    for (const c of i.checks ?? []) if (!c.pass) byFailedCheck[c.id] = (byFailedCheck[c.id] ?? 0) + 1;

    const l = (byLine[i.line] ??= { inspections: 0, fail: 0, review: 0 });
    l.inspections++;
    if (i.verdict === "FAIL") l.fail++;
    else if (i.verdict === "NEEDS_REVIEW") l.review++;

    if (i.inferenceSource === "ON_DEVICE") { onDevice++; t1Runs++; }
    else if (i.inferenceSource === "IN_CLOUD") t1Runs++;
  }

  return {
    date: input.date,
    shift: input.shift,
    totals,
    byDefectClass,
    byFailedCheck,
    byLine,
    onDeviceShare: t1Runs === 0 ? 0 : Math.round((onDevice / t1Runs) * 100) / 100,
  };
}
