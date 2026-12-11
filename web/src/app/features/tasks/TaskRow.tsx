// TaskRow (DESIGN_SPEC §5): round checkbox (own target) · title + meta line as ONE link to the
// details · star when important. The link is the row's tab stop for J/K; the checkbox is the X
// target. Selected (details open) = state-selected + a 2px primary leading bar.
import { Link } from '@tanstack/react-router';
import type { TaskDto } from '../../../data/contract';
import { formatDueLabel, formatRepeatRule, taskDueAt } from '../../lib/dates';
import { useLocale } from '../../providers/LocaleProvider';
import { cx } from '../../ui/cx';
import { BellIcon, NoteIcon, PaperclipIcon, RepeatIcon, StarIcon } from '../../ui/icons';
import { paletteDot, RoundCheckbox } from '../../ui/primitives';

/** Where a row's link goes — the screen's own task route, so the URL is shareable (§1). */
export type TaskLink =
  | { to: '/inbox/t/$taskId'; params: { taskId: string } }
  | { to: '/today/t/$taskId'; params: { taskId: string } }
  | { to: '/calendar/t/$taskId'; params: { taskId: string }; search: { view?: 'week' | 'month'; date?: string } }
  | { to: '/p/$id/t/$taskId'; params: { id: string; taskId: string } }
  | { to: '/p/$id/fill/$fillId/t/$taskId'; params: { id: string; fillId: string; taskId: string } };

export function TaskRow({
  task,
  checked,
  leaving,
  selected,
  link,
  now,
  onToggle,
  showList,
  listPalette,
}: {
  task: TaskDto;
  checked: boolean;
  leaving: boolean;
  selected: boolean;
  link: TaskLink;
  now: number;
  onToggle: () => void;
  showList?: boolean;
  listPalette?: number;
}) {
  const { t, locale } = useLocale();
  const due = taskDueAt(task);
  const overdue = !checked && due !== null && due < now;
  const repeat = formatRepeatRule(task.repeatRule, t);
  const attachments = task.attachments.length;
  const intlLocale = intlLocaleOf(locale);
  const hasMeta = due !== null || repeat !== null || attachments > 0 || !!task.note || showList;

  return (
    <li data-task-row="" className="task-collapse" data-leaving={leaving ? '' : undefined}>
      <div
        className={cx(
          'relative flex items-start gap-1 py-1 pr-3 pl-1.5 transition-colors duration-(--dur-fast)',
          selected ? 'bg-state-selected' : 'hover:bg-state-hover',
        )}
      >
        {selected && <span aria-hidden="true" className="absolute inset-y-2 left-0 w-0.5 rounded-pill bg-primary" />}
        {task.priority > 0 && !selected && (
          <span aria-hidden="true" className="absolute inset-y-3 left-0 w-[3px] rounded-r-pill bg-priority-indicator" />
        )}
        <RoundCheckbox checked={checked} onToggle={onToggle} label={task.text} />
        <Link
          {...link}
          data-task-open=""
          aria-current={selected ? 'true' : undefined}
          className="min-w-0 flex-1 self-stretch rounded-xs py-2.5 outline-offset-[-2px]"
        >
          <span
            className={cx(
              'block text-body-large break-words',
              checked ? 'text-text-faint line-through decoration-1' : 'text-on-surface',
            )}
          >
            {task.text}
          </span>
          {hasMeta && (
            <span className="mt-0.5 flex flex-wrap items-center gap-x-3 gap-y-0.5 text-body-small text-on-surface-variant">
              {due !== null && (
                <span className={cx('inline-flex items-center gap-1 tabular-nums', overdue && 'text-error')}>
                  <BellIcon size={13} />
                  {formatDueLabel(due, { locale: intlLocale, now })}
                </span>
              )}
              {repeat && (
                <span className="inline-flex items-center gap-1">
                  <RepeatIcon size={13} />
                  {repeat}
                </span>
              )}
              {attachments > 0 && (
                <span className="inline-flex items-center gap-1">
                  <PaperclipIcon size={13} />
                  {attachments === 1
                    ? t.detail_item_sheet_subtitle_attachment_count_one(1)
                    : t.detail_item_sheet_subtitle_attachment_count_other(attachments)}
                </span>
              )}
              {task.note && (
                <span className="inline-flex min-w-0 items-center gap-1">
                  <NoteIcon size={13} className="shrink-0" />
                  <span className="max-w-[24ch] truncate">{task.note}</span>
                </span>
              )}
              {showList && (
                <span className="inline-flex items-center gap-1.5">
                  <span aria-hidden="true" className={cx('size-2 rounded-pill', paletteDot(listPalette ?? 0))} />
                  {task.checklistName}
                </span>
              )}
            </span>
          )}
        </Link>
        {task.priority > 0 && (
          <span role="img" aria-label={t.item_priority_action()} className="mt-3 shrink-0 text-star">
            <StarIcon size={18} />
          </span>
        )}
      </div>
    </li>
  );
}

/** Intl locale for date formatting from the app locale. */
export function intlLocaleOf(locale: string): string {
  return locale === 'hi' ? 'hi-IN' : locale === 'ru' ? 'ru-RU' : 'en-GB';
}
