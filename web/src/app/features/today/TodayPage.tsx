// Today (DESIGN_SPEC §6.3): H1 + the date, then Past due and Today across every list, each row
// showing its list. /today/t/$taskId opens the details panel. Tasks with a reminder land here; new
// tasks go to Inbox (v1 TodayScreen copy says so).
import { useNavigate, useParams } from '@tanstack/react-router';
import { useEffect, useMemo } from 'react';
import type { TaskDto, TodayViewDto } from '../../../data/contract';
import { useRetryableFlow } from '../../data/hooks';
import { PageLayout } from '../../layout/PageLayout';
import { useShell } from '../../layout/ShellContext';
import { atLeast, useWindowClass } from '../../layout/useWindowClass';
import { useNow } from '../../lib/useNow';
import { useLocale } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { useOverlays } from '../../routing/overlays';
import { TodayIcon } from '../../ui/icons';
import { errorMessage } from '../../ui/notices';
import { Button, EmptyState, InlineNotice, SectionHeader, Sheet, SkeletonPlate, TaskList } from '../../ui/primitives';
import { TaskDetailsPanel } from '../details/TaskDetailsPanel';
import { TaskRow, intlLocaleOf } from '../tasks/TaskRow';
import { useTaskCompletion } from '../tasks/useTaskCompletion';

export function TodayPage() {
  const { t, locale } = useLocale();
  const store = useStore();
  const shell = useShell();
  const navigate = useNavigate();
  const { openCreate } = useOverlays();
  const now = useNow();
  const windowClass = useWindowClass();
  const { taskId } = useParams({ strict: false });
  const [today, retry] = useRetryableFlow<TodayViewDto>(() => (onValue, onError) => store.subscribeToday(onValue, onError), [store]);
  const completion = useTaskCompletion(true);

  const all = useMemo<TaskDto[] | null>(() => (today.status === 'ready' ? [...today.value.overdue, ...today.value.today] : null), [today]);
  const { settle } = completion;
  useEffect(() => {
    if (all) settle(all);
  }, [all, settle]);

  const selected = taskId && all ? all.find((task) => task.id === taskId) : undefined;
  const panelRef = selected ? { checklistId: selected.checklistId, fillId: selected.fillId, itemId: selected.id } : null;
  const docked = atLeast(windowClass, 'expanded') && !shell.chatDocked;
  const closePanel = () => void navigate({ to: '/today' });
  const panel = <TaskDetailsPanel taskRef={panelRef} docked={docked} onClose={closePanel} folders={[]} onGone={closePanel} />;

  const dateLine = new Intl.DateTimeFormat(intlLocaleOf(locale), { weekday: 'long', month: 'long', day: 'numeric' }).format(now);
  const sections =
    today.status === 'ready'
      ? ([
          { id: 'today-overdue', title: t.today_section_past_due(), tasks: today.value.overdue, tone: 'error' as const },
          { id: 'today-today', title: t.today_section_today(), tasks: today.value.today, tone: 'neutral' as const },
        ] as const)
      : [];
  const visible = (tasks: readonly TaskDto[]) => tasks.filter((task) => !task.checked || completion.isHeld(task));
  const empty = today.status === 'ready' && sections.every((s) => visible(s.tasks).length === 0);
  const allDone = empty && all !== null && all.length > 0;

  return (
    <PageLayout panel={panel}>
      <header className="mb-5">
        <h1 className="text-headline-large text-on-surface">{t.today_title()}</h1>
        <p className="mt-1 text-body-medium text-on-surface-variant">{dateLine}</p>
      </header>

      <div className="flex flex-col gap-6">
        {today.status === 'loading' && <SkeletonPlate rows={3} label={t.web_loading()} />}
        {today.status === 'error' && (
          <InlineNotice
            tone="error"
            title={errorMessage(t, today.error, t.today_error_title())}
            action={
              <Button variant="text" onClick={retry}>
                {t.today_error_retry()}
              </Button>
            }
          />
        )}
        {empty && (
          <EmptyState
            art="/art/today.webp"
            icon={<TodayIcon size={40} />}
            title={allDone ? t.today_all_done_title() : t.today_empty_state_title()}
            body={allDone ? t.today_all_done_description() : t.today_empty_state_description_no_capture()}
          >
            {!allDone && (
              <>
                <Button variant="secondary" onClick={() => void navigate({ to: '/inbox' })}>
                  {t.today_task_captured_action()}
                </Button>
                <Button variant="text" onClick={() => openCreate('photo')}>
                  {t.main_create_with_ai_action()}
                </Button>
              </>
            )}
          </EmptyState>
        )}
        {today.status === 'ready' && !empty && (
          <Sheet>
            {sections.map((section) => {
              const tasks = visible(section.tasks);
              if (tasks.length === 0) return null;
              return (
                <section key={section.id} aria-labelledby={section.id}>
                  <SectionHeader id={section.id} title={section.title} count={tasks.filter((x) => !x.checked).length} tone={section.tone} />
                  <TaskList>
                    {tasks.map((task) => (
                      <TaskRow
                        key={`${task.checklistId}-${task.id}`}
                        task={task}
                        checked={completion.isChecked(task)}
                        leaving={completion.isLeaving(task)}
                        selected={task.id === taskId}
                        link={{ to: '/today/t/$taskId', params: { taskId: task.id } }}
                        now={now}
                        onToggle={() => completion.toggle(task)}
                        showList
                      />
                    ))}
                  </TaskList>
                </section>
              );
            })}
          </Sheet>
        )}
      </div>
    </PageLayout>
  );
}
