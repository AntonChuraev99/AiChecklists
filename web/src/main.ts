import { GistiChecklistStore, type ChecklistDto } from 'gisti-shared';

// Literal form so Vite detects and bundles the worker (dev + build). It is the wasm app's own
// worker file: same WebWorkerSQLiteDriver protocol, same opfs-sahpool VFS, same OPFS database.
const worker = new Worker(new URL('../../sqlite-wasm-worker/worker.js', import.meta.url), {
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

const statusEl = document.getElementById('status') as HTMLParagraphElement;
const listEl = document.getElementById('list') as HTMLUListElement;

function render(checklists: Array<ChecklistDto>): void {
  listEl.replaceChildren(
    ...checklists.map((checklist) => {
      const li = document.createElement('li');
      li.dataset.id = checklist.id;
      li.textContent = `${checklist.name} — ${checklist.itemCount} items`;
      if (checklist.isInbox) {
        const badge = document.createElement('span');
        badge.className = 'inbox';
        badge.textContent = 'inbox';
        li.append(badge);
      }
      return li;
    }),
  );
  statusEl.textContent = `${checklists.length} checklists (live via subscribeChecklists)`;
}

const store = new GistiChecklistStore(worker);

store
  .listChecklists()
  .then((initial) => {
    console.info('[spike] listChecklists ->', initial.length);
    render(initial);
  })
  .catch((error: unknown) => {
    statusEl.textContent = `listChecklists failed: ${String(error)}`;
    console.error('[spike] listChecklists failed', error);
  });

const unsubscribe = store.subscribeChecklists(render);

addEventListener('pagehide', () => {
  unsubscribe();
  store.close();
  worker.terminate();
});

/** Reads one PRAGMA on the driver's own connection (raw worker protocol, spike-only). */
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

Object.assign(globalThis, { __spikeProbePragma: probePragma });
