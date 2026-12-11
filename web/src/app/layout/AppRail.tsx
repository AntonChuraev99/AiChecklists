// Navigation rail (DESIGN_SPEC §3.1, 640–1023): 72 wide, icon + short label per destination.
import { Link } from '@tanstack/react-router';
import { useChecklists, valueOf } from '../data/hooks';
import { useT } from '../providers/LocaleProvider';
import { LogoMark } from '../ui/LogoMark';
import { FOOTER_NAV, PRIMARY_NAV, PROJECTS_NAV, type NavEntry } from './nav';

function RailItem({ entry, badge }: { entry: NavEntry; badge?: number }) {
  const t = useT();
  return (
    <Link
      to={entry.to}
      className="group flex w-full flex-col items-center gap-1 py-1 text-label-small text-on-surface-variant"
      activeProps={{ className: 'is-active !text-on-surface', 'aria-current': 'page' }}
    >
      <span className="relative grid h-8 w-14 place-items-center rounded-pill transition-colors duration-(--dur-fast) group-hover:bg-state-hover group-[.is-active]:bg-state-selected group-[.is-active]:text-primary">
        <entry.Icon size={22} />
        {badge !== undefined && badge > 0 && (
          <span className="absolute -top-1 right-1 min-w-4 rounded-pill bg-primary px-1 text-center text-[10px] leading-4 font-semibold text-on-primary tabular-nums">
            {badge > 99 ? '99+' : badge}
          </span>
        )}
      </span>
      <span className="max-w-full truncate px-1">{entry.label(t)}</span>
    </Link>
  );
}

export function AppRail() {
  const t = useT();
  const inbox = valueOf(useChecklists())?.find((l) => l.isInbox);
  return (
    <nav
      aria-label={t.web_nav_main_label()}
      className="sticky top-0 flex h-dvh w-(--rail-w) shrink-0 flex-col items-center gap-3 overflow-y-auto border-r border-docked-seam bg-nav-chrome py-3"
    >
      <div className="mb-2 grid h-10 place-items-center">
        <LogoMark label={t.drawer_logo_content_description()} />
      </div>
      {PRIMARY_NAV.slice(0, 3).map((entry) => (
        <RailItem key={entry.to} entry={entry} badge={entry.to === '/inbox' ? inbox?.openCount : undefined} />
      ))}
      <RailItem entry={PROJECTS_NAV} />
      <RailItem entry={PRIMARY_NAV[3]!} />
      <div className="mt-auto flex w-full flex-col gap-3">
        {FOOTER_NAV.map((entry) => (
          <RailItem key={entry.to} entry={entry} />
        ))}
      </div>
    </nav>
  );
}
