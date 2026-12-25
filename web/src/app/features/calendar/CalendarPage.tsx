// Calendar (DESIGN_SPEC §6.4) — a Premium feature (v1 CalendarScreen). Free users get the upsell.
// Week: seven day columns ≥ 1024, an agenda list below. Month: a 6×7 grid with reminder chips
// (dots on compact) and the picked day's list under it. `?view=week|month&date=YYYY-MM-DD` keeps
// the place; /calendar/t/$taskId opens the details panel.
import { useNavigate, useParams, useSearch } from '@tanstack/react-router';
import { useMemo } from 'react';
import type { CalendarEntryDto } from '../../../data/contract';
import { useRetryableFlow, useSession, valueOf } from '../../data/hooks';
import { PageLayout } from '../../layout/PageLayout';
import { useShell } from '../../layout/ShellContext';
import { atLeast, useWindowClass } from '../../layout/useWindowClass';
import { formatTime } from '../../lib/dates';
import { useNow } from '../../lib/useNow';
import { useLocale } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { useOverlays } from '../../routing/overlays';
import { cx } from '../../ui/cx';
import { CalendarIcon, ChevronRightIcon } from '../../ui/icons';
import { errorMessage } from '../../ui/notices';
import { Button, EmptyState, IconButton, InlineNotice, Sheet, SkeletonPlate, TaskList } from '../../ui/primitives';
import { TaskDetailsPanel } from '../details/TaskDetailsPanel';
import { TaskRow, intlLocaleOf } from '../tasks/TaskRow';
import { useTaskCompletion } from '../tasks/useTaskCompletion';
import { dayKey, groupByDay, monthMatrix, parseDayKey, rangeOf, shift, visibleChips, weekDays, type CalendarView, type Day } from './calendarGrid';

export function CalendarPage() {
  const { t } = useLocale();
  const session = valueOf(useSession());
  if (!session) {
    return (
      <PageLayout>
        <SkeletonPlate rows={3} label={t.web_loading()} />
      </PageLayout>
    );
  }
  return session.isPremium ? <CalendarView /> : <CalendarUpsell />;
}

function CalendarUpsell() {
  const { t } = useLocale();
  const { openUpgrade } = useOverlays();
  return (
    <PageLayout>
      <h1 className="mb-5 text-headline-large text-on-surface">{t.calendar_title()}</h1>
      <EmptyState icon={<CalendarIcon size={40} />} title={t.web_calendar_premium_title()} body={t.web_calendar_premium_body()}>
        <Button variant="primary" onClick={() => openUpgrade('calendar')}>
          {t.limit_upgrade()}
        </Button>
      </EmptyState>
    </PageLayout>
  );
}

function CalendarView() {
  const { t, locale } = useLocale();
  const store = useStore();
  const shell = useShell();
  const navigate = useNavigate();
  const now = useNow();
  const windowClass = useWindowClass();
  const wide = atLeast(windowClass, 'expanded');
  const { taskId } = useParams({ strict: false });
  const search = useSearch({ strict: false }) as { view?: CalendarView; date?: string };
  const view: CalendarView = search.view ?? 'week';
  const todayKey = dayKey(new Date(now));
  const anchor = parseDayKey(search.date) ?? parseDayKey(todayKey)!;
  const anchorKey = dayKey(anchor);
  const range = rangeOf(view, anchor);
  const intl = intlLocaleOf(locale);

  const [entries, retry] = useRetryableFlow<CalendarEntryDto[]>(
    () => (onValue, onError) => store.subscribeCalendar(range, onValue, onError),
    [store, range.from, range.to],
  );
  const byDay = useMemo(() => (entries.status === 'ready' ? groupByDay(entries.value) : new Map<string, CalendarEntryDto[]>()), [entries]);
  const completion = useTaskCompletion(false);

  const go = (next: { view?: CalendarView; date?: string }, replace = false) =>
    void navigate({ to: '/calendar', search: { view: next.view ?? view, date: next.date ?? anchorKey }, replace });
  const linkSearch = { view, date: anchorKey };

  const selectedEntry = taskId && entries.status === 'ready' ? entries.value.find((e) => e.task.id === taskId) : undefined;
  const panelRef = selectedEntry
    ? { checklistId: selectedEntry.task.checklistId, fillId: selectedEntry.task.fillId, itemId: selectedEntry.task.id }
    : null;
  const docked = wide && !shell.chatDocked;
  const closePanel = () => go({});
  const panel = <TaskDetailsPanel taskRef={panelRef} docked={docked} onClose={closePanel} folders={[]} onGone={closePanel} />;

  const title =
    view === 'month'
      ? new Intl.DateTimeFormat(intl, { month: 'long', year: 'numeric' }).format(anchor)
      : formatWeekRange(weekDays(anchor), intl);
  const weekdayNames = weekDays(anchor).map((d) => new Intl.DateTimeFormat(intl, { weekday: 'short' }).format(d.start));

  const rowsFor = (key: string) => byDay.get(key) ?? [];
  const entryRow = (entry: CalendarEntryDto) => (
    <TaskRow
      key={`${entry.task.checklistId}-${entry.task.id}-${entry.at}`}
      task={entry.task}
      checked={completion.isChecked(entry.task)}
      leaving={false}
      selected={entry.task.id === taskId}
      link={{ to: '/calendar/t/$taskId', params: { taskId: entry.task.id }, search: linkSearch }}
      now={now}
      onToggle={() => completion.toggle(entry.task)}
      showList
    />
  );

  const dayHeading = (d: Day) => new Intl.DateTimeFormat(intl, { weekday: 'long', month: 'long', day: 'numeric' }).format(d.start);
  const anyInRange = entries.status === 'ready' && entries.value.length > 0;

  return (
    <PageLayout panel={panel} wide={view === 'month' || wide}>
      <header className="mb-5 flex flex-wrap items-center justify-between gap-x-4 gap-y-3">
        <div className="min-w-0">
          <h1 className="text-headline-large text-on-surface">{t.calendar_title()}</h1>
          <p className="mt-1 text-body-medium text-on-surface-variant" aria-live="polite">
            {title}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <div role="radiogroup" aria-label={t.web_calendar_view()} className="flex rounded-md bg-surface-recessed p-1">
            {(['week', 'month'] as const).map((v) => (
              <button
                key={v}
                type="button"
                role="radio"
                aria-checked={view === v}
                onClick={() => go({ view: v })}
                className={cx(
                  'min-h-10 cursor-pointer rounded-sm px-3 text-label-large',
                  view === v ? 'bg-surface-card text-on-surface shadow-[0_0_0_1px_var(--outline-variant)]' : 'text-on-surface-variant hover:text-on-surface',
                )}
              >
                {v === 'week' ? t.web_calendar_week() : t.web_calendar_month()}
              </button>
            ))}
          </div>
          <div className="flex items-center">
            <IconButton label={view === 'week' ? t.calendar_prev_week() : t.web_calendar_prev_month()} onClick={() => go({ date: dayKey(shift(view, anchor, -1)) })}>
              <ChevronRightIcon size={20} className="rotate-180" />
            </IconButton>
            <Button variant="text" onClick={() => go({ date: todayKey })} disabled={view === 'week' ? weekDays(anchor).some((d) => d.key === todayKey) : anchor.getMonth() === new Date(now).getMonth() && anchor.getFullYear() === new Date(now).getFullYear()}>
              {t.smart_add_chip_today()}
            </Button>
            <IconButton label={view === 'week' ? t.calendar_next_week() : t.web_calendar_next_month()} onClick={() => go({ date: dayKey(shift(view, anchor, 1)) })}>
              <ChevronRightIcon size={20} />
            </IconButton>
          </div>
        </div>
      </header>

      {entries.status === 'loading' && <SkeletonPlate rows={3} label={t.web_loading()} />}
      {entries.status === 'error' && (
        <InlineNotice
          tone="error"
          title={errorMessage(t, entries.error, t.calendar_error_title())}
          action={
            <Button variant="text" onClick={retry}>
              {t.calendar_error_retry()}
            </Button>
          }
        />
      )}

      {entries.status === 'ready' && view === 'week' && wide && (
        <div className="grid grid-cols-7 gap-2">
          {weekDays(anchor).map((d, i) => {
            const list = rowsFor(d.key);
            const isToday = d.key === todayKey;
            return (
              <section key={d.key} aria-label={dayHeading(d)} className="flex min-w-0 flex-col gap-2">
                <h2 className={cx('flex items-baseline gap-1.5 px-1 text-title-small', isToday ? 'text-primary' : 'text-on-surface-variant')}>
                  <span>{weekdayNames[i]}</span>
                  <span className={cx('tabular-nums', isToday && 'rounded-pill bg-primary px-1.5 text-on-primary')}>{d.date}</span>
                </h2>
                {list.length === 0 ? (
                  <p className="rounded-md border border-dashed border-outline-variant px-2 py-3 text-center text-body-small text-text-faint">
                    {t.web_calendar_day_empty()}
                  </p>
                ) : (
                  <ul className="flex flex-col gap-1.5">
                    {list.map((entry) => (
                      <li key={`${entry.task.id}-${entry.at}`}>
                        <EntryChip entry={entry} time={formatTime(entry.at, { locale: intl, now })} selected={entry.task.id === taskId} search={linkSearch} />
                      </li>
                    ))}
                  </ul>
                )}
              </section>
            );
          })}
        </div>
      )}

      {entries.status === 'ready' && view === 'week' && !wide && (
        anyInRange ? (
          <Sheet>
            {weekDays(anchor).map((d) => {
              const list = rowsFor(d.key);
              if (list.length === 0) return null;
              return (
                <section key={d.key} aria-labelledby={`cal-${d.key}`}>
                  <h2 id={`cal-${d.key}`} className={cx('mx-5 mt-3 mb-1 text-section', d.key === todayKey ? 'text-primary' : 'text-on-surface')}>
                    {dayHeading(d)}
                  </h2>
                  <TaskList>{list.map(entryRow)}</TaskList>
                </section>
              );
            })}
          </Sheet>
        ) : (
          <EmptyState icon={<CalendarIcon size={40} />} title={t.calendar_empty_title()} body={t.calendar_empty_description()} />
        )
      )}

      {entries.status === 'ready' && view === 'month' && (
        <MonthGrid
          anchor={anchor}
          todayKey={todayKey}
          selectedKey={anchorKey}
          weekdayNames={weekdayNames}
          byDay={byDay}
          compact={!atLeast(windowClass, 'medium')}
          intl={intl}
          now={now}
          taskId={taskId}
          linkSearch={linkSearch}
          onPick={(key) => go({ date: key }, true)}
          dayHeading={dayHeading}
        />
      )}

      {entries.status === 'ready' && view === 'month' && (
        <section aria-labelledby="cal-picked" className="mt-6">
          <h2 id="cal-picked" className="mb-2 ml-1 text-section text-on-surface">
            {dayHeading({ key: anchorKey, start: anchor.getTime(), date: anchor.getDate(), inMonth: true })}
          </h2>
          {rowsFor(anchorKey).length === 0 ? (
            <p className="ml-1 text-body-medium text-on-surface-variant">{t.web_calendar_day_empty()}</p>
          ) : (
            <Sheet>
              <TaskList>{rowsFor(anchorKey).map(entryRow)}</TaskList>
            </Sheet>
          )}
        </section>
      )}
    </PageLayout>
  );
}

function formatWeekRange(days: Day[], intl: string): string {
  const first = days[0]!.start;
  const last = days[6]!.start;
  const f = new Intl.DateTimeFormat(intl, { month: 'short', day: 'numeric' });
  return typeof f.formatRange === 'function' ? f.formatRange(first, last) : `${f.format(first)} – ${f.format(last)}`;
}

function EntryChip({
  entry,
  time,
  selected,
  search,
}: {
  entry: CalendarEntryDto;
  time: string;
  selected: boolean;
  search: { view: CalendarView; date: string };
}) {
  const navigate = useNavigate();
  return (
    <button
      type="button"
      onClick={() => void navigate({ to: '/calendar/t/$taskId', params: { taskId: entry.task.id }, search })}
      aria-current={selected ? 'true' : undefined}
      className={cx(
        'flex w-full min-w-0 cursor-pointer flex-col rounded-md border px-2 py-1.5 text-left transition-colors duration-(--dur-fast)',
        selected ? 'border-primary bg-state-selected' : 'border-outline-variant bg-surface-card hover:bg-state-hover',
      )}
    >
      <span className="text-label-medium text-on-surface-variant tabular-nums">{time}</span>
      <span className={cx('line-clamp-2 text-body-medium break-words', entry.task.checked ? 'text-on-surface-variant line-through' : 'text-on-surface')}>{entry.task.text}</span>
    </button>
  );
}

function MonthGrid({
  anchor,
  todayKey,
  selectedKey,
  weekdayNames,
  byDay,
  compact,
  intl,
  now,
  taskId,
  linkSearch,
  onPick,
  dayHeading,
}: {
  anchor: Date;
  todayKey: string;
  selectedKey: string;
  weekdayNames: string[];
  byDay: Map<string, CalendarEntryDto[]>;
  compact: boolean;
  intl: string;
  now: number;
  taskId: string | undefined;
  linkSearch: { view: CalendarView; date: string };
  onPick: (key: string) => void;
  dayHeading: (d: Day) => string;
}) {
  const { t } = useLocale();
  const navigate = useNavigate();
  const cells = monthMatrix(anchor);
  return (
    <div role="group" aria-label={new Intl.DateTimeFormat(intl, { month: 'long', year: 'numeric' }).format(anchor)} className="overflow-hidden rounded-group border border-outline-variant bg-surface-card">
      <div aria-hidden="true" className="grid grid-cols-7 border-b border-outline-variant bg-surface-recessed">
        {weekdayNames.map((name) => (
          <span key={name} className="px-2 py-1.5 text-center text-label-medium text-on-surface-variant medium:text-left">
            {name}
          </span>
        ))}
      </div>
      {Array.from({ length: 6 }, (_, row) => (
        <div key={row} className="grid grid-cols-7 [&>*+*]:border-l [&>*+*]:border-outline-variant [&:not(:last-child)]:border-b [&:not(:last-child)]:border-outline-variant">
          {cells.slice(row * 7, row * 7 + 7).map((d) => {
            const list = byDay.get(d.key) ?? [];
            const isToday = d.key === todayKey;
            const picked = d.key === selectedKey;
            const { shown, more } = visibleChips(list.length, 3);
            return (
              <div
                key={d.key}
                className={cx('relative flex min-w-0 flex-col gap-1 p-1', compact ? 'min-h-12' : 'min-h-28', !d.inMonth && 'bg-surface-recessed/60', picked && 'bg-state-selected')}
              >
                <button
                  type="button"
                  onClick={() => onPick(d.key)}
                  aria-label={`${dayHeading(d)}${list.length ? ` · ${t.projects_reminder_count(list.length)}` : ''}`}
                  aria-current={isToday ? 'date' : undefined}
                  aria-pressed={picked}
                  className={cx(
                    'grid size-7 cursor-pointer place-items-center self-center rounded-pill text-label-large tabular-nums medium:self-start pointer-coarse:size-9',
                    isToday ? 'bg-primary text-on-primary' : d.inMonth ? 'text-on-surface hover:bg-state-hover' : 'text-text-faint hover:bg-state-hover',
                  )}
                >
                  {d.date}
                </button>
                {compact
                  ? list.length > 0 && (
                      <span aria-hidden="true" className="flex justify-center gap-0.5">
                        {list.slice(0, 3).map((e, i) => (
                          <span key={i} className={cx('size-1.5 rounded-pill', e.task.checked ? 'bg-outline' : 'bg-primary')} />
                        ))}
                      </span>
                    )
                  : (
                    <>
                      {list.slice(0, shown).map((entry) => (
                        <button
                          key={`${entry.task.id}-${entry.at}`}
                          type="button"
                          onClick={() => void navigate({ to: '/calendar/t/$taskId', params: { taskId: entry.task.id }, search: { ...linkSearch, date: d.key } })}
                          aria-current={entry.task.id === taskId ? 'true' : undefined}
                          className={cx(
                            'flex min-w-0 cursor-pointer items-baseline gap-1 rounded-xs px-1 text-left text-label-medium hover:bg-state-hover',
                            entry.task.id === taskId && 'bg-primary-container',
                            entry.task.checked ? 'text-on-surface-variant line-through' : entry.task.id === taskId ? 'text-on-primary-container' : 'text-on-surface',
                          )}
                        >
                          <span className="shrink-0 text-on-surface-variant tabular-nums">{formatTime(entry.at, { locale: intl, now })}</span>
                          <span className="truncate">{entry.task.text}</span>
                        </button>
                      ))}
                      {more > 0 && (
                        <button type="button" onClick={() => onPick(d.key)} className="cursor-pointer rounded-xs px-1 text-left text-label-medium text-primary hover:bg-state-hover">
                          {t.web_calendar_more(more)}
                        </button>
                      )}
                    </>
                  )}
              </div>
            );
          })}
        </div>
      ))}
    </div>
  );
}
