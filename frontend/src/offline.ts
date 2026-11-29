import { api, ApiError } from './api';
import type { Language } from './i18n';
import type { Operation, Selection, Source, VoiceSession } from './types';

export type Queued = ({ id: string; scope: string; failed?: string; created: number }) & (
  { kind: 'interpret'; transcript: string; language: Language; source: Source; uncertain: boolean; session_id?: string } |
  { kind: 'confirm'; operations: Selection[] }
);
export type QueueResult = { job: Queued; session?: VoiceSession; operations?: Operation[] };
const db = new Promise<IDBDatabase>((resolve, reject) => {
  const request = indexedDB.open('kadaimind-offline', 1);
  request.onupgradeneeded = () => request.result.createObjectStore('queue', { keyPath: 'id' });
  request.onsuccess = () => resolve(request.result);
  request.onerror = () => reject(request.error);
});
void db.catch(() => undefined);

async function useStore<T>(mode: IDBTransactionMode, action: (store: IDBObjectStore) => IDBRequest<T>) {
  const database = await db;
  return new Promise<T>((resolve, reject) => {
    const tx = database.transaction('queue', mode);
    const request = action(tx.objectStore('queue'));
    tx.oncomplete = () => resolve(request.result);
    tx.onerror = () => reject(tx.error);
    tx.onabort = () => reject(tx.error || new Error('Offline storage was interrupted.'));
  });
}

export const enqueue = (job: Queued) => useStore('readwrite', store => store.put(job));
export const removeJob = (id: string) => useStore('readwrite', store => store.delete(id));
export async function getQueue(scope: string) {
  return (await useStore<Queued[]>('readonly', store => store.getAll()))
    .filter(job => job.scope === scope).sort((a, b) => a.created - b.created);
}

async function flush(scope: string, notify: (result: QueueResult) => void) {
  const jobs = await getQueue(scope);
  for (const job of jobs) {
    if (!navigator.onLine || job.failed) continue;
    try {
      if (job.kind === 'interpret') {
        const session = await api<VoiceSession>('/voice/interpret', 'POST', {
          request_id: job.id, transcript: job.transcript, language: job.language, source: job.source,
          uncertain: job.uncertain, session_id: job.session_id, converse: job.source!=='demo',
        }, scope, 66000);
        await removeJob(job.id);
        notify({ job, session });
      } else {
        const result = await api<{ operations: Operation[] }>('/voice/confirm', 'POST', { operations: job.operations }, scope);
        await removeJob(job.id);
        notify({ job, operations: result.operations });
      }
    } catch (error) {
      if (!(error instanceof ApiError) || error.status >= 500 || error.status === 401) break;
      await enqueue({ ...job, failed: error.message });
    }
  }
}

let active: Promise<void> | undefined;
export function syncQueue(scope: string, notify: (result: QueueResult) => void) {
  if (active) return active;
  const task = () => flush(scope, notify);
  active = (navigator.locks ? navigator.locks.request('kadaimind-sync-' + scope, async () => { await task(); }).then(() => undefined) : task())
    .finally(() => { active = undefined; });
  return active;
}
