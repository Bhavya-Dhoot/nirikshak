// Free-tier Gemini quotas return HTTP 429 with a RetryInfo delay. These helpers let callers wait it out
// and show a short message instead of the raw error JSON.

/** Milliseconds Google asks us to wait, or null when the error is not a quota (429) error. */
export function quotaRetryMs(err: unknown): number | null {
  const msg = err instanceof Error ? err.message : String(err);
  if (!/\b429\b|RESOURCE_EXHAUSTED|exceeded your current quota/i.test(msg)) return null;
  const m = msg.match(/retry in ([\d.]+)s/i) ?? msg.match(/"retryDelay"\s*:\s*"(\d+)s"/);
  return m ? Math.ceil(parseFloat(m[1]) * 1000) : 30_000;
}

/** Short, human error text for the UI. */
export function friendlyAiError(err: unknown): string {
  const wait = quotaRetryMs(err);
  if (wait !== null) return `Cloud quota reached (free tier). Try again in ${Math.ceil(wait / 1000)} s.`;
  const msg = err instanceof Error ? err.message : String(err);
  return msg.length > 200 ? `${msg.slice(0, 200)}…` : msg;
}
