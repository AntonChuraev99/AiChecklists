// Inbox (DESIGN_SPEC §6.7): H1 + open count + Display, InlineAddTask, then Overdue / Today /
// Upcoming / Anytime plates. /inbox/t/$taskId opens the details panel beside the list.
import { Menu } from '@base-ui/react/menu';
import { useNavigate, useParams } from '@tanstack/react-router';
import { useEffect, useMemo } from 'react';
import type { InboxSectionKind, InboxViewDto, SettingsDto } from '../../../data/contract';
import type { Messages } from '../../../generated/i18n';
import { useRetryableFlow, useSettings, valueOf } from '../../data/hooks';
import { PageLayout } from '../../layout/PageLayout';
import { useShell } from '../../layout/ShellContext';
import { atLeast, useWindowClass } from '../../layout/useWindowClass';
import { useNow } from '../../lib/useNow';
import { useT } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { useOverlays } from '../../routing/overlays';
import { CheckIcon, DisplayIcon, InboxIcon } from '../../ui/icons';
import { menuItemClass, menuLabelClass, menuPopupClass, menuSeparatorClass } from '../../ui/menu';
import { errorMessage } from '../../ui/notices';
import { Button, EmptyState, GroupPlate, InlineNotice, SectionHeader, SkeletonPlate } from '../../ui/primitives';
import { useToast } from '../../ui/Toast';
import { TaskDetailsPanel } from '../details/TaskDetailsPanel';
import { InlineAddTask } from '../tasks/InlineAddTask';
import { TaskRow } from '../tasks/TaskRow';
import { useTaskCompletion } from '../tasks/useTaskCompletion';
import { projectInbox, type InboxDisplay } from './projectInbox';

export function sectionTitle(t: Messages, kind: InboxSectionKind): string {
  switch (kind) {
    case 'OVERDUE':
      return t.inbox_section_overdue();
    case 'TODAY':
      return t.inbox_section_today();
    case 'UPCOMING':
      return t.inbox_section_upcoming();
    case 'ANYTIME':
      return t.inbox_section_anytime();
  }
}

const DEFAULT_DISPLAY: InboxDisplay = { sort: 'MANUAL', showCompleted: true, groupByDate: true };

function DisplayMenu({ display }: { display: InboxDisplay }) {
  const t = useT();
  const store = useStore();
  const toast = useToast();
  const update = async (next: Partial<InboxDisplay>) => {
    const result = await store.updateSettings({ inboxDisplay: { ...display, ...next } } as Partial<SettingsDto>);
    if (!result.ok) toast.show({ message: errorMessage(t, result.error, t.error_save_failed()), tone: 'error' });
  };
  const check = (on: boolean) => <span className="grid size-5 place-items-center text-primary">{on && <CheckIcon size={16} />}</span>;
  return (
    <Menu.Root>
      <Menu.Trigger className="inline-flex h-10 cursor-pointer items-center gap-2 rounded-pill px-3 text-label-large text-on-surface-variant hover:bg-state-hover data-[popup-open]:bg-state-selected">
        <DisplayIcon size={18} />
        {t.inbox_display_title()}
      </Menu.Trigger>
      <Menu.Portal>
        <Menu.Positioner sideOffset={6} align="end" className="z-50">
          <Menu.Popup className={menuPopupClass} aria-label={t.inbox_display_options()}>
            <Menu.Group>
              <Menu.GroupLabel className={menuLabelClass}>{t.inbox_display_sort()}</Menu.GroupLabel>
              <Menu.RadioGroup value={display.sort} onValueChange={(sort) => void update({ sort: sort as InboxDisplay['sort'] })}>
                {(
                  [
                    ['MANUAL', t.inbox_display_sort_manual()],
                    ['NAME', t.inbox_display_sort_name()],
                    ['PRIORITY', t.inbox_display_sort_priority()],
                  ] as const
                ).map(([value, label]) => (
                  <Menu.RadioItem key={value} value={value} closeOnClick={false} className={menuItemClass}>
                    <Menu.RadioItemIndicator keepMounted className="grid size-5 place-items-center text-primary">
                      {display.sort === value && <CheckIcon size={16} />}
                    </Menu.RadioItemIndicator>
                    {label}
                  </Menu.RadioItem>
                ))}
              </Menu.RadioGroup>
            </Menu.Group>
            <Menu.Separator className={menuSeparatorClass} />
            <Menu.CheckboxItem
              checked={display.groupByDate}
              onCheckedChange={(on) => void update({ groupByDate: on })}
              closeOnClick={false}
              className={menuItemClass}
            >
              {check(display.groupByDate)}
              {t.inbox_display_group_by_date()}
            </Menu.CheckboxItem>
            <Menu.CheckboxItem
              checked={display.showCompleted}
              onCheckedChange={(on) => void update({ showCompleted: on })}
              closeOnClick={false}
              className={menuItemClass}
            >
              {check(display.showCompleted)}
              {t.inbox_display_show_completed()}
            </Menu.CheckboxItem>
          </Menu.Popup>
        </Menu.Positioner>
      </Menu.Portal>
    </Menu.Root>
  );
}

export function InboxPage() {
  const t = useT();
  const store = useStore();
  const shell = useShell();
  const navigate = useNavigate();
  const { openCreate } = useOverlays();
  const now = useNow();
  const windowClass = useWindowClass();
  const { taskId } = useParams({ strict: false });
  const settings = valueOf(useSettings());
  const display = settings?.inboxDisplay ?? DEFAULT_DISPLAY;
  const [inbox, retry] = useRetryableFlow<InboxViewDto>(() => (onValue, onError) => store.subscribeInbox(onValue, onError), [store]);
  const completion = useTaskCompletion(!display.showCompleted);

  const tasks = inbox.status === 'ready' ? inbox.value.tasks : null;
  const { settle } = completion;
  useEffect(() => {
    if (tasks) settle(tasks);
  }, [tasks, settle]);

  const sections = useMemo(() => {
    if (!tasks) return [];
    // A task held locally after its tick stays in place until it collapses.
    const view = display.showCompleted ? tasks : tasks.filter((task) => !task.checked || completion.isHeld(task));
    return projectInbox(view, { ...display, showCompleted: true }, now);
  }, [tasks, display, now, completion]);

  const selected = taskId && tasks ? tasks.find((task) => task.id === taskId) : undefined;
  const panelRef =
    taskId && inbox.status === 'ready'
      ? { checklistId: inbox.value.inboxChecklistId, fillId: selected?.fillId ?? tasks?.[0]?.fillId ?? 0, itemId: taskId }
      : null;
  // One right slot (§12 pitfall a): with the chat docked, details open as a drawer over it.
  const docked = atLeast(windowClass, 'expanded') && !shell.chatDocked;
  const closePanel = () => void navigate({ to: '/inbox' });

  const panel = (
    <TaskDetailsPanel taskRef={panelRef} docked={docked} onClose={closePanel} folders={[]} onGone={closePanel} />
  );

  return (
    <PageLayout panel={panel}>
      <header className="mb-5 flex flex-wrap items-end justify-between gap-x-4 gap-y-2">
        <div>
          <h1 className="text-headline-large text-on-surface">{t.inbox_title()}</h1>
          {inbox.status === 'ready' && (
            <p className="mt-1 text-body-medium text-on-surface-variant">{t.inbox_task_count(inbox.value.openCount)}</p>
          )}
        </div>
        <DisplayMenu display={display} />
      </header>

      {inbox.status === 'ready' && (
        <InlineAddTask
          checklistId={inbox.value.inboxChecklistId}
          fillId={null}
          onAdded={() => undefined}
        />
      )}

      <div className="mt-6 flex flex-col gap-6">
        {inbox.status === 'loading' && (
          <>
            <SkeletonPlate rows={2} label={t.web_loading()} />
            <SkeletonPlate rows={3} label={t.web_loading()} />
          </>
        )}

        {inbox.status === 'error' && (
          <InlineNotice
            tone="error"
            title={errorMessage(t, inbox.error, t.inbox_open_failed())}
            action={
              <Button variant="text" onClick={retry}>
                {t.inbox_error_retry()}
              </Button>
            }
          />
        )}

        {inbox.status === 'ready' && sections.every((s) => s.tasks.length === 0) && (
          <EmptyState icon={<InboxIcon size={40} />} title={t.inbox_empty_title()} body={t.inbox_empty_description()}>
            <Button variant="secondary" onClick={() => openCreate('photo')}>
              {t.main_create_with_ai_action()}
            </Button>
            <Button variant="text" onClick={() => shell.setChatOpen(true)}>
              {t.plan_nudge_title()}
            </Button>
          </EmptyState>
        )}

        {sections.map((section) => {
          if (section.tasks.length === 0) return null;
          const headingId = section.kind ? `inbox-${section.kind.toLowerCase()}` : undefined;
          return (
            <section key={section.kind ?? 'all'} aria-labelledby={headingId} aria-label={headingId ? undefined : t.inbox_title()}>
              {section.kind && headingId && (
                <SectionHeader
                  id={headingId}
                  title={sectionTitle(t, section.kind)}
                  count={section.openCount}
                  tone={section.kind === 'OVERDUE' ? 'error' : 'neutral'}
                />
              )}
              <GroupPlate>
                {section.tasks.map((task) => (
                  <TaskRow
                    key={task.id}
                    task={task}
                    checked={completion.isChecked(task)}
                    leaving={completion.isLeaving(task)}
                    selected={task.id === taskId}
                    link={{ to: '/inbox/t/$taskId', params: { taskId: task.id } }}
                    now={now}
                    onToggle={() => completion.toggle(task)}
                  />
                ))}
              </GroupPlate>
            </section>
          );
        })}

        {inbox.status === 'ready' && settings?.keyboardShortcuts !== false && (
          <button
            type="button"
            onClick={shell.openShortcuts}
            className="hidden self-center text-body-small text-on-surface-variant hover:text-on-surface pointer-fine:block"
          >
            {t.web_shortcuts_hint()}
          </button>
        )}
      </div>
    </PageLayout>
  );
}
