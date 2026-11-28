import { useCallback, useEffect, useState } from "react";
import type { Unsub } from "../data/api";

export interface Live<T> { data: T | undefined; error: Error | null; loading: boolean; retry: () => void }

/** Subscribe to an api listener. `deps` must list everything `subscribe` closes over. */
export function useLive<T>(
  subscribe: (cb: (v: T) => void, onError: (e: Error) => void) => Unsub,
  deps: readonly unknown[],
): Live<T> {
  const [state, setState] = useState<{ data?: T; error: Error | null; loading: boolean }>({ error: null, loading: true });
  const [nonce, setNonce] = useState(0);
  useEffect(() => {
    setState((s) => ({ ...s, loading: true, error: null }));
    return subscribe(
      (data) => setState({ data, error: null, loading: false }),
      (error) => setState((s) => ({ ...s, error, loading: false })),
    );
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, nonce]);
  const retry = useCallback(() => setNonce((n) => n + 1), []);
  return { data: state.data, error: state.error, loading: state.loading, retry };
}
