// Sidebar (DESIGN_SPEC §3.1, ≥ 1024): account, the four views, Projects with New list, Updates,
// Settings and the plan card. The same content fills the compact "Overview" sheet.
import { Link } from '@tanstack/react-router';
import { useState } from 'react';
import type { ChecklistSummaryDto } from '../../data/contract';
import { useChecklists, useLimits, useSession, useUpdates, useUsage, valueOf } from '../data/hooks';
import { NewProjectDialog } from '../features/project/NewProjectDialog';
import { useT } from '../providers/LocaleProvider';
import { useOverlays } from '../routing/overlays';
import { PlusIcon } from '../ui/icons';
import { errorMessage } from '../ui/notices';
import { InlineNotice, ListAvatar, Progress } from '../ui/primitives';
import { AccountButton } from './AccountButton';
import { FOOTER_NAV, PRIMARY_NAV, type NavEntry } from './nav';

const rowClass = 'flex h-10 items-center gap-3 rounded-button px-2 text-label-large transition-colors duration-(--dur-fast)';
const idleRow = { className: 'font-medium text-on-surface-variant hover:bg-state-hover' };
/** The open section is a white tile with a hairline; its label is heavier, so state is not colour alone. */
const activeRow = {
  className: 'bg-surface-card font-semibold text-on-surface shadow-[0_0_0_1px_var(--outline-variant)] [&>svg]:text-primary',
  'aria-current': 'page' as const,
};

function Count({ n }: { n: number }) {
  if (n <= 0) return null;
  return <span className="ml-auto text-label-medium text-on-surface-variant tabular-nums">{n > 99 ? '99+' : n}</span>;
}

function NavRow({ entry, count, dot, onNavigate }: { entry: NavEntry; count?: number; dot?: string; onNavigate?: () => void }) {
  const t = useT();
  return (
    <Link to={entry.to} className={rowClass} inactiveProps={idleRow} activeProps={activeRow} onClick={onNavigate}>
      <entry.Icon size={20} />
      <span className="min-w-0 flex-1 truncate">{entry.label(t)}</span>
      {count !== undefined && <Count n={count} />}
      {dot && <span role="img" aria-label={dot} className="ml-auto size-2 rounded-pill bg-primary" />}
    </Link>
  );
}

function ProjectRow({ list, onNavigate }: { list: ChecklistSummaryDto; onNavigate?: () => void }) {
  return (
    <Link to="/p/$id" params={{ id: String(list.id) }} className={rowClass} inactiveProps={idleRow} activeProps={activeRow} onClick={onNavigate}>
      <ListAvatar name={list.name} paletteIndex={list.paletteIndex} size={20} />
      <span className="min-w-0 flex-1 truncate text-body-medium">{list.name}</span>
      <Count n={list.openCount} />
    </Link>
  );
}

/** Free plan: lists used against the cap + Upgrade. Premium: one quiet line. */
function PlanCard() {
  const t = useT();
  const { openUpgrade } = useOverlays();
  const session = valueOf(useSession());
  const limits = valueOf(useLimits());
  const usage = valueOf(useUsage());
  if (!session || !limits || !usage) return null;
  if (session.isPremium) {
    return <p className="px-2 text-label-medium text-on-surface-variant">{t.web_plan_premium()}</p>;
  }
  const used = Math.min(usage.checklistCount, limits.maxChecklistsFree);
  return (
    <div className="p-2">
      <p className="text-label-medium text-on-surface-variant">{t.web_plan_free()}</p>
      <p className="mt-1 text-body-medium text-on-surface">{t.main_free_lists_used(used, limits.maxChecklistsFree)}</p>
      <Progress value={used} max={limits.maxChecklistsFree} label={t.main_free_lists_used(used, limits.maxChecklistsFree)} className="mt-2" />
      <button type="button" onClick={() => openUpgrade('plan_card')} className="mt-2 min-h-10 cursor-pointer text-label-large text-primary hover:underline">
        {t.web_upgrade_unlimited()}
      </button>
    </div>
  );
}

export function SidebarContent({ onNavigate, showAccount = true }: { onNavigate?: () => void; showAccount?: boolean }) {
  const t = useT();
  const session = valueOf(useSession());
  const lists = useChecklists();
  const updates = valueOf(useUpdates());
  const [creating, setCreating] = useState(false);
  const inbox = lists.status === 'ready' ? lists.value.find((l) => l.isInbox) : undefined;
  const projects = lists.status === 'ready' ? lists.value.filter((l) => !l.isInbox) : [];
  const unread = updates?.some((g) => g.unread) ?? false;

  return (
    <div className="flex min-h-full flex-col gap-1">
      {showAccount && <AccountButton session={session} variant="sidebar" />}
      <nav aria-label={t.web_nav_main_label()} className="mt-2 flex flex-col gap-0.5">
        {PRIMARY_NAV.map((entry) => (
          <NavRow key={entry.to} entry={entry} count={entry.to === '/inbox' ? inbox?.openCount : undefined} onNavigate={onNavigate} />
        ))}
      </nav>

      <section aria-labelledby="sidebar-projects" className="mt-4 flex flex-col gap-0.5">
        <div className="flex h-10 items-center justify-between pl-2">
          <Link
            id="sidebar-projects"
            to="/projects"
            onClick={onNavigate}
            className="inline-flex min-h-10 min-w-10 items-center text-title-small"
            inactiveProps={{ className: 'text-on-surface-variant hover:text-on-surface' }}
            activeProps={{ className: 'text-on-surface', 'aria-current': 'page' }}
          >
            {t.nav_tab_projects()}
          </Link>
          <button
            type="button"
            onClick={() => setCreating(true)}
            aria-label={t.main_prompt_new_list()}
            title={t.main_prompt_new_list()}
            className="grid size-10 shrink-0 cursor-pointer place-items-center rounded-button text-on-surface-variant hover:bg-state-hover pointer-coarse:size-12"
          >
            <PlusIcon size={18} />
          </button>
        </div>
        {lists.status === 'error' && (
          <InlineNotice tone="error" title={errorMessage(t, lists.error, t.main_error_title())} className="mx-1" />
        )}
        {projects.map((list) => (
          <ProjectRow key={list.id} list={list} onNavigate={onNavigate} />
        ))}
      </section>

      <div className="mt-auto flex flex-col gap-0.5 pt-6">
        {FOOTER_NAV.map((entry) => (
          <NavRow
            key={entry.to}
            entry={entry}
            dot={entry.to === '/updates' && unread ? t.web_updates_unread() : undefined}
            onNavigate={onNavigate}
          />
        ))}
        <div className="mt-3">
          <PlanCard />
        </div>
      </div>

      <NewProjectDialog open={creating} onClose={() => setCreating(false)} onCreated={onNavigate} />
    </div>
  );
}

export function AppSidebar() {
  return (
    <aside className="sticky top-0 flex h-dvh w-(--sidebar-w) shrink-0 flex-col overflow-y-auto bg-nav-chrome px-3 pt-3 pb-4">
      <SidebarContent />
    </aside>
  );
}

