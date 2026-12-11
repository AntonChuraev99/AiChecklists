import { describe, expect, it } from 'vitest';
import type { TaskDto } from '../../../data/contract';
import { repeatRuleOf } from '../../lib/dates';
import { projectInbox, type InboxDisplay } from './projectInbox';

const NOW = Date.UTC(2026, 10, 18, 9, 0);
const HOUR = 3_600_000;

function task(id: string, extra: Partial<TaskDto> = {}): TaskDto {
  return {
    id,
    checklistId: 1,
    checklistName: 'Inbox',
    fillId: 101,
    text: id,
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

const display = (over: Partial<InboxDisplay> = {}): InboxDisplay => ({ sort: 'MANUAL', showCompleted: true, groupByDate: true, ...over });
const ids = (sections: ReturnType<typeof projectInbox>) => sections.map((s) => [s.kind, s.tasks.map((t) => t.id)]);

describe('projectInbox', () => {
  const tasks = [
    task('b-anytime'),
    task('later', { reminderAt: NOW + 30 * HOUR }),
    task('soon', { reminderAt: NOW + 2 * HOUR }),
    task('late', { reminderAt: NOW - HOUR }),
    task('a-anytime', { priority: 1 }),
    task('done', { checked: true }),
  ];

  it('groups by date in render order, dated groups by time, Anytime in incoming order', () => {
    expect(ids(projectInbox(tasks, display(), NOW, 'UTC'))).toEqual([
      ['OVERDUE', ['late']],
      ['TODAY', ['soon']],
      ['UPCOMING', ['later']],
      ['ANYTIME', ['b-anytime', 'a-anytime', 'done']],
    ]);
  });

  it('hides completed tasks when asked, and counts only open ones', () => {
    const sections = projectInbox(tasks, display({ showCompleted: false }), NOW, 'UTC');
    expect(sections.at(-1)!.tasks.map((t) => t.id)).toEqual(['b-anytime', 'a-anytime']);
    expect(projectInbox(tasks, display(), NOW, 'UTC').at(-1)!.openCount).toBe(2);
  });

  it('draws no headings with fewer than two non-empty groups — even when all are dated', () => {
    const allOverdue = [task('x', { reminderAt: NOW - HOUR }), task('y', { reminderAt: NOW - 2 * HOUR })];
    expect(ids(projectInbox(allOverdue, display(), NOW, 'UTC'))).toEqual([[null, ['x', 'y']]]);
  });

  it('returns one unheaded run in manual order with grouping off', () => {
    expect(ids(projectInbox(tasks, display({ groupByDate: false }), NOW, 'UTC'))).toEqual([
      [null, ['b-anytime', 'later', 'soon', 'late', 'a-anytime', 'done']],
    ]);
  });

  it('sorts by name case-insensitively and by importance, both stable', () => {
    const named = [task('b', { text: 'beta' }), task('A', { text: 'Alpha' }), task('a2', { text: 'alpha' })];
    expect(ids(projectInbox(named, display({ sort: 'NAME', groupByDate: false }), NOW))).toEqual([[null, ['A', 'a2', 'b']]]);
    expect(ids(projectInbox(tasks, display({ sort: 'PRIORITY', groupByDate: false }), NOW))[0]![1]![0]).toBe('a-anytime');
  });

  it('files a repeat under its next occurrence, and a repeat without one under Upcoming', () => {
    const rule = repeatRuleOf('daily', null);
    const sections = projectInbox(
      [task('r-now', { repeatRule: rule, reminderAt: NOW - 48 * HOUR, repeatNextAt: NOW + HOUR }), task('r-none', { repeatRule: rule }), task('plain')],
      display(),
      NOW,
      'UTC',
    );
    expect(ids(sections)).toEqual([
      ['TODAY', ['r-now']],
      ['UPCOMING', ['r-none']],
      ['ANYTIME', ['plain']],
    ]);
  });
});
