// ⌘K palette (DESIGN_SPEC §6.10): one input over Actions (Create with AI, New project, Ask Gisti),
// Go to (views), Projects (lists) and Tasks (store.searchTasks). Arrow keys move, Enter runs,
// Escape closes; the last row sends the typed text to the chat. cmdk renders the listbox inside a
// Base UI dialog (focus trap, scroll lock, focus return).
import { Dialog } from '@base-ui/react/dialog';
import { useNavigate } from '@tanstack/react-router';
import { Command } from 'cmdk';
import { useEffect, useMemo, useState, type ReactNode } from 'react';
import type { TaskDto } from '../../../data/contract';
import { useChecklists, valueOf } from '../../data/hooks';
import { FOOTER_NAV, PRIMARY_NAV, PROJECTS_NAV } from '../../layout/nav';
import { useShell } from '../../layout/ShellContext';
import { useLocale } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { useOverlays } from '../../routing/overlays';
import { FolderIcon, PlusIcon, SearchIcon, SparkleIcon } from '../../ui/icons';
import { ListAvatar } from '../../ui/primitives';
import { NewProjectDialog } from '../project/NewProjectDialog';
import { rank, taskQuery } from './paletteSearch';

const itemClass =
  'flex min-h-11 cursor-pointer items-center gap-3 rounded-sm px-3 py-2 text-body-large text-on-surface data-[selected=true]:bg-state-selected pointer-coarse:min-h-12';
const groupClass =
  '[&_[cmdk-group-heading]]:px-3 [&_[cmdk-group-heading]]:pt-3 [&_[cmdk-group-heading]]:pb-1 [&_[cmdk-group-heading]]:text-label-medium [&_[cmdk-group-heading]]:text-on-surface-variant';

export function CommandPalette({ open, onClose }: { open: boolean; onClose: () => void }) {
  const [creating, setCreating] = useState(false);
  return (
    <>
      <Dialog.Root open={open} onOpenChange={(next) => !next && onClose()}>
        <Dialog.Portal>
          <Dialog.Backdrop className="fixed inset-0 z-40 bg-scrim opacity-(--opacity-scrim) transition-opacity duration-(--dur-fast) data-[ending-style]:opacity-0 data-[starting-style]:opacity-0" />
          <Dialog.Popup className="fixed top-0 left-1/2 z-50 flex max-h-dvh w-full -translate-x-1/2 flex-col overflow-hidden bg-surface-modal text-on-surface outline-none transition-opacity duration-(--dur-fast) data-[ending-style]:opacity-0 data-[starting-style]:opacity-0 medium:top-[12vh] medium:max-h-[min(560px,76vh)] medium:w-[min(640px,calc(100vw-32px))] medium:rounded-xl">
            {open && <PaletteBody onClose={onClose} onNewProject={() => setCreating(true)} />}
          </Dialog.Popup>
        </Dialog.Portal>
      </Dialog.Root>
      <NewProjectDialog open={creating} onClose={() => setCreating(false)} />
    </>
  );
}

interface Row {
  id: string;
  label: string;
  keywords?: string[];
  icon: ReactNode;
  run: () => void;
}

function PaletteBody({ onClose, onNewProject }: { onClose: () => void; onNewProject: () => void }) {
  const { t, locale } = useLocale();
  const store = useStore();
  const shell = useShell();
  const navigate = useNavigate();
  const { openCreate } = useOverlays();
  const lists = valueOf(useChecklists());
  const [query, setQuery] = useState('');
  const [tasks, setTasks] = useState<TaskDto[]>([]);

  // Tasks come from the store; a newer query supersedes an older one.
  useEffect(() => {
    const q = taskQuery(query);
    if (!q) {
      setTasks([]);
      return;
    }
    let live = true;
    const timer = window.setTimeout(() => {
      void store.searchTasks(q, 6).then((result) => {
        if (!live) return;
        if (result.ok) setTasks(result.value);
        else console.warn('[Palette] searchTasks failed', result.error);
      });
    }, 120);
    return () => {
      live = false;
      window.clearTimeout(timer);
    };
  }, [query, store]);

  const done = (action: () => void) => {
    onClose();
    action();
  };

  const go: Row[] = useMemo(
    () =>
      [...PRIMARY_NAV, PROJECTS_NAV, ...FOOTER_NAV].map((entry) => ({
        id: `go-${entry.to}`,
        label: entry.label(t),
        keywords: [entry.to.slice(1)],
        icon: <entry.Icon size={18} />,
        run: () => void navigate({ to: entry.to }),
      })),
    [t, navigate],
  );
  const actions: Row[] = useMemo(
    () => [
      { id: 'act-create', label: t.main_create_with_ai_action(), keywords: ['ai', 'photo', 'pdf'], icon: <SparkleIcon size={18} className="text-primary" />, run: () => openCreate('photo') },
      { id: 'act-project', label: t.projects_add_checklist(), keywords: ['list', 'new'], icon: <PlusIcon size={18} />, run: onNewProject },
      { id: 'act-chat', label: t.nav_chat_fab_content_description(), keywords: ['chat', 'ai'], icon: <SparkleIcon size={18} />, run: () => shell.setChatOpen(true) },
    ],
    [t, openCreate, onNewProject, shell],
  );
  const projects: Row[] = useMemo(
    () =>
      (lists ?? [])
        .filter((l) => !l.isInbox)
        .map((l) => ({
          id: `list-${l.id}`,
          label: l.name,
          icon: <ListAvatar name={l.name} paletteIndex={l.paletteIndex} size={20} />,
          run: () => void navigate({ to: '/p/$id', params: { id: String(l.id) } }),
        })),
    [lists, navigate],
  );

  const shownActions = rank(actions, query, 3, locale);
  const shownGo = rank(go, query, query ? 4 : go.length, locale);
  const shownProjects = query ? rank(projects, query, 5, locale) : [];
  const text = query.trim();

  const item = (row: Row) => (
    <Command.Item key={row.id} value={row.id} onSelect={() => done(row.run)} className={itemClass}>
      <span className="grid size-6 shrink-0 place-items-center text-on-surface-variant">{row.icon}</span>
      <span className="min-w-0 flex-1 truncate">{row.label}</span>
    </Command.Item>
  );

  return (
    <Command shouldFilter={false} loop label={t.web_palette_label()} className="flex min-h-0 flex-1 flex-col">
      <div className="flex items-center gap-2 border-b border-outline-variant px-4">
        <SearchIcon size={20} className="shrink-0 text-on-surface-variant" />
        <Command.Input
          value={query}
          onValueChange={setQuery}
          placeholder={t.web_palette_placeholder()}
          className="min-h-14 min-w-0 flex-1 bg-transparent text-body-large text-on-surface outline-none placeholder:text-on-surface-variant max-medium:placeholder:text-body-medium"
        />
        <Dialog.Close className="min-h-9 cursor-pointer rounded-sm px-2 text-label-medium text-on-surface-variant hover:bg-state-hover medium:hidden">
          {t.web_dialog_close()}
        </Dialog.Close>
      </div>
      <Command.List className="min-h-0 flex-1 overflow-y-auto overscroll-contain p-2">
        <Command.Empty className="px-3 py-6 text-center text-body-medium text-on-surface-variant">{t.web_palette_empty()}</Command.Empty>
        {shownActions.length > 0 && (
          <Command.Group heading={t.web_palette_group_actions()} className={groupClass}>
            {shownActions.map(item)}
          </Command.Group>
        )}
        {shownGo.length > 0 && (
          <Command.Group heading={t.web_palette_group_go()} className={groupClass}>
            {shownGo.map(item)}
          </Command.Group>
        )}
        {shownProjects.length > 0 && (
          <Command.Group heading={t.nav_tab_projects()} className={groupClass}>
            {shownProjects.map(item)}
          </Command.Group>
        )}
        {tasks.length > 0 && (
          <Command.Group heading={t.web_palette_group_tasks()} className={groupClass}>
            {tasks.map((task) => (
              <Command.Item
                key={`${task.checklistId}-${task.id}`}
                value={`task-${task.checklistId}-${task.id}`}
                onSelect={() => done(() => void navigate({ to: '/p/$id/t/$taskId', params: { id: String(task.checklistId), taskId: task.id } }))}
                className={itemClass}
              >
                <span aria-hidden="true" className="grid size-6 shrink-0 place-items-center">
                  <span className={task.checked ? 'size-3.5 rounded-pill bg-outline' : 'size-3.5 rounded-pill border-2 border-outline'} />
                </span>
                <span className="min-w-0 flex-1">
                  <span className={task.checked ? 'block truncate text-text-faint line-through' : 'block truncate'}>{task.text}</span>
                  <span className="flex items-center gap-1 text-body-small text-on-surface-variant">
                    <FolderIcon size={12} />
                    <span className="truncate">{task.checklistName}</span>
                  </span>
                </span>
              </Command.Item>
            ))}
          </Command.Group>
        )}
        {text && (
          <Command.Group heading={t.nav_chat_fab_content_description()} className={groupClass}>
            <Command.Item value="ask" onSelect={() => done(() => shell.askGisti({ draft: text, send: true }))} className={itemClass}>
              <span className="grid size-6 shrink-0 place-items-center text-primary">
                <SparkleIcon size={18} />
              </span>
              <span className="min-w-0 flex-1 truncate">{t.web_palette_ask(text)}</span>
            </Command.Item>
          </Command.Group>
        )}
      </Command.List>
    </Command>
  );
}
