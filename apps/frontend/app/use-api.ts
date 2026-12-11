"use client";

import { useEffect, useState } from "react";
import { api, message } from "./api";

type Load<T> = { path: string; revision: number } & ({ value: T; error?: never } | { error: string; value?: never });

export function useApi<T>(path: string, revision = 0) {
  const [load, setLoad] = useState<Load<T> | null>(null);
  useEffect(() => {
    const controller = new AbortController();
    api<T>(path, { signal: controller.signal }).then(
      (value) => { if (!controller.signal.aborted) setLoad({ path, revision, value }); },
      (error: unknown) => { if (!controller.signal.aborted) setLoad({ path, revision, error: message(error) }); },
    );
    return () => controller.abort();
  }, [path, revision]);
  return load?.path === path && load.revision === revision ? load : null;
}

export function json(method: string, value: unknown): RequestInit {
  return { method, headers: { "Content-Type": "application/json" }, body: JSON.stringify(value) };
}
