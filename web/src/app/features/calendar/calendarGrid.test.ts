import { describe, expect, it } from 'vitest';
import type { CalendarEntryDto, TaskDto } from '../../../data/contract';
import { dayKey, groupByDay, monthMatrix, parseDayKey, rangeOf, shift, visibleChips, weekDays, weekStart } from './calendarGrid';

describe('week', () => {
  it('starts on Monday, including when the anchor is a Sunday', () => {
    expect(dayKey(weekStart(new Date(2026, 10, 18)))).toBe('2026-11-16'); // Wed
    expect(dayKey(weekStart(new Date(2026, 10, 22)))).toBe('2026-11-16'); // Sun
    expect(weekDays(new Date(2026, 10, 18)).map((d) => d.date)).toEqual([16, 17, 18, 19, 20, 21, 22]);
  });

  it('crosses a month edge', () => {
    expect(weekDays(new Date(2026, 11, 31)).map((d) => d.key)).toEqual([
      '2026-12-28',
      '2026-12-29',
      '2026-12-30',
      '2026-12-31',
      '2027-01-01',
      '2027-01-02',
      '2027-01-03',
    ]);
  });
});

describe('month', () => {
  it('is 42 Monday-first cells marking days outside the month', () => {
    const cells = monthMatrix(new Date(2026, 10, 18));
    expect(cells).toHaveLength(42);
    expect(cells[0]!.key).toBe('2026-10-26');
    expect(cells.filter((c) => c.inMonth)).toHaveLength(30);
    expect(cells.find((c) => c.inMonth)!.key).toBe('2026-11-01');
  });

  it('covers the whole matrix in its range', () => {
    const range = rangeOf('month', new Date(2026, 10, 18));
    expect(range.from).toBe(new Date(2026, 9, 26).getTime());
    expect(range.to).toBe(new Date(2026, 11, 7).getTime());
    const week = rangeOf('week', new Date(2026, 10, 18));
    expect(week.to - week.from).toBe(7 * 86_400_000);
  });

  it('steps a month to the 1st so Jan 31 does not skip February', () => {
    expect(dayKey(shift('month', new Date(2027, 0, 31), 1))).toBe('2027-02-01');
    expect(dayKey(shift('week', new Date(2027, 0, 31), -1))).toBe('2027-01-24');
  });
});

describe('days and chips', () => {
  it('parses only real day keys', () => {
    expect(parseDayKey('2026-11-18')?.getDate()).toBe(18);
    expect(parseDayKey('2026-02-30')).toBeNull();
    expect(parseDayKey('tomorrow')).toBeNull();
    expect(parseDayKey(undefined)).toBeNull();
  });

  it('groups entries by local day in time order', () => {
    const entry = (id: string, at: number): CalendarEntryDto => ({ task: { id } as TaskDto, at, isRecurringOccurrence: false });
    const groups = groupByDay([
      entry('late', new Date(2026, 10, 18, 20).getTime()),
      entry('early', new Date(2026, 10, 18, 8).getTime()),
      entry('next', new Date(2026, 10, 19, 9).getTime()),
    ]);
    expect(groups.get('2026-11-18')!.map((e) => e.task.id)).toEqual(['early', 'late']);
    expect(groups.get('2026-11-19')).toHaveLength(1);
  });

  it('keeps one slot for "+N more" when a cell overflows', () => {
    expect(visibleChips(2, 3)).toEqual({ shown: 2, more: 0 });
    expect(visibleChips(3, 3)).toEqual({ shown: 3, more: 0 });
    expect(visibleChips(7, 3)).toEqual({ shown: 2, more: 5 });
  });
});
