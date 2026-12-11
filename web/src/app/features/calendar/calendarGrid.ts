// Pure calendar geometry (DESIGN_SPEC §6.4): a Monday-first week strip and a 6×7 month matrix in
// the browser's zone, the store range for each, and reminders grouped by local day.
import type { CalendarEntryDto, EpochMs } from '../../../data/contract';

export type CalendarView = 'week' | 'month';

/** A local calendar day: `YYYY-MM-DD` key plus its midnight. */
export interface Day {
  key: string;
  start: EpochMs;
  /** 1..31 */
  date: number;
  /** In the month being shown (month view only; always true in week view). */
  inMonth: boolean;
}

const pad = (n: number) => String(n).padStart(2, '0');

export function dayKey(d: Date): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

/** `YYYY-MM-DD` → local midnight; null for anything else. */
export function parseDayKey(key: string | undefined): Date | null {
  const m = key ? /^(\d{4})-(\d{2})-(\d{2})$/.exec(key) : null;
  if (!m) return null;
  const d = new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
  return dayKey(d) === key ? d : null;
}

function day(d: Date, inMonth = true): Day {
  return { key: dayKey(d), start: d.getTime(), date: d.getDate(), inMonth };
}

/** Monday of the week that holds `anchor` (ISO week, v1 calendar grid). */
export function weekStart(anchor: Date): Date {
  const offset = (anchor.getDay() + 6) % 7;
  return new Date(anchor.getFullYear(), anchor.getMonth(), anchor.getDate() - offset);
}

export function weekDays(anchor: Date): Day[] {
  const start = weekStart(anchor);
  return Array.from({ length: 7 }, (_, i) => day(new Date(start.getFullYear(), start.getMonth(), start.getDate() + i)));
}

/** 42 cells, Monday-first, starting on the Monday on or before the 1st. */
export function monthMatrix(anchor: Date): Day[] {
  const first = new Date(anchor.getFullYear(), anchor.getMonth(), 1);
  const start = weekStart(first);
  return Array.from({ length: 42 }, (_, i) => {
    const d = new Date(start.getFullYear(), start.getMonth(), start.getDate() + i);
    return day(d, d.getMonth() === anchor.getMonth());
  });
}

/** The store range for a view: [first cell midnight, day after the last cell). */
export function rangeOf(view: CalendarView, anchor: Date): { from: EpochMs; to: EpochMs } {
  const cells = view === 'week' ? weekDays(anchor) : monthMatrix(anchor);
  const last = new Date(cells[cells.length - 1]!.start);
  return { from: cells[0]!.start, to: new Date(last.getFullYear(), last.getMonth(), last.getDate() + 1).getTime() };
}

/** Moves the anchor one week or one month; a month step lands on the 1st (no Jan 31 → Mar 3). */
export function shift(view: CalendarView, anchor: Date, step: -1 | 1): Date {
  if (view === 'week') return new Date(anchor.getFullYear(), anchor.getMonth(), anchor.getDate() + 7 * step);
  return new Date(anchor.getFullYear(), anchor.getMonth() + step, 1);
}

/** Entries by local day key, each day sorted by time. */
export function groupByDay(entries: CalendarEntryDto[]): Map<string, CalendarEntryDto[]> {
  const out = new Map<string, CalendarEntryDto[]>();
  for (const entry of [...entries].sort((a, b) => a.at - b.at)) {
    const key = dayKey(new Date(entry.at));
    const list = out.get(key);
    if (list) list.push(entry);
    else out.set(key, [entry]);
  }
  return out;
}

/** How many chips a month cell shows before "+N more". */
export function visibleChips(count: number, max: number): { shown: number; more: number } {
  if (count <= max) return { shown: count, more: 0 };
  return { shown: max - 1, more: count - (max - 1) };
}
