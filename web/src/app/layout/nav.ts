import type { Messages } from '../../generated/i18n';
import { CalendarIcon, InboxIcon, TemplatesIcon, TodayIcon, FolderIcon, UpdatesIcon, SettingsIcon } from '../ui/icons';

export type NavPath = '/inbox' | '/today' | '/calendar' | '/projects' | '/templates' | '/updates' | '/settings';

export interface NavEntry {
  to: NavPath;
  label: (t: Messages) => string;
  Icon: typeof InboxIcon;
}

/** Sidebar order (DESIGN_SPEC §3.1): the four views, then Projects as its own section. */
export const PRIMARY_NAV: NavEntry[] = [
  { to: '/inbox', label: (t) => t.inbox_title(), Icon: InboxIcon },
  { to: '/today', label: (t) => t.today_title(), Icon: TodayIcon },
  { to: '/calendar', label: (t) => t.calendar_title(), Icon: CalendarIcon },
  { to: '/templates', label: (t) => t.templates_title(), Icon: TemplatesIcon },
];

export const PROJECTS_NAV: NavEntry = { to: '/projects', label: (t) => t.nav_tab_projects(), Icon: FolderIcon };

export const FOOTER_NAV: NavEntry[] = [
  { to: '/updates', label: (t) => t.update_feed_title(), Icon: UpdatesIcon },
  { to: '/settings', label: (t) => t.settings_title(), Icon: SettingsIcon },
];
