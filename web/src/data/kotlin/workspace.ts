// Projections of the Kotlin workspace snapshot (`GistiWebStore.subscribeWorkspace`,
// shared/facade/WorkspaceJson.kt) onto the contract's list views. Same rules as the mock store, so
// the screens behave the same on both: pure functions, unit-tested in workspace.test.ts.
import type {
  AttachmentDto,
  CalendarEntryDto,
  ChecklistId,
  ChecklistSummaryDto,
  ChecklistViewMode,
  EpochMs,
  FillId,
  FillSummaryDto,
  InboxViewDto,
  ItemId,
  ProjectViewDto,
  ReminderRepeatRuleDto,
  TaskDto,
  TaskRef,
  TodayViewDto,
  UsageDto,
} from '../contract';
import { INBOX_SECTION_ORDER, dueAt, endOfLocalDay, inboxSectionOf, paletteIndex, startOfLocalDay } from '../derive';

export interface WorkspaceItem {
  id: ItemId;
  text: string;
  checked: boolean;
  note: string | null;
  priority: number;
  weekday: number | null;
  reminderAt: EpochMs | null;
  repeatRule: ReminderRepeatRuleDto | null;
  repeatNextAt: EpochMs | null;
  attachments: AttachmentDto[];
  templateItemId: string | null;
  folderId: ItemId | null;
}

export interface WorkspaceFill {
  id: FillId;
  name: string;
  isDefault: boolean;
  createdAt: EpochMs;
  items: WorkspaceItem[];
}

export interface WorkspaceChecklist {
  id: ChecklistId;
  name: string;
  isInbox: boolean;
  position: number;
  viewMode: ChecklistViewMode;
  foldersEnabled: boolean;
  separateCompleted: boolean;
  autoDeleteCompleted: boolean;
  reminderAt: EpochMs | null;
  repeatRule: ReminderRepeatRuleDto | null;
  repeatNextAt: EpochMs | null;
  updatedAt: EpochMs;
  folders: { id: ItemId; text: string }[];
  /** Default fill first (the facade orders them). */
  fills: WorkspaceFill[];
}

export interface Workspace {
  /** Inbox first, then `position`. */
  checklists: WorkspaceChecklist[];
}

/** Thrown by a projection when the entity is gone; the adapter reports `{ kind: 'not_found' }`. */
export class NotFoundError extends Error {
  constructor(what: string) {
    super(`not found: ${what}`);
    this.name = 'NotFoundError';
  }
}

export function checklistOf(ws: Workspace, id: ChecklistId): WorkspaceChecklist {
  const c = ws.checklists.find((x) => x.id === id);
  if (!c) throw new NotFoundError(`checklist ${id}`);
  return c;
}

/** `fillId` null = the default fill. */
export function fillOf(c: WorkspaceChecklist, fillId: FillId | null): WorkspaceFill {
  const f = fillId === null ? (c.fills.find((x) => x.isDefault) ?? c.fills[0]) : c.fills.find((x) => x.id === fillId);
  if (!f) throw new NotFoundError(`fill ${fillId ?? 'default'} of ${c.id}`);
  return f;
}

export function toTask(c: WorkspaceChecklist, f: WorkspaceFill, i: WorkspaceItem): TaskDto {
  return {
    id: i.id,
    checklistId: c.id,
    checklistName: c.name,
    fillId: f.id,
    text: i.text,
    checked: i.checked,
    note: i.note,
    priority: i.priority,
    weekday: i.weekday,
    reminderAt: i.reminderAt,
    repeatRule: i.repeatRule,
    repeatNextAt: i.repeatNextAt,
    attachments: i.attachments,
    templateItemId: i.templateItemId,
    folderId: i.folderId,
  };
}

/** A checklist that has not got its default fill yet (mid-sync) reads as empty, not as an error. */
function defaultItems(c: WorkspaceChecklist): WorkspaceItem[] {
  return (c.fills.find((x) => x.isDefault) ?? c.fills[0])?.items ?? [];
}

export function summaryOf(c: WorkspaceChecklist): ChecklistSummaryDto {
  const items = defaultItems(c);
  return {
    id: c.id,
    name: c.name,
    isInbox: c.isInbox,
    position: c.position,
    viewMode: c.viewMode,
    foldersEnabled: c.foldersEnabled,
    separateCompleted: c.separateCompleted,
    autoDeleteCompleted: c.autoDeleteCompleted,
    reminderAt: c.reminderAt,
    repeatRule: c.repeatRule,
    repeatNextAt: c.repeatNextAt,
    updatedAt: c.updatedAt,
    openCount: items.filter((i) => !i.checked).length,
    totalCount: items.length,
    paletteIndex: paletteIndex(c.id),
  };
}

export function fillSummary(c: WorkspaceChecklist, f: WorkspaceFill): FillSummaryDto {
  return {
    id: f.id,
    checklistId: c.id,
    name: f.name,
    isDefault: f.isDefault,
    createdAt: f.createdAt,
    checkedCount: f.items.filter((i) => i.checked).length,
    totalCount: f.items.length,
  };
}

export function checklistsView(ws: Workspace): ChecklistSummaryDto[] {
  return [...ws.checklists]
    .sort((a, b) => Number(b.isInbox) - Number(a.isInbox) || a.position - b.position)
    .map(summaryOf);
}

export function projectView(ws: Workspace, checklistId: ChecklistId, fillId: FillId | null): ProjectViewDto {
  const c = checklistOf(ws, checklistId);
  const f = fillOf(c, fillId);
  return {
    checklist: summaryOf(c),
    fill: fillSummary(c, f),
    fills: c.fills.map((x) => fillSummary(c, x)),
    folders: c.folders.map((folder) => {
      const inFolder = f.items.filter((i) => i.folderId === folder.id);
      return { id: folder.id, text: folder.text, checked: inFolder.filter((i) => i.checked).length, total: inFolder.length };
    }),
    tasks: f.items.map((i) => toTask(c, f, i)),
  };
}

function allOpenTasks(ws: Workspace): TaskDto[] {
  return ws.checklists.flatMap((c) => {
    if (c.fills.length === 0) return [];
    const f = fillOf(c, null);
    return f.items.filter((i) => !i.checked).map((i) => toTask(c, f, i));
  });
}

/** Null while the Inbox does not exist yet (first boot before `ensureInbox` landed). */
export function inboxView(ws: Workspace, now: EpochMs): InboxViewDto | null {
  const inbox = ws.checklists.find((c) => c.isInbox);
  if (!inbox || inbox.fills.length === 0) return null;
  const fill = fillOf(inbox, null);
  const open = fill.items.filter((i) => !i.checked).map((i) => toTask(inbox, fill, i));
  return {
    inboxChecklistId: inbox.id,
    sections: INBOX_SECTION_ORDER.map((kind) => ({
      kind,
      tasks: open.filter((t) => inboxSectionOf(t, now) === kind).sort((a, b) => (dueAt(a) ?? 0) - (dueAt(b) ?? 0)),
    })),
    openCount: open.length,
    tasks: fill.items.map((i) => toTask(inbox, fill, i)),
  };
}

export function todayView(ws: Workspace, now: EpochMs): TodayViewDto {
  const dated = allOpenTasks(ws)
    .filter((t) => dueAt(t) !== null)
    .sort((a, b) => dueAt(a)! - dueAt(b)!);
  return {
    overdue: dated.filter((t) => dueAt(t)! < now),
    today: dated.filter((t) => dueAt(t)! >= now && dueAt(t)! < endOfLocalDay(now)),
  };
}

/** Next occurrence only (repeat rules are not expanded into the range — mock parity). */
export function calendarView(ws: Workspace, range: { from: EpochMs; to: EpochMs }): CalendarEntryDto[] {
  return allOpenTasks(ws)
    .flatMap((task): CalendarEntryDto[] => {
      const at = dueAt(task);
      if (at === null || at < startOfLocalDay(range.from) || at >= range.to) return [];
      return [{ task, at, isRecurringOccurrence: task.repeatRule !== null }];
    })
    .sort((a, b) => a.at - b.at);
}

export function searchTasks(ws: Workspace, query: string, limit: number): TaskDto[] {
  const needle = query.trim().toLocaleLowerCase();
  if (!needle) return [];
  const found = ws.checklists.flatMap((c) => {
    if (c.fills.length === 0) return [];
    const f = fillOf(c, null);
    return f.items
      .filter((i) => i.text.toLocaleLowerCase().includes(needle))
      .map((i) => ({ task: toTask(c, f, i), starts: i.text.toLocaleLowerCase().startsWith(needle) }));
  });
  // Prefix matches first, then open before checked; stable otherwise.
  found.sort((a, b) => Number(b.starts) - Number(a.starts) || Number(a.task.checked) - Number(b.task.checked));
  return found.slice(0, limit).map((x) => x.task);
}

export function taskView(ws: Workspace, ref: TaskRef): TaskDto {
  const c = checklistOf(ws, ref.checklistId);
  const f = fillOf(c, ref.fillId);
  const i = f.items.find((x) => x.id === ref.itemId);
  if (!i) throw new NotFoundError(`task ${ref.itemId}`);
  return toTask(c, f, i);
}

/** Counted the way the Kotlin gates count (ChecklistLimitGate excludes the Inbox). */
export function usageView(ws: Workspace): UsageDto {
  const lists = ws.checklists.filter((c) => !c.isInbox);
  const items = ws.checklists.flatMap((c) => c.fills.flatMap((f) => f.items));
  return {
    checklistCount: lists.length,
    recurringReminderCount: items.filter((i) => i.repeatRule !== null).length + ws.checklists.filter((c) => c.repeatRule).length,
    weeklyChecklistCount: lists.filter((c) => c.viewMode === 'Weekly').length,
  };
}
