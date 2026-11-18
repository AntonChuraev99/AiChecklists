// Temporary app frame for the 3.3 scaffold: skip link, one labelled nav, one main landmark.
// Step 3.4 replaces it with the DESIGN_SPEC §3 shells (AppSidebar ≥ 1024, AppRail 640–1023,
// top bar + BottomPlate < 640) — the landmarks and the nav order stay.
import { Link, Outlet } from '@tanstack/react-router';
import type { Messages } from '../../generated/i18n';
import { useT } from '../providers/LocaleProvider';
import { LogoMark } from '../ui/LogoMark';

type NavPath = '/inbox' | '/today' | '/calendar' | '/projects' | '/templates' | '/chat' | '/updates' | '/settings';

const NAV: { to: NavPath; label: (t: Messages) => string }[] = [
  { to: '/inbox', label: (t) => t.inbox_title() },
  { to: '/today', label: (t) => t.today_title() },
  { to: '/calendar', label: (t) => t.calendar_title() },
  { to: '/projects', label: (t) => t.nav_tab_projects() },
  { to: '/templates', label: (t) => t.templates_title() },
  { to: '/chat', label: (t) => t.nav_ai_chat() },
  { to: '/updates', label: (t) => t.update_feed_title() },
  { to: '/settings', label: (t) => t.settings_title() },
];

export function AppFrame() {
  const t = useT();
  return (
    <div className="flex min-h-dvh flex-col expanded:flex-row">
      <a
        href="#content"
        className="sr-only z-50 rounded-button bg-primary px-4 py-2 text-label-large text-on-primary focus:not-sr-only focus:fixed focus:top-2 focus:left-2"
      >
        {t.web_skip_to_content()}
      </a>
      <nav
        aria-label={t.web_nav_main_label()}
        className="sticky top-0 z-10 flex shrink-0 items-center gap-1 overflow-x-auto border-b border-outline-variant bg-nav-chrome px-3 py-2 expanded:h-dvh expanded:w-(--sidebar-w) expanded:flex-col expanded:items-stretch expanded:gap-0.5 expanded:overflow-y-auto expanded:border-r expanded:border-b-0 expanded:px-3 expanded:py-4"
      >
        <span className="mr-2 flex shrink-0 items-center expanded:mr-0 expanded:mb-4 expanded:px-2">
          <LogoMark label={t.drawer_logo_content_description()} />
        </span>
        {NAV.map((item) => (
          <Link
            key={item.to}
            to={item.to}
            className="flex h-10 shrink-0 items-center rounded-sm px-3 text-label-large whitespace-nowrap text-on-surface-variant transition-colors duration-(--dur-fast) hover:bg-state-hover"
            activeProps={{ className: 'bg-state-selected !text-primary', 'aria-current': 'page' }}
          >
            {item.label(t)}
          </Link>
        ))}
      </nav>
      <main id="content" tabIndex={-1} className="min-w-0 flex-1 outline-none">
        <div className="mx-auto w-full max-w-(--content-max) px-4 py-6 medium:px-6 expanded:py-10">
          <Outlet />
        </div>
      </main>
    </div>
  );
}
