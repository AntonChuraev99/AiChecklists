// The Inbox Display options as a pure projection — the web twin of
// InboxViewModel.applyDisplayOptions (hide completed, then sort) and InboxSections.sectionInboxTasks
// (group by date, headings only when two or more groups are non-empty). Nothing here writes back.

import type { EpochMs, InboxSectionKind, SettingsDto, TaskDto } from '../../../data/contract';
import { dayNumber, taskDueAt } from '../../lib/dates';

export type InboxDisplay = SettingsDto['inboxDisplay'];

export interface InboxRenderSection {
  /** null = one unheaded run (grouping off, or fewer than two non-empty groups). */
  kind: InboxSectionKind | null;
  tasks: TaskDto[];
  openCount: number;
}

const KIND_ORDER: readonly InboxSectionKind[] = ['OVERDUE', 'TODAY', 'UPCOMING', 'ANYTIME'];
const MIN_SECTIONS_FOR_HEADERS = 2;

/** Stable sort (Array.prototype.sort is stable since ES2019), like Kotlin's sortedBy. */
function sortTasks(tasks: TaskDto[], sort: InboxDisplay['sort']): TaskDto[] {
  switch (sort) {
    case 'MANUAL':
      return tasks;
    case 'NAME':
      // Case-insensitive, compared by code unit like Kotlin String.compareTo.
      return [...tasks].sort((a, b) => {
        const x = a.text.toLowerCase();
        const y = b.text.toLowerCase();
        return x < y ? -1 : x > y ? 1 : 0;
      });
    case 'PRIORITY':
      return [...tasks].sort((a, b) => b.priority - a.priority);
  }
}

export function inboxSectionKind(task: TaskDto, now: EpochMs, timeZone?: string): InboxSectionKind {
  if (task.reminderAt === null && task.repeatRule === null) return 'ANYTIME';
  const due = taskDueAt(task);
  // A repeat whose next occurrence is unknown was still scheduled by the user → Upcoming.
  if (due === null) return 'UPCOMING';
  if (due < now) return 'OVERDUE';
  return dayNumber(due, timeZone) === dayNumber(now, timeZone) ? 'TODAY' : 'UPCOMING';
}

const openOf = (tasks: TaskDto[]) => tasks.filter((t) => !t.checked).length;

export function projectInbox(tasks: TaskDto[], display: InboxDisplay, now: EpochMs, timeZone?: string): InboxRenderSection[] {
  const visible = display.showCompleted ? tasks : tasks.filter((t) => !t.checked);
  const ordered = sortTasks(visible, display.sort);
  const flat: InboxRenderSection[] = [{ kind: null, tasks: ordered, openCount: openOf(ordered) }];
  if (!display.groupByDate || ordered.length === 0) return flat;

  const buckets = new Map<InboxSectionKind, TaskDto[]>();
  for (const task of ordered) {
    const kind = inboxSectionKind(task, now, timeZone);
    buckets.set(kind, [...(buckets.get(kind) ?? []), task]);
  }
  const present = KIND_ORDER.filter((k) => (buckets.get(k)?.length ?? 0) > 0);
  if (present.length < MIN_SECTIONS_FOR_HEADERS) return flat;

  return present.map((kind) => {
    const bucket = buckets.get(kind)!;
    const sorted = kind === 'ANYTIME' ? bucket : [...bucket].sort((a, b) => (taskDueAt(a) ?? Infinity) - (taskDueAt(b) ?? Infinity));
    return { kind, tasks: sorted, openCount: openOf(sorted) };
  });
}
