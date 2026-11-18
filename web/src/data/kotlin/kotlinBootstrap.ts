// Spike 3.0 bootstrap of the shared Kotlin/JS library, moved here unchanged in behaviour from the
// old `src/main.ts`. NOT imported by the app yet: step 3.3-K turns it into the `kotlin` adapter of
// GistiStore (VITE_DATA_SOURCE=kotlin) — worker + GistiChecklistStore + the TypeScript ports.
//
// The DOM rendering of the spike page is gone; `startKotlinSpike` returns the same store calls the
// page made, so the adapter can lift them.
import { GistiChecklistStore, type ChecklistDto } from 'gisti-shared';

export interface KotlinSpikeHandle {
  store: GistiChecklistStore;
  worker: Worker;
  /** Reads one PRAGMA on the driver's own connection (raw worker protocol, spike diagnostics). */
  probePragma(pragma: string): Promise<unknown>;
  dispose(): void;
}

export function startKotlinSpike(options: {
  onChecklists: (checklists: ChecklistDto[]) => void;
  onError: (error: unknown) => void;
}): KotlinSpikeHandle {
  // Literal form so Vite detects and bundles the worker (dev + build). It is the wasm app's own
  // worker file: same WebWorkerSQLiteDriver protocol, same opfs-sahpool VFS, same OPFS database.
  const worker = new Worker(new URL('../../../../sqlite-wasm-worker/worker.js', import.meta.url), {
    type: 'module',
  });

  const params = new URLSearchParams(location.search);
  const traceSql = params.has('trace-sql');

  // Spike diagnostics only: log the SQL Room sends through the driver (`?trace-sql`), and remember
  // the database id the driver opened so the journal-mode probe can reuse that connection.
  let openedDatabaseId: number | null = null;
  const openRequestIds = new Set<unknown>();
  const originalPostMessage = worker.postMessage.bind(worker);
  worker.postMessage = ((message: unknown, transfer?: Transferable[] | StructuredSerializeOptions) => {
    const data = (message as { id?: unknown; data?: { cmd?: string; sql?: string } }).data;
    if (data?.cmd === 'open') openRequestIds.add((message as { id?: unknown }).id);
    if (traceSql && data?.cmd === 'prepare') console.debug('[spike-sql]', data.sql);
    return originalPostMessage(message, transfer as Transferable[]);
  }) as typeof worker.postMessage;
  worker.addEventListener('message', (event: MessageEvent<{ id?: unknown; data?: { databaseId?: number } }>) => {
    const { id, data } = event.data;
    if (openRequestIds.has(id) && typeof data?.databaseId === 'number') openedDatabaseId = data.databaseId;
  });

  const store = new GistiChecklistStore(worker);

  store
    .listChecklists()
    .then((initial) => {
      console.info('[spike] listChecklists ->', initial.length);
      options.onChecklists(initial);
    })
    .catch((error: unknown) => {
      console.error('[spike] listChecklists failed', error);
      options.onError(error);
    });

  const unsubscribe = store.subscribeChecklists(options.onChecklists);

  function probePragma(pragma: string): Promise<unknown> {
    return new Promise((resolve, reject) => {
      if (openedDatabaseId === null) {
        reject(new Error('database not opened yet'));
        return;
      }
      const prepareId = 900_000 + Math.floor(Math.random() * 1000) * 2;
      const stepId = prepareId + 1;
      const onMessage = (event: MessageEvent<{ id?: number; data?: unknown; error?: string }>) => {
        const { id, data, error } = event.data;
        if (id !== prepareId && id !== stepId) return;
        if (error) {
          worker.removeEventListener('message', onMessage);
          reject(new Error(error));
          return;
        }
        if (id === prepareId) {
          const statementId = (data as { statementId: number }).statementId;
          originalPostMessage({ id: stepId, data: { cmd: 'step', statementId, bindings: [] } });
        } else {
          worker.removeEventListener('message', onMessage);
          resolve((data as { rows: unknown[] }).rows);
        }
      };
      worker.addEventListener('message', onMessage);
      originalPostMessage({
        id: prepareId,
        data: { cmd: 'prepare', databaseId: openedDatabaseId, sql: `PRAGMA ${pragma}` },
      });
    });
  }

  const dispose = () => {
    unsubscribe();
    store.close();
    worker.terminate();
  };
  addEventListener('pagehide', dispose);
  Object.assign(globalThis, { __spikeProbePragma: probePragma });

  return { store, worker, probePragma, dispose };
}
