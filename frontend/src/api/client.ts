import { useCallback, useEffect, useState } from 'react';
import type { Catalog, DocumentDetail, DocumentSummary, DuplicateGroup, FieldValue, ReviewAction } from './types';

async function send<T>(path: string, init: RequestInit): Promise<T> {
  let response: Response;
  try {
    response = await fetch(path, init);
  } catch (error) {
    if (init.signal?.aborted) throw error;
    throw new Error('Cannot reach the server.');
  }
  if (!response.ok) {
    const problem = await response.json().catch(() => null);
    throw new Error(problem?.detail ?? `The server returned ${response.status}.`);
  }
  return response.json() as Promise<T>;
}

const get = <T,>(path: string, signal: AbortSignal) => send<T>(path, { signal });

export const api = {
  catalog: (signal: AbortSignal) => get<Catalog>('/api/catalog', signal),
  documents: (signal: AbortSignal) => get<DocumentSummary[]>('/api/documents', signal),
  duplicates: (signal: AbortSignal) => get<{ groups: DuplicateGroup[] }>('/api/duplicates', signal),
  document: (id: string) => (signal: AbortSignal) =>
    get<DocumentDetail>(`/api/documents/${encodeURIComponent(id)}`, signal),
  review: (id: string, caseIndex: number, fieldId: string, action: ReviewAction, value?: FieldValue) =>
    send<DocumentDetail>(
      `/api/documents/${encodeURIComponent(id)}/cases/${caseIndex}/fields/${encodeURIComponent(fieldId)}`,
      { method: 'PATCH', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ action, value }) }),
};

export interface Loaded<T> {
  data?: T;
  error?: string;
  retry: () => void;
}

/** Loads once per key. A newer request cancels the older one, so a slow reply cannot overwrite it. */
export function useLoad<T>(load: (signal: AbortSignal) => Promise<T>, key: string): Loaded<T> {
  const [state, setState] = useState<{ key: string; data?: T; error?: string }>({ key });
  const [round, setRound] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    // a retry keeps what is on screen; a new key starts empty
    setState((previous) => (previous.key === key ? { key, data: previous.data } : { key }));
    load(controller.signal).then(
      (data) => setState({ key, data }),
      (error: Error) => {
        if (!controller.signal.aborted) setState({ key, error: error.message });
      },
    );
    return () => controller.abort();
    // the key, not the function identity, says when to load again
  }, [key, round]);

  const retry = useCallback(() => setRound((n) => n + 1), []);
  // never show the previous key's data while the new one is loading
  return state.key === key ? { data: state.data, error: state.error, retry } : { retry };
}
