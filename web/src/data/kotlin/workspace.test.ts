import { describe, expect, it } from 'vitest';
import {
  NotFoundError,
  calendarView,
  checklistsView,
  inboxView,
  projectView,
  searchTasks,
  taskView,
  todayView,
  usageView,
  type Workspace,
  type WorkspaceChecklist,
  type WorkspaceItem,
} from './workspace';
import { resolveAuthDomain, firebaseOptionsFromEnv } from './firebaseApp';

const NOW = new Date(2026, 11, 11, 12, 0).getTime();
const HOUR = 3_600_000;

function item(id: string, text: string, extra: Partial<WorkspaceItem> = {}): WorkspaceItem {
  return {
    id,
    text,
    checked: false,
    note: null,
    priority: 0,
    weekday: null,
    reminderAt: null,
    repeatRule: null,
    repeatNextAt: null,
    attachments: [],
    templateItemId: null,
    folderId: null,
    ...extra,
  };
}

function list(id: number, name: string, items: WorkspaceItem[], extra: Partial<WorkspaceChecklist> = {}): WorkspaceChecklist {
  return {
    id,
    name,
    isInbox: false,
    position: id,
    viewMode: 'Standard',
    foldersEnabled: false,
    separateCompleted: true,
    autoDeleteCompleted: false,
    reminderAt: null,
    repeatRule: null,
    repeatNextAt: null,
    updatedAt: 0,
    folders: [],
    fills: [{ id: id * 10, name, isDefault: true, createdAt: 0, items }],
    ...extra,
  };
}

const daily = { type: 'DAILY' as const, interval: 1, weekDays: null, endCondition: { kind: 'never' as const }, resetChecks: false };

function workspace(): Workspace {
  return {
    activeReminderCount: 4,
    checklists: [
      list(1, 'Inbox', [
        item('a', 'Overdue call', { reminderAt: NOW - HOUR }),
        item('b', 'Later today', { reminderAt: NOW + HOUR }),
        item('c', 'Next week', { reminderAt: NOW + 7 * 24 * HOUR }),
        item('d', 'Whenever'),
        item('e', 'Done thing', { checked: true }),
      ], { isInbox: true, position: 99 }),
      list(3, 'Trip', [item('t1', 'Passport', { folderId: 'f1' }), item('t2', 'Charger', { checked: true, repeatRule: daily })], {
        position: 2,
        folders: [{ id: 'f1', text: 'Documents' }],
        viewMode: 'Weekly',
      }),
      list(2, 'Groceries', [item('g1', 'Milk'), item('g2', 'Bread', { repeatNextAt: NOW + 2 * HOUR })], { position: 1 }),
    ],
  };
}

describe('workspace projections', () => {
  it('lists checklists Inbox first, then by position, with default-fill counts', () => {
    const lists = checklistsView(workspace());
    expect(lists.map((l) => l.name)).toEqual(['Inbox', 'Groceries', 'Trip']);
    expect(lists[0]).toMatchObject({ isInbox: true, openCount: 4, totalCount: 5 });
    expect(lists[2]).toMatchObject({ openCount: 1, totalCount: 2 });
  });

  it('splits the Inbox into the four sections and keeps every task in stored order', () => {
    const view = inboxView(workspace(), NOW)!;
    expect(view.inboxChecklistId).toBe(1);
    expect(view.sections.map((s) => [s.kind, s.tasks.map((t) => t.id)])).toEqual([
      ['OVERDUE', ['a']],
      ['TODAY', ['b']],
      ['UPCOMING', ['c']],
      ['ANYTIME', ['d']],
    ]);
    expect(view.openCount).toBe(4);
    expect(view.tasks.map((t) => t.id)).toEqual(['a', 'b', 'c', 'd', 'e']);
  });

  it('waits (null) while the Inbox has not been created yet', () => {
    expect(inboxView({ checklists: [list(2, 'Groceries', [])], activeReminderCount: 0 }, NOW)).toBeNull();
  });

  it('builds Today across lists from the next occurrence or the reminder', () => {
    const today = todayView(workspace(), NOW);
    expect(today.overdue.map((t) => t.id)).toEqual(['a']);
    expect(today.today.map((t) => [t.id, t.checklistName])).toEqual([
      ['b', 'Inbox'],
      ['g2', 'Groceries'],
    ]);
  });

  it('puts dated open tasks into the calendar range', () => {
    const entries = calendarView(workspace(), { from: NOW, to: NOW + 3 * HOUR });
    expect(entries.map((e) => e.task.id)).toEqual(['a', 'b', 'g2']);
  });

  it('projects one fill with folder progress', () => {
    const view = projectView(workspace(), 3, null);
    expect(view.folders).toEqual([{ id: 'f1', text: 'Documents', checked: 0, total: 1 }]);
    expect(view.fill).toMatchObject({ id: 30, isDefault: true, checkedCount: 1, totalCount: 2 });
    expect(view.tasks.map((t) => t.folderId)).toEqual(['f1', null]);
  });

  it('reports a deleted checklist, fill or task as not found', () => {
    expect(() => projectView(workspace(), 42, null)).toThrow(NotFoundError);
    expect(() => projectView(workspace(), 3, 999)).toThrow(NotFoundError);
    expect(() => taskView(workspace(), { checklistId: 2, fillId: 20, itemId: 'nope' })).toThrow(NotFoundError);
    expect(taskView(workspace(), { checklistId: 2, fillId: 20, itemId: 'g1' }).text).toBe('Milk');
  });

  it('searches prefix matches first, open before checked, up to the limit', () => {
    const ws = workspace();
    ws.checklists[1]!.fills[0]!.items.push(item('t3', 'Charger cable'));
    expect(searchTasks(ws, ' CHARGER ', 10).map((t) => t.id)).toEqual(['t3', 't2']);
    expect(searchTasks(ws, 'a', 2)).toHaveLength(2);
    expect(searchTasks(ws, '   ', 10)).toEqual([]);
  });

  it('counts usage the way the Kotlin gates do (Inbox excluded from lists)', () => {
    expect(usageView(workspace())).toEqual({ checklistCount: 2, activeReminderCount: 4, weeklyChecklistCount: 1 });
    // The reminder number is Kotlin's: it is passed through, whatever the rows look like.
    expect(usageView({ ...workspace(), activeReminderCount: 7 }).activeReminderCount).toBe(7);
  });
});

describe('Firebase web config', () => {
  it('signs in through the app origin on gisti-ai.com and through Firebase elsewhere', () => {
    expect(resolveAuthDomain('app.gisti-ai.com', undefined)).toBe('app.gisti-ai.com');
    expect(resolveAuthDomain('localhost', undefined)).toBe('aichecklists-40230.firebaseapp.com');
    expect(resolveAuthDomain('evilgisti-ai.com', undefined)).toBe('aichecklists-40230.firebaseapp.com');
    expect(resolveAuthDomain('localhost', 'custom.example')).toBe('custom.example');
  });

  it('refuses to configure Firebase without a key instead of starting half-configured', () => {
    expect(firebaseOptionsFromEnv({} as ImportMetaEnv, 'localhost')).toBeNull();
    expect(
      firebaseOptionsFromEnv({ VITE_FIREBASE_API_KEY: 'k', VITE_FIREBASE_APP_ID: 'a' } as unknown as ImportMetaEnv, 'localhost'),
    ).toMatchObject({ apiKey: 'k', appId: 'a', projectId: 'aichecklists-40230' });
  });
});
