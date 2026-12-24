// Project (DESIGN_SPEC §6.8): avatar + H1, Share, ⋯; progress + fill switcher; add a task;
// folder groups; top-level tasks; Completed (collapsed). /p/$id[/fill/$fillId]/t/$taskId opens
// the details panel.
import { Menu } from '@base-ui/react/menu';
import { useNavigate, useParams } from '@tanstack/react-router';
import { useEffect, useState } from 'react';
import type { FillSummaryDto, ProjectViewDto, TaskDto } from '../../../data/contract';
import { useRetryableFlow } from '../../data/hooks';
import { PageLayout } from '../../layout/PageLayout';
import { useShell } from '../../layout/ShellContext';
import { atLeast, useWindowClass } from '../../layout/useWindowClass';
import { useNow } from '../../lib/useNow';
import { useT } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { idParam } from '../../routing/searchParams';
import { cx } from '../../ui/cx';
import { CheckIcon, ChevronDownIcon, ChevronRightIcon, FolderIcon, MoreIcon, PlusIcon, ShareIcon } from '../../ui/icons';
import { menuItemClass, menuLabelClass, menuPopupClass, menuSeparatorClass } from '../../ui/menu';
import { LimitNotice, errorMessage } from '../../ui/notices';
import { Button, CountChip, EmptyState, IconButton, InlineNotice, ListAvatar, Progress, SkeletonPlate, TaskList } from '../../ui/primitives';
import { useToast } from '../../ui/Toast';
import { TaskDetailsPanel } from '../details/TaskDetailsPanel';
import { InlineAddTask } from '../tasks/InlineAddTask';
import { TaskRow, type TaskLink } from '../tasks/TaskRow';
import { useTaskCompletion } from '../tasks/useTaskCompletion';
import { groupProject } from './groupProject';
import { NameDialog } from './NameDialog';

/** Plain-text share body (v1 ShareFormat.Text): name, then one line per task. */
export function shareText(view: ProjectViewDto): string {
  const lines = view.tasks.map((task) => `${task.checked ? '☑' : '☐'} ${task.text}`);
  return [view.checklist.name, '', ...lines].join('\n');
}

export function ProjectPage() {
  const t = useT();
  const store = useStore();
  const navigate = useNavigate();
  const now = useNow();
  const windowClass = useWindowClass();
  const shell = useShell();
  const params = useParams({ strict: false });
  const checklistId = idParam(params.id ?? '');
  const fillId = params.fillId ? idParam(params.fillId) : null;
  const taskId = params.taskId;
  const [project, retry] = useRetryableFlow<ProjectViewDto>(
    () => (onValue, onError) => {
      if (checklistId === null) {
        onError({ kind: 'not_found' });
        return () => {};
      }
      return store.subscribeProject(checklistId, fillId, onValue, onError);
    },
    [store, checklistId, fillId],
  );
  const view = project.status === 'ready' ? project.value : null;
  const separate = view?.checklist.separateCompleted ?? true;
  const completion = useTaskCompletion(separate);
  const [completedOpen, setCompletedOpen] = useState(false);
  const [collapsed, setCollapsed] = useState<Record<string, boolean>>({});

  const { settle } = completion;
  useEffect(() => {
    if (view) settle(view.tasks);
  }, [view, settle]);

  const id = String(checklistId ?? '');
  const onDefaultFill = !view || view.fill.isDefault;
  const linkOf = (task: TaskDto): TaskLink =>
    onDefaultFill
      ? { to: '/p/$id/t/$taskId', params: { id, taskId: task.id } }
      : { to: '/p/$id/fill/$fillId/t/$taskId', params: { id, fillId: String(view!.fill.id), taskId: task.id } };
  const closePanel = () =>
    void (onDefaultFill
      ? navigate({ to: '/p/$id', params: { id } })
      : navigate({ to: '/p/$id/fill/$fillId', params: { id, fillId: String(view!.fill.id) } }));

  // One right slot (§12 pitfall a): with the chat docked, details open as a drawer over it.
  const docked = atLeast(windowClass, 'expanded') && !shell.chatDocked;
  const panel = (
    <TaskDetailsPanel
      taskRef={taskId && view ? { checklistId: view.checklist.id, fillId: view.fill.id, itemId: taskId } : null}
      docked={docked}
      onClose={closePanel}
      folders={view?.checklist.foldersEnabled ? view.folders : []}
      onGone={closePanel}
    />
  );

  if (project.status === 'error') {
    return (
      <PageLayout>
        {project.error.kind === 'not_found' ? (
          <EmptyState icon={<FolderIcon size={40} />} title={t.checklist_not_found()}>
            <Button variant="secondary" onClick={() => void navigate({ to: '/projects' })}>
              {t.nav_tab_projects()}
            </Button>
          </EmptyState>
        ) : (
          <>
            <h1 className="mb-5 text-headline-large text-on-surface">{t.web_project_title()}</h1>
            <InlineNotice
              tone="error"
              title={errorMessage(t, project.error, t.main_error_title())}
              body={t.web_retry_body()}
              action={
                <Button variant="text" onClick={retry}>
                  {t.inbox_error_retry()}
                </Button>
              }
            />
          </>
        )}
      </PageLayout>
    );
  }

  if (!view) {
    return (
      <PageLayout>
        <div className="mb-6 flex items-center gap-3">
          <span className="size-10 animate-pulse rounded-sm bg-surface-container-high motion-reduce:animate-none" />
          <span className="h-7 w-48 animate-pulse rounded-pill bg-surface-container-high motion-reduce:animate-none" />
        </div>
        <SkeletonPlate rows={4} label={t.web_loading()} />
      </PageLayout>
    );
  }

  const keep = (task: TaskDto) => completion.isHeld(task);
  // Held ticks stay in their group until they collapse; the Completed section gets them after.
  const groups = groupProject(
    { folders: view.folders, tasks: view.tasks.map((task) => (keep(task) ? { ...task, checked: false } : task)) },
    separate,
  );
  const rows = (tasks: TaskDto[]) =>
    tasks.map((task) => (
      <TaskRow
        key={task.id}
        task={task}
        checked={completion.isChecked(task)}
        leaving={completion.isLeaving(task)}
        selected={task.id === taskId}
        link={linkOf(task)}
        now={now}
        onToggle={() => completion.toggle(task)}
      />
    ));

  return (
    <PageLayout panel={panel}>
      <ProjectHeader view={view} />
      <div className="mt-5">
        <InlineAddTask checklistId={view.checklist.id} fillId={view.fill.id}>
          {view.tasks.length === 0 && (
            <EmptyState icon={<FolderIcon size={40} />} title={view.checklist.name} body={t.inbox_project_empty_description()} />
          )}

          {groups.folders.map(({ folder, tasks, openCount }) => {
            const isCollapsed = collapsed[folder.id] === true;
            const regionId = `folder-${folder.id}`;
            return (
              <section key={folder.id} aria-labelledby={`${regionId}-h`}>
                <h2 id={`${regionId}-h`} className="mx-3 mt-1">
                  <button
                    type="button"
                    aria-expanded={!isCollapsed}
                    aria-controls={regionId}
                    onClick={() => setCollapsed((c) => ({ ...c, [folder.id]: !isCollapsed }))}
                    className="flex min-h-10 w-full cursor-pointer items-center gap-2 rounded-button px-2 text-left text-section text-on-surface hover:bg-state-hover"
                  >
                    {isCollapsed ? <ChevronRightIcon size={18} className="text-on-surface-variant" /> : <ChevronDownIcon size={18} className="text-on-surface-variant" />}
                    <FolderIcon size={18} className="text-on-surface-variant" />
                    <span className="min-w-0 flex-1 truncate">{folder.text}</span>
                    <CountChip count={openCount} />
                  </button>
                </h2>
                <div id={regionId} hidden={isCollapsed}>
                  {tasks.length > 0 ? <TaskList>{rows(tasks)}</TaskList> : null}
                </div>
              </section>
            );
          })}

          {/* Without the line these tasks would read as the last folder's. */}
          {groups.loose.length > 0 && (
            <div className={groups.folders.length > 0 ? 'border-t border-outline-variant pt-2' : undefined}>
              <TaskList label={view.checklist.name}>{rows(groups.loose)}</TaskList>
            </div>
          )}

          {groups.completed.length > 0 && (
            <section aria-labelledby="completed-h">
              <h2 id="completed-h" className="mx-3">
                <button
                  type="button"
                  aria-expanded={completedOpen}
                  aria-controls="completed-region"
                  onClick={() => setCompletedOpen((o) => !o)}
                  className="flex min-h-10 cursor-pointer items-center gap-2 rounded-button px-2 text-section text-on-surface-variant hover:bg-state-hover"
                >
                  {completedOpen ? <ChevronDownIcon size={18} /> : <ChevronRightIcon size={18} />}
                  {t.completed_count(groups.completed.length)}
                </button>
              </h2>
              <div id="completed-region" hidden={!completedOpen}>
                <TaskList>{rows(groups.completed)}</TaskList>
              </div>
            </section>
          )}
        </InlineAddTask>
      </div>
    </PageLayout>
  );
}

function ProjectHeader({ view }: { view: ProjectViewDto }) {
  const t = useT();
  const store = useStore();
  const toast = useToast();
  const navigate = useNavigate();
  const [renaming, setRenaming] = useState(false);
  const [newFill, setNewFill] = useState(false);
  const { checklist, fill, fills } = view;
  const id = String(checklist.id);

  const share = async () => {
    const text = shareText(view);
    try {
      if (navigator.share) {
        await navigator.share({ title: checklist.name, text });
        return;
      }
      await navigator.clipboard.writeText(text);
      toast.show({ message: t.web_copied() });
    } catch (error) {
      if (error instanceof DOMException && error.name === 'AbortError') return;
      toast.show({ message: t.share_error(), tone: 'error' });
    }
  };

  const remove = async () => {
    const result = await store.deleteChecklist(checklist.id);
    if (!result.ok) {
      toast.show({ message: errorMessage(t, result.error, t.inbox_checklist_delete_failed()), tone: 'error' });
      return;
    }
    void navigate({ to: '/inbox' });
    toast.show({
      message: t.inbox_checklist_deleted_message(),
      action: {
        label: t.undo(),
        onAction: () => void store.undo(result.value).then(() => navigate({ to: '/p/$id', params: { id } })),
      },
    });
  };

  const openFill = (target: FillSummaryDto) =>
    void (target.isDefault
      ? navigate({ to: '/p/$id', params: { id } })
      : navigate({ to: '/p/$id/fill/$fillId', params: { id, fillId: String(target.id) } }));

  return (
    <header className="flex flex-col gap-4">
      <div className="flex items-start gap-3">
        <ListAvatar name={checklist.name} paletteIndex={checklist.paletteIndex} size={40} />
        <h1 className="min-w-0 flex-1 pt-0.5 text-headline-large break-words text-on-surface">{checklist.name}</h1>
        <div className="flex shrink-0 items-center">
          <IconButton label={t.share()} onClick={() => void share()}>
            <ShareIcon size={20} />
          </IconButton>
          <Menu.Root>
            <Menu.Trigger
              aria-label={t.inbox_list_actions()}
              className="grid size-10 cursor-pointer place-items-center rounded-sm text-on-surface-variant hover:bg-state-hover data-[popup-open]:bg-state-selected pointer-coarse:size-12"
            >
              <MoreIcon size={20} />
            </Menu.Trigger>
            <Menu.Portal>
              <Menu.Positioner sideOffset={6} align="end" className="z-50">
                <Menu.Popup className={menuPopupClass}>
                  <Menu.Item className={menuItemClass} onClick={() => setRenaming(true)}>
                    {t.checklist_rename()}
                  </Menu.Item>
                  <Menu.CheckboxItem
                    className={menuItemClass}
                    checked={checklist.separateCompleted}
                    onCheckedChange={async (on) => {
                      const result = await store.setSeparateCompleted(checklist.id, on);
                      if (!result.ok) toast.show({ message: errorMessage(t, result.error, t.error_save_failed()), tone: 'error' });
                    }}
                  >
                    <span className="grid size-5 place-items-center text-primary">{checklist.separateCompleted && <CheckIcon size={16} />}</span>
                    {t.separate_completed()}
                  </Menu.CheckboxItem>
                  <Menu.Separator className={menuSeparatorClass} />
                  <Menu.Item className={cx(menuItemClass, 'text-error')} onClick={() => void remove()}>
                    {t.delete_checklist()}
                  </Menu.Item>
                </Menu.Popup>
              </Menu.Positioner>
            </Menu.Portal>
          </Menu.Root>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
        <div className="flex min-w-40 flex-1 items-center gap-3">
          <Progress value={fill.checkedCount} max={fill.totalCount} label={t.checklist_progress()} className="flex-1" />
          <span className="shrink-0 text-label-medium text-on-surface-variant tabular-nums">
            {t.projects_progress(fill.checkedCount, fill.totalCount)}
          </span>
        </div>
        <Menu.Root>
          <Menu.Trigger
            aria-label={t.web_fill_switch()}
            className="inline-flex h-10 max-w-full cursor-pointer items-center gap-2 rounded-button bg-fill-quiet px-3 text-label-large text-on-surface hover:bg-fill-quiet-strong"
          >
            <span className="truncate">{fill.isDefault ? checklist.name : fill.name}</span>
            <ChevronDownIcon size={16} />
          </Menu.Trigger>
          <Menu.Portal>
            <Menu.Positioner sideOffset={6} align="end" className="z-50">
              <Menu.Popup className={menuPopupClass}>
                <Menu.Group>
                  <Menu.GroupLabel className={menuLabelClass}>{t.checklist_fills_section()}</Menu.GroupLabel>
                  <Menu.RadioGroup
                    value={String(fill.id)}
                    onValueChange={(value) => {
                      const target = fills.find((f) => String(f.id) === value);
                      if (target) openFill(target);
                    }}
                  >
                    {fills.map((f) => (
                      <Menu.RadioItem key={f.id} value={String(f.id)} className={menuItemClass}>
                        <span className="grid size-5 place-items-center text-primary">{f.id === fill.id && <CheckIcon size={16} />}</span>
                        <span className="min-w-0 flex-1 truncate">{f.isDefault ? checklist.name : f.name}</span>
                        <span className="text-label-medium text-on-surface-variant tabular-nums">
                          {f.checkedCount}/{f.totalCount}
                        </span>
                      </Menu.RadioItem>
                    ))}
                  </Menu.RadioGroup>
                </Menu.Group>
                <Menu.Separator className={menuSeparatorClass} />
                <Menu.Item className={menuItemClass} onClick={() => setNewFill(true)}>
                  <PlusIcon size={18} className="text-primary" />
                  {t.checklist_new_fill()}
                </Menu.Item>
              </Menu.Popup>
            </Menu.Positioner>
          </Menu.Portal>
        </Menu.Root>
      </div>

      <NameDialog
        open={renaming}
        onClose={() => setRenaming(false)}
        title={t.checklist_rename_title()}
        label={t.checklist_name_placeholder()}
        initial={checklist.name}
        submitLabel={t.save()}
        emptyError={t.inbox_project_name_required()}
        onSubmit={async (name) => {
          const result = await store.renameChecklist(checklist.id, name);
          if (result.ok) return { ok: true };
          return { ok: false, notice: <InlineNotice tone="error" title={errorMessage(t, result.error, t.inbox_checklist_rename_failed())} /> };
        }}
      />
      <NameDialog
        open={newFill}
        onClose={() => setNewFill(false)}
        title={t.checklist_new_fill()}
        label={t.checklist_fill_name_label()}
        placeholder={t.checklist_fill_name_placeholder()}
        submitLabel={t.create_submit()}
        emptyError={t.web_fill_name_required()}
        onSubmit={async (name) => {
          const result = await store.createFill(checklist.id, name);
          if (result.ok) {
            void navigate({ to: '/p/$id/fill/$fillId', params: { id, fillId: String(result.value) } });
            return { ok: true };
          }
          if (result.reason === 'error') {
            return { ok: false, notice: <InlineNotice tone="error" title={errorMessage(t, result.error, t.error_create_fill_failed())} /> };
          }
          return { ok: false, notice: <LimitNotice limit={result} /> };
        }}
      />
    </header>
  );
}
