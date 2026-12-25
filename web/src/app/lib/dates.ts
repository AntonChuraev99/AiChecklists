// Date and repeat formatting for task meta, the details panel and the reminder editor.
// Every function takes the clock, the locale and (optionally) the time zone, so tests pin them and
// no copy is hard-coded: day words come from Intl.RelativeTimeFormat, repeat words from i18n.

import type { EpochMs, ReminderRepeatRuleDto } from '../../data/contract';
import type { Messages } from '../../generated/i18n';

export interface DateContext {
  /** BCP 47 tag for Intl (e.g. `en-GB`, `hi-IN`). */
  locale: string;
  now: EpochMs;
  /** IANA zone; undefined = the browser's zone. */
  timeZone?: string;
}

const DAY_MS = 86_400_000;

const formatters = new Map<string, Intl.DateTimeFormat>();
function dtf(locale: string, timeZone: string | undefined, options: Intl.DateTimeFormatOptions): Intl.DateTimeFormat {
  const key = `${locale}|${timeZone ?? ''}|${JSON.stringify(options)}`;
  let f = formatters.get(key);
  if (!f) {
    f = new Intl.DateTimeFormat(locale, { ...options, timeZone });
    formatters.set(key, f);
  }
  return f;
}

/** Calendar-day number of an instant in a zone (days since the epoch), DST-safe. */
export function dayNumber(ms: EpochMs, timeZone?: string): number {
  const parts = dtf('en-US', timeZone, { year: 'numeric', month: 'numeric', day: 'numeric' }).formatToParts(ms);
  const get = (type: string) => Number(parts.find((p) => p.type === type)?.value);
  return Math.round(Date.UTC(get('year'), get('month') - 1, get('day')) / DAY_MS);
}

export function formatTime(ms: EpochMs, ctx: DateContext): string {
  return dtf(ctx.locale, ctx.timeZone, { hour: '2-digit', minute: '2-digit' }).format(ms);
}

function capitalize(text: string, locale: string): string {
  return text.charAt(0).toLocaleUpperCase(locale) + text.slice(1);
}

/**
 * Short due label for a task row: `11:30` today, `Yesterday 17:00` / `Tomorrow 09:00`, a weekday
 * within the coming week (`Fri 10:00`), else `Nov 14 15:00` (with the year when it differs).
 */
export function formatDueLabel(due: EpochMs, ctx: DateContext): string {
  const diff = dayNumber(due, ctx.timeZone) - dayNumber(ctx.now, ctx.timeZone);
  const time = formatTime(due, ctx);
  if (diff === 0) return time;
  if (diff === 1 || diff === -1) {
    const word = new Intl.RelativeTimeFormat(ctx.locale, { numeric: 'auto' }).format(diff, 'day');
    return `${capitalize(word, ctx.locale)} ${time}`;
  }
  if (diff > 1 && diff < 7) return `${dtf(ctx.locale, ctx.timeZone, { weekday: 'short' }).format(due)} ${time}`;
  const sameYear =
    dtf('en-US', ctx.timeZone, { year: 'numeric' }).format(due) === dtf('en-US', ctx.timeZone, { year: 'numeric' }).format(ctx.now);
  const date = dtf(ctx.locale, ctx.timeZone, sameYear ? { month: 'short', day: 'numeric' } : { year: 'numeric', month: 'short', day: 'numeric' });
  return `${date.format(due)} ${time}`;
}

/** Full date and time for the details panel: `Mon, Nov 9, 20:00`. */
export function formatFullDateTime(ms: EpochMs, ctx: DateContext): string {
  return dtf(ctx.locale, ctx.timeZone, {
    weekday: 'short',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(ms);
}

/** The instant a task is due — a repeat rule's next occurrence outranks a one-shot (InboxSections.kt). */
export function taskDueAt(task: { reminderAt: EpochMs | null; repeatRule: unknown; repeatNextAt: EpochMs | null }): EpochMs | null {
  return task.repeatRule !== null ? task.repeatNextAt : task.reminderAt;
}

/** One line for a repeat rule ("Every day", "Every 3 days", "Mon–Fri"…), or null for none. */
export function formatRepeatRule(rule: ReminderRepeatRuleDto | null, t: Messages): string | null {
  if (!rule) return null;
  const n = Math.max(1, rule.interval);
  switch (rule.type) {
    case 'DAILY':
      return n === 1 ? t.reminder_repeat_summary_daily() : t.reminder_repeat_summary_every_n_days(n);
    case 'WEEKLY':
      if (isWeekdays(rule.weekDays) && n === 1) return t.reminder_repeat_summary_weekdays();
      if (n === 1) return t.reminder_repeat_summary_weekly();
      if (n === 2) return t.reminder_repeat_summary_biweekly();
      return t.reminder_repeat_summary_every_n_weeks(n);
    case 'MONTHLY':
      if (n === 1) return t.reminder_repeat_summary_monthly();
      if (n === 3) return t.reminder_repeat_summary_quarterly();
      return t.reminder_repeat_summary_every_n_months(n);
    case 'YEARLY':
      return n === 1 ? t.reminder_repeat_summary_yearly() : t.reminder_repeat_summary_every_n_years(n);
  }
}

const WEEKDAYS = [1, 2, 3, 4, 5];
function isWeekdays(days: number[] | null): boolean {
  return days !== null && days.length === 5 && WEEKDAYS.every((d) => days.includes(d));
}

/** The presets the Repeat picker offers — the v1 ReminderRepeatRule set, expressed in the DTO. */
export const REPEAT_PRESETS = ['daily', 'weekdays', 'weekly', 'biweekly', 'monthly', 'quarterly', 'yearly'] as const;
export type RepeatPreset = (typeof REPEAT_PRESETS)[number];

export function repeatRuleOf(preset: RepeatPreset, previous: ReminderRepeatRuleDto | null): ReminderRepeatRuleDto {
  const base = {
    endCondition: previous?.endCondition ?? { kind: 'never' as const },
    resetChecks: previous?.resetChecks ?? true,
    weekDays: null,
  };
  switch (preset) {
    case 'daily':
      return { ...base, type: 'DAILY', interval: 1 };
    case 'weekdays':
      return { ...base, type: 'WEEKLY', interval: 1, weekDays: [...WEEKDAYS] };
    case 'weekly':
      return { ...base, type: 'WEEKLY', interval: 1 };
    case 'biweekly':
      return { ...base, type: 'WEEKLY', interval: 2 };
    case 'monthly':
      return { ...base, type: 'MONTHLY', interval: 1 };
    case 'quarterly':
      return { ...base, type: 'MONTHLY', interval: 3 };
    case 'yearly':
      return { ...base, type: 'YEARLY', interval: 1 };
  }
}

/** The preset a rule matches, or null when it is a custom rule the picker shows as-is. */
export function presetOf(rule: ReminderRepeatRuleDto | null): RepeatPreset | null {
  if (!rule) return null;
  const hasDays = rule.weekDays !== null && rule.weekDays.length > 0;
  switch (rule.type) {
    case 'DAILY':
      return rule.interval === 1 ? 'daily' : null;
    case 'WEEKLY':
      if (hasDays) return isWeekdays(rule.weekDays) && rule.interval === 1 ? 'weekdays' : null;
      return rule.interval === 1 ? 'weekly' : rule.interval === 2 ? 'biweekly' : null;
    case 'MONTHLY':
      return rule.interval === 1 ? 'monthly' : rule.interval === 3 ? 'quarterly' : null;
    case 'YEARLY':
      return rule.interval === 1 ? 'yearly' : null;
  }
}

/** `<input type="datetime-local">` value for an instant, in the browser's zone. */
export function toLocalInputValue(ms: EpochMs): string {
  const d = new Date(ms);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

/** Parses a datetime-local value (browser zone); null when empty or invalid. */
export function fromLocalInputValue(value: string): EpochMs | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(value);
  if (!m) return null;
  const [, y, mo, d, h, mi] = m.map(Number) as [number, number, number, number, number, number];
  const ms = new Date(y, mo - 1, d, h, mi).getTime();
  return Number.isNaN(ms) ? null : ms;
}

/** Quick reminder chips (v1 item-create chips): in one hour, tomorrow 09:00, today/tomorrow 19:00. */
export function quickReminder(kind: 'in_one_hour' | 'tomorrow_morning' | 'tomorrow_evening', now: EpochMs): EpochMs {
  const d = new Date(now);
  switch (kind) {
    case 'in_one_hour':
      return now + 3_600_000;
    case 'tomorrow_morning':
      return new Date(d.getFullYear(), d.getMonth(), d.getDate() + 1, 9, 0).getTime();
    case 'tomorrow_evening':
      return new Date(d.getFullYear(), d.getMonth(), d.getDate() + 1, 19, 0).getTime();
  }
}
