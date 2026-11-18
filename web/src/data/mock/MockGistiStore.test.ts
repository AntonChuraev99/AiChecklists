import { describe, expect, it } from 'vitest';
import type { InboxViewDto, ProjectViewDto, StoreError, TaskRef, UsageDto } from '../contract';
import { MockGistiStore } from './MockGistiStore';
import { DEFAULT_MOCK_NOW } from './seed';

/** First value a stream emits (mock streams emit synchronously on subscribe). */
function first<T>(subscribe: (onValue: (v: T) => void, onError: (e: StoreError) => void) => () => void): T {
  let value: T | undefined;
  const unsubscribe = subscribe(
    (v) => {
      value = v;
    },
    (e) => {
      throw new Error(`stream error: ${e.kind}`);
    },
  );
  unsubscribe();
  if (value === undefined) throw new Error('stream did not emit');
  return value;
}

describe('MockGistiStore', () => {
  it('is deterministic for the same clock', () => {
    const a = new MockGistiStore();
    const b = new MockGistiStore();
    expect(first<InboxViewDto>((v, e) => a.subscribeInbox(v, e))).toEqual(first<InboxViewDto>((v, e) => b.subscribeInbox(v, e)));
  });

  it('splits the Inbox into the four sections, open tasks only', () => {
    const store = new MockGistiStore({ now: () => DEFAULT_MOCK_NOW });
    const inbox = first<InboxViewDto>((v, e) => store.subscribeInbox(v, e));
    expect(inbox.sections.map((s) => s.kind)).toEqual(['OVERDUE', 'TODAY', 'UPCOMING', 'ANYTIME']);
    expect(inbox.sections.flatMap((s) => s.tasks).every((t) => !t.checked)).toBe(true);
    expect(inbox.sections.find((s) => s.kind === 'OVERDUE')!.tasks.map((t) => t.text)).toEqual(['Renew passport']);
    expect(inbox.openCount).toBe(6);
  });

  it('re-emits after a command and undoes it', async () => {
    const store = new MockGistiStore();
    const seen: InboxViewDto[] = [];
    const unsubscribe = store.subscribeInbox((v) => seen.push(v), () => {});
    const task = seen[0]!.sections.find((s) => s.kind === 'ANYTIME')!.tasks[0]!;
    const ref: TaskRef = { checklistId: task.checklistId, fillId: task.fillId, itemId: task.id };
    const result = await store.setTaskChecked(ref, true);
    expect(seen.at(-1)!.openCount).toBe(5);
    if (!result.ok) throw new Error('setTaskChecked failed');
    await store.undo(result.value);
    expect(seen.at(-1)!.openCount).toBe(6);
    unsubscribe();
  });

  it('refuses the 6th free checklist with a typed limit result, not a string', async () => {
    const store = new MockGistiStore({ scenario: 'free_limit' });
    expect(first<UsageDto>((v, e) => store.subscribeUsage(v, e)).checklistCount).toBe(5);
    expect(await store.createChecklist('One more')).toEqual({ ok: false, reason: 'free_checklist_limit', limit: 5 });
  });

  it('lets a premium user past the free limit', async () => {
    const store = new MockGistiStore({ scenario: 'premium' });
    await store.createChecklist('Extra');
    const result = await store.createChecklist('Another');
    expect(result.ok).toBe(true);
  });

  it('delivers the error scenario through onError, never as a value', async () => {
    const store = new MockGistiStore({ scenario: 'error' });
    const errors: StoreError[] = [];
    store.subscribeInbox(
      () => {
        throw new Error('must not emit a value');
      },
      (e) => errors.push(e),
    );
    await Promise.resolve();
    expect(errors).toEqual([{ kind: 'storage_unavailable', detail: 'mock scenario' }]);
    expect(await store.createChecklist('x')).toEqual({ ok: false, reason: 'error', error: { kind: 'storage_unavailable' } });
  });

  it('reports a deleted task as not_found on its stream', async () => {
    const store = new MockGistiStore();
    const ref: TaskRef = { checklistId: 1, fillId: 101, itemId: 'in-5' };
    const errors: StoreError[] = [];
    store.subscribeTask(ref, () => {}, (e) => errors.push(e));
    await store.deleteTask(ref);
    expect(errors).toEqual([{ kind: 'not_found' }]);
  });

  it('builds the project view with folder progress and fills', () => {
    const store = new MockGistiStore();
    const view = first<ProjectViewDto>((v, e) => store.subscribeProject(2, null, v, e));
    expect(view.fills.map((f) => f.name)).toEqual(['Business Trip', 'Delhi · Nov 11']);
    expect(view.folders.find((f) => f.id === 'f-docs')).toEqual({ id: 'f-docs', text: 'Documents', checked: 1, total: 3 });
  });

  it('charges Create with AI and refuses it without credits', async () => {
    const store = new MockGistiStore();
    const steps: string[] = [];
    const created = await store.createWithAi(
      { source: 'text', text: 'pack for Delhi' },
      { kind: 'new_checklist' },
      (s) => steps.push(s),
      new AbortController().signal,
    );
    expect(created.ok).toBe(true);
    expect(steps).toEqual(['uploading', 'reading', 'building']);
    const broke = new MockGistiStore({ scenario: 'free_limit' });
    expect(
      await broke.createWithAi({ source: 'text', text: 'x' }, { kind: 'inbox' }, () => {}, new AbortController().signal),
    ).toEqual({ ok: false, reason: 'insufficient_credits', required: 20, available: 0 });
  });
});
