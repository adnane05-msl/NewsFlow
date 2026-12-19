import { useEffect, useState } from "react";
import { api, errorMessage } from "../api/client";
export function useApi<T>(url: string, interval = 0) {
  const [state, set] = useState<{ url: string; data?: T; error?: string }>({
    url,
  });
  const [version, reload] = useState(0);
  useEffect(() => {
    const controller = new AbortController();
    const load = () =>
      api
        .get<T>(url, { signal: controller.signal })
        .then((r) => {
          if (!controller.signal.aborted) set({ url, data: r.data });
        })
        .catch((e) => {
          if (!controller.signal.aborted) set({ url, error: errorMessage(e) });
        });
    load();
    const timer = interval
      ? window.setInterval(() => {
          if (!document.hidden) load();
        }, interval)
      : undefined;
    return () => {
      controller.abort();
      clearInterval(timer);
    };
  }, [url, version, interval]);
  return {
    ...(state.url === url ? state : {}),
    retry: () => {
      set({ url });
      reload((n) => n + 1);
    },
  };
}
