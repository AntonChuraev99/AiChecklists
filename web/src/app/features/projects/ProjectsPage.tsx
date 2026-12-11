// Projects (DESIGN_SPEC §6.5): every list except Inbox, as a card grid or a compact list (the
// choice persists). Card = avatar, name, progress, open count / next reminder. New project opens
// the shared name dialog (Free limit notice in place).
import { Link } from '@tanstack/react-router';
import { useState } from 'react';
import type { ChecklistSummaryDto } from '../../../data/contract';
import { useChecklists, useLimits, useSession, useUsage, valueOf } from '../../data/hooks';
import { PageLayout } from '../../layout/PageLayout';
import { formatDueLabel } from '../../lib/dates';
import { useNow } from '../../lib/useNow';
import { useLocale } from '../../providers/LocaleProvider';
import { STORAGE_KEYS, readPref, writePref } from '../../storage';
import { cx } from '../../ui/cx';
import { BellIcon, FolderIcon, PlusIcon } from '../../ui/icons';
import { errorMessage } from '../../ui/notices';
import { Button, EmptyState, GroupPlate, InlineNotice, ListAvatar, Progress, SkeletonPlate } from '../../ui/primitives';
import { NewProjectDialog } from '../project/NewProjectDialog';
import { intlLocaleOf } from '../tasks/TaskRow';

type Layout = 'grid' | 'list';

export function ProjectsPage() {
  const { t } = useLocale();
  const lists = useChecklists();
  const session = valueOf(useSession());
  const limits = valueOf(useLimits());
  const usage = valueOf(useUsage());
  const [layout, setLayoutState] = useState<Layout>(() => (readPref(STORAGE_KEYS.projectsLayout) === 'list' ? 'list' : 'grid'));
  const [creating, setCreating] = useState(false);
  const setLayout = (next: Layout) => {
    setLayoutState(next);
    writePref(STORAGE_KEYS.projectsLayout, next);
  };
  const projects = lists.status === 'ready' ? lists.value.filter((l) => !l.isInbox).sort((a, b) => a.position - b.position) : [];
  const freeLine =
    session && !session.isPremium && limits && usage
      ? t.main_free_lists_used(Math.min(usage.checklistCount, limits.maxChecklistsFree), limits.maxChecklistsFree)
      : null;

  return (
    <PageLayout wide={layout === 'grid'}>
      <header className="mb-5 flex flex-wrap items-end justify-between gap-x-4 gap-y-3">
        <div>
          <h1 className="text-headline-large text-on-surface">{t.projects_title()}</h1>
          {lists.status === 'ready' && (
            <p className="mt-1 text-body-medium text-on-surface-variant">
              {t.projects_count(projects.length)}
              {freeLine && ` · ${freeLine}`}
            </p>
          )}
        </div>
        <div className="flex items-center gap-2">
          <div role="radiogroup" aria-label={t.web_projects_view()} className="flex rounded-pill bg-surface-recessed p-1">
            {(['grid', 'list'] as const).map((v) => (
              <button
                key={v}
                type="button"
                role="radio"
                aria-checked={layout === v}
                onClick={() => setLayout(v)}
                className={cx(
                  'min-h-8 cursor-pointer rounded-pill px-3 text-label-large pointer-coarse:min-h-10',
                  layout === v ? 'bg-surface-card text-on-surface shadow-[0_0_0_1px_var(--outline-variant)]' : 'text-on-surface-variant hover:text-on-surface',
                )}
              >
                {v === 'grid' ? t.web_projects_grid() : t.web_projects_list()}
              </button>
            ))}
          </div>
          <Button variant="primary" onClick={() => setCreating(true)}>
            <PlusIcon size={18} />
            {t.projects_add_checklist()}
          </Button>
        </div>
      </header>

      {lists.status === 'loading' && <SkeletonPlate rows={3} label={t.web_loading()} />}
      {lists.status === 'error' && <InlineNotice tone="error" title={errorMessage(t, lists.error, t.main_error_title())} />}
      {lists.status === 'ready' && projects.length === 0 && (
        <EmptyState icon={<FolderIcon size={40} />} title={t.projects_empty_title()} body={t.projects_empty_description()}>
          <Button variant="primary" onClick={() => setCreating(true)}>
            {t.projects_add_checklist()}
          </Button>
        </EmptyState>
      )}
      {projects.length > 0 &&
        (layout === 'grid' ? (
          <ul className="grid grid-cols-1 gap-3 medium:grid-cols-2 wide:grid-cols-3">
            {projects.map((list) => (
              <li key={list.id}>
                <ProjectCard list={list} />
              </li>
            ))}
          </ul>
        ) : (
          <GroupPlate label={t.projects_title()}>
            {projects.map((list) => (
              <li key={list.id}>
                <ProjectListRow list={list} />
              </li>
            ))}
          </GroupPlate>
        ))}

      <NewProjectDialog open={creating} onClose={() => setCreating(false)} />
    </PageLayout>
  );
}

function useMeta(list: ChecklistSummaryDto): { progress: string; reminder: string | null } {
  const { t, locale } = useLocale();
  const now = useNow();
  const done = list.totalCount - list.openCount;
  const progress =
    list.totalCount === 0 ? t.projects_no_items() : list.openCount === 0 ? t.projects_complete() : t.projects_progress(done, list.totalCount);
  const due = list.repeatNextAt ?? list.reminderAt;
  return { progress, reminder: due !== null ? formatDueLabel(due, { locale: intlLocaleOf(locale), now }) : null };
}

function ProjectCard({ list }: { list: ChecklistSummaryDto }) {
  const meta = useMeta(list);
  return (
    <Link
      to="/p/$id"
      params={{ id: String(list.id) }}
      className="flex h-full min-h-32 flex-col gap-3 rounded-lg border border-outline-variant bg-surface-card p-4 transition-colors duration-(--dur-fast) hover:bg-state-hover"
    >
      <span className="flex min-w-0 items-center gap-3">
        <ListAvatar name={list.name} paletteIndex={list.paletteIndex} size={40} />
        <span className="line-clamp-2 min-w-0 text-title-medium break-words text-on-surface">{list.name}</span>
      </span>
      <span className="mt-auto flex flex-col gap-2">
        <Progress value={list.totalCount - list.openCount} max={Math.max(1, list.totalCount)} label={meta.progress} />
        <span className="flex flex-wrap items-center justify-between gap-x-3 text-body-small text-on-surface-variant">
          <span className="tabular-nums">{meta.progress}</span>
          {meta.reminder && (
            <span className="inline-flex items-center gap-1 tabular-nums">
              <BellIcon size={13} />
              {meta.reminder}
            </span>
          )}
        </span>
      </span>
    </Link>
  );
}

function ProjectListRow({ list }: { list: ChecklistSummaryDto }) {
  const meta = useMeta(list);
  return (
    <Link to="/p/$id" params={{ id: String(list.id) }} className="flex min-h-14 items-center gap-3 px-4 py-2 hover:bg-state-hover">
      <ListAvatar name={list.name} paletteIndex={list.paletteIndex} size={24} />
      <span className="min-w-0 flex-1">
        <span className="block truncate text-body-large text-on-surface">{list.name}</span>
        <span className="flex flex-wrap gap-x-3 text-body-small text-on-surface-variant">
          <span className="tabular-nums">{meta.progress}</span>
          {meta.reminder && (
            <span className="inline-flex items-center gap-1 tabular-nums">
              <BellIcon size={13} />
              {meta.reminder}
            </span>
          )}
        </span>
      </span>
      {list.openCount > 0 && <span className="text-label-medium text-on-surface-variant tabular-nums">{list.openCount}</span>}
    </Link>
  );
}
