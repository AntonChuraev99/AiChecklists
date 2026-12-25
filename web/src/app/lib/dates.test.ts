import { describe, expect, it } from 'vitest';
import { en } from '../../generated/i18n';
import {
  dayNumber,
  formatDueLabel,
  formatRepeatRule,
  fromLocalInputValue,
  presetOf,
  repeatRuleOf,
  REPEAT_PRESETS,
  taskDueAt,
  toLocalInputValue,
  type DateContext,
} from './dates';
import { displayDomain, extractUrls } from './links';

// Wed 2026-11-18 09:00 UTC
const NOW = Date.UTC(2026, 10, 18, 9, 0);
const HOUR = 3_600_000;
const ctx: DateContext = { locale: 'en-GB', now: NOW, timeZone: 'UTC' };

describe('formatDueLabel', () => {
  it('shows only the time for today', () => {
    expect(formatDueLabel(NOW + 2 * HOUR + 30 * 60_000, ctx)).toBe('11:30');
  });

  it('names yesterday and tomorrow through Intl, capitalised', () => {
    expect(formatDueLabel(NOW - 16 * HOUR, ctx)).toBe('Yesterday 17:00');
    expect(formatDueLabel(NOW + 24 * HOUR, ctx)).toBe('Tomorrow 09:00');
  });

  it('uses the weekday within the coming week and the date beyond it', () => {
    expect(formatDueLabel(NOW + 2 * 24 * HOUR + HOUR, ctx)).toBe('Fri 10:00');
    expect(formatDueLabel(NOW + 9 * 24 * HOUR, ctx)).toBe('27 Nov 09:00');
    expect(formatDueLabel(Date.UTC(2027, 0, 5, 8, 0), ctx)).toBe('5 Jan 2027 08:00');
  });

  it('counts calendar days in the given zone, not 24-hour spans', () => {
    // 23:30 UTC on the 18th is already the 19th in Kolkata (+5:30).
    const late = Date.UTC(2026, 10, 18, 23, 30);
    expect(dayNumber(late, 'UTC') - dayNumber(NOW, 'UTC')).toBe(0);
    expect(dayNumber(late, 'Asia/Kolkata') - dayNumber(NOW, 'Asia/Kolkata')).toBe(1);
  });
});

describe('taskDueAt', () => {
  it('prefers the next occurrence of a repeat over the one-shot reminder', () => {
    const rule = repeatRuleOf('daily', null);
    expect(taskDueAt({ reminderAt: 1, repeatRule: rule, repeatNextAt: 5 })).toBe(5);
    expect(taskDueAt({ reminderAt: 1, repeatRule: null, repeatNextAt: 5 })).toBe(1);
  });
});

describe('repeat rules', () => {
  it('formats every preset through i18n', () => {
    expect(REPEAT_PRESETS.map((p) => formatRepeatRule(repeatRuleOf(p, null), en))).toEqual([
      'Every day',
      'Mon–Fri',
      'Every week',
      'Every 2 weeks',
      'Every month',
      'Every 3 months',
      'Every year',
    ]);
    expect(formatRepeatRule({ ...repeatRuleOf('daily', null), interval: 3 }, en)).toBe('Every 3 days');
    expect(formatRepeatRule(null, en)).toBeNull();
  });

  it('round-trips each preset, and reports a custom rule as no preset', () => {
    for (const p of REPEAT_PRESETS) expect(presetOf(repeatRuleOf(p, null))).toBe(p);
    expect(presetOf({ ...repeatRuleOf('weekly', null), weekDays: [1, 3] })).toBeNull();
    expect(presetOf({ ...repeatRuleOf('daily', null), interval: 4 })).toBeNull();
  });

  it('keeps the end condition and reset flag of the rule it replaces', () => {
    const previous = { ...repeatRuleOf('daily', null), endCondition: { kind: 'after_count' as const, maxCount: 4 }, resetChecks: false };
    const next = repeatRuleOf('monthly', previous);
    expect(next.endCondition).toEqual({ kind: 'after_count', maxCount: 4 });
    expect(next.resetChecks).toBe(false);
  });
});

describe('datetime-local values', () => {
  it('round-trips an instant at minute precision', () => {
    const ms = new Date(2026, 10, 18, 20, 15).getTime();
    expect(toLocalInputValue(ms)).toBe('2026-11-18T20:15');
    expect(fromLocalInputValue('2026-11-18T20:15')).toBe(ms);
    expect(fromLocalInputValue('')).toBeNull();
  });
});

describe('links', () => {
  it('finds URLs in text and note, strips trailing punctuation, dedupes', () => {
    expect(extractUrls('See https://example.com/a.', 'and https://example.com/a or http://x.org/b?c=1')).toEqual([
      'https://example.com/a',
      'http://x.org/b?c=1',
    ]);
    expect(extractUrls(null, '')).toEqual([]);
  });

  it('shows the bare domain', () => {
    expect(displayDomain('https://www.example.com/recipes/1')).toBe('example.com');
    expect(displayDomain('not a url')).toBe('not a url');
  });
});
