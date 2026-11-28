import prompts from "../../../shared/prompts.json";
import type { RoutingConfig } from "./routingPolicy";

type Variants = Record<string, string>;
const TABLE = prompts as unknown as Record<string, Variants>;

/** Replaces `{snake_case}` placeholders. Literal braces such as `{field, deviceValue}` are untouched. */
export function fillPrompt(template: string, vars: Record<string, string>): string {
  return template.replace(/\{([a-z_]+)\}/g, (_m, key: string) => {
    if (!(key in vars)) throw new Error(`Prompt placeholder {${key}} was not filled`);
    return vars[key]!;
  });
}

/** Template text for a task. T1 follows `prompt_t1_version`; other tasks use v1. Falls back to v1. */
export function promptTemplate(task: string, variant: string, cfg?: Pick<RoutingConfig, "prompt_t1_version">): string {
  const set = TABLE[task];
  if (!set) throw new Error(`No prompts for task ${task}`);
  const want = variant === "default" ? promptVersion(task, cfg) : variant;
  const t = set[want] ?? set.v1;
  if (!t) throw new Error(`No prompt ${task}/${want}`);
  return t;
}

export function promptVersion(task: string, cfg?: Pick<RoutingConfig, "prompt_t1_version">): string {
  const set = TABLE[task];
  const v = task === "T1" ? (cfg?.prompt_t1_version ?? "v1") : "v1";
  return set && v in set ? v : "v1";
}
