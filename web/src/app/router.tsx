// Code-based TanStack Router tree for every app route of DESIGN_SPEC §1 "App".
//
// Overlays (`/create`, `/upgrade`) are dialogs OVER the current view, so they live in root search
// params (`?create=<source>`, `?upgrade=1`) and are shown under a masked URL (`/create?source=…`).
// A cold load of `/create?source=link` redirects to Inbox with the dialog open, masked the same way.

import { createRootRoute, createRoute, createRouter, redirect } from '@tanstack/react-router';
import { CREATE_SOURCES, UPGRADE_SOURCES, type CreateSource, type UpgradeSource } from '../data/contract';
import { parseTgLink } from './routing/telegramLink';
import { parseLegacyDeepLink, pickUtm, type UtmParams } from './routing/legacyDeepLink';
import { flag, isoDate, oneOf, parsePlainSearch, stringifyPlainSearch } from './routing/searchParams';
import { RootLayout } from './layout/RootLayout';
import { AppShell } from './layout/AppShell';
import { InboxPage } from './features/inbox/InboxPage';
import { ProjectPage } from './features/project/ProjectPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { CalendarPage } from './features/calendar/CalendarPage';
import { ChatPage } from './features/chat/ChatPage';
import { ProjectsPage } from './features/projects/ProjectsPage';
import { SettingsPage } from './features/settings/SettingsPage';
import { SignInPage } from './features/signin/SignInPage';
import { TemplatePage, TemplatesPage } from './features/templates/TemplatesPage';
import { TodayPage } from './features/today/TodayPage';
import { UpdatesPage } from './features/updates/UpdatesPage';

export interface OverlaySearch {
  create?: CreateSource;
  upgrade?: UpgradeSource;
  /** Bot -> web link token (DESIGN_SPEC 6.6.3), claimed by TelegramLinkClaimer, then dropped. */
  tg_link?: string;
}

/** `?upgrade=<source>`; the legacy `?upgrade=1` (no source) reads as a typed URL. */
export function upgradeSearch(value: unknown): UpgradeSource | undefined {
  return oneOf(UPGRADE_SOURCES, value) ?? (flag(value) ? 'direct' : undefined);
}

const rootRoute = createRootRoute({
  validateSearch: (search: Record<string, unknown>): OverlaySearch => ({
    create: oneOf(CREATE_SOURCES, search.create),
    upgrade: upgradeSearch(search.upgrade),
    tg_link: parseTgLink(search.tg_link),
  }),
  component: RootLayout,
  notFoundComponent: NotFoundPage,
});

const indexRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/',
  beforeLoad: ({ search }) => {
    const legacy = parseLegacyDeepLink(search as Record<string, unknown>);
    if (legacy) {
      throw redirect({
        to: '/templates/$slug',
        params: { slug: legacy.slug },
        search: { use: true, ...legacy.utm },
        replace: true,
      });
    }
    const tgLink = parseTgLink((search as Record<string, unknown>).tg_link);
    throw redirect({ to: '/inbox', search: tgLink ? { tg_link: tgLink } : {}, replace: true });
  },
});

/** Dialog routes: a cold load lands on Inbox with the overlay open, URL masked to the dialog path. */
const createDialogRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/create',
  validateSearch: (search: Record<string, unknown>): { source?: CreateSource } => ({
    source: oneOf(CREATE_SOURCES, search.source),
  }),
  beforeLoad: ({ search }) => {
    const source = search.source ?? 'photo';
    throw redirect({
      to: '/inbox',
      search: { create: source },
      mask: { to: '/create', search: { source } },
      replace: true,
    });
  },
});

const upgradeDialogRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/upgrade',
  beforeLoad: ({ search }) => {
    const source = (search as OverlaySearch).upgrade ?? 'direct';
    throw redirect({ to: '/inbox', search: { upgrade: source }, mask: { to: '/upgrade' }, replace: true });
  },
});

const signInRoute = createRoute({ getParentRoute: () => rootRoute, path: '/signin', component: SignInPage });

/** Pathless layout: everything inside the app shell. */
const appRoute = createRoute({ getParentRoute: () => rootRoute, id: 'app', component: AppShell });

const inboxRoute = createRoute({ getParentRoute: () => appRoute, path: '/inbox', component: InboxPage });
const inboxTaskRoute = createRoute({ getParentRoute: () => appRoute, path: '/inbox/t/$taskId', component: InboxPage });
const todayRoute = createRoute({ getParentRoute: () => appRoute, path: '/today', component: TodayPage });
const todayTaskRoute = createRoute({ getParentRoute: () => appRoute, path: '/today/t/$taskId', component: TodayPage });

export interface CalendarSearch {
  view?: 'week' | 'month';
  date?: string;
}
const calendarRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/calendar',
  validateSearch: (search: Record<string, unknown>): CalendarSearch => ({
    view: oneOf(['week', 'month'] as const, search.view),
    date: isoDate(search.date),
  }),
  component: CalendarPage,
});
const calendarTaskRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/calendar/t/$taskId',
  validateSearch: (search: Record<string, unknown>): CalendarSearch => ({
    view: oneOf(['week', 'month'] as const, search.view),
    date: isoDate(search.date),
  }),
  component: CalendarPage,
});

const projectsRoute = createRoute({ getParentRoute: () => appRoute, path: '/projects', component: ProjectsPage });
const projectRoute = createRoute({ getParentRoute: () => appRoute, path: '/p/$id', component: ProjectPage });
const projectTaskRoute = createRoute({ getParentRoute: () => appRoute, path: '/p/$id/t/$taskId', component: ProjectPage });
const projectFillRoute = createRoute({ getParentRoute: () => appRoute, path: '/p/$id/fill/$fillId', component: ProjectPage });
const projectFillTaskRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/p/$id/fill/$fillId/t/$taskId',
  component: ProjectPage,
});

const templatesRoute = createRoute({ getParentRoute: () => appRoute, path: '/templates', component: TemplatesPage });

export type TemplateSearch = { use?: true } & UtmParams;
const templateRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/templates/$slug',
  validateSearch: (search: Record<string, unknown>): TemplateSearch => ({ use: flag(search.use), ...pickUtm(search) }),
  component: TemplatePage,
});

const chatRoute = createRoute({ getParentRoute: () => appRoute, path: '/chat', component: ChatPage });
const chatThreadRoute = createRoute({ getParentRoute: () => appRoute, path: '/chat/$threadId', component: ChatPage });

const settingsRoute = createRoute({ getParentRoute: () => appRoute, path: '/settings', component: SettingsPage });
const settingsSectionRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/settings/$section',
  beforeLoad: ({ params }) => {
    if (!['account', 'mcp', 'notifications'].includes(params.section)) throw redirect({ to: '/settings', replace: true });
  },
  component: SettingsPage,
});

const updatesRoute = createRoute({ getParentRoute: () => appRoute, path: '/updates', component: UpdatesPage });

export const routeTree = rootRoute.addChildren([
  indexRoute,
  createDialogRoute,
  upgradeDialogRoute,
  signInRoute,
  appRoute.addChildren([
    inboxRoute,
    inboxTaskRoute,
    todayRoute,
    todayTaskRoute,
    calendarRoute,
    calendarTaskRoute,
    projectsRoute,
    projectRoute,
    projectTaskRoute,
    projectFillRoute,
    projectFillTaskRoute,
    templatesRoute,
    templateRoute,
    chatRoute,
    chatThreadRoute,
    settingsRoute,
    settingsSectionRoute,
    updatesRoute,
  ]),
]);

export function createAppRouter() {
  return createRouter({
    routeTree,
    parseSearch: parsePlainSearch,
    stringifySearch: stringifyPlainSearch,
    defaultPreload: 'intent',
    scrollRestoration: true,
  });
}

declare module '@tanstack/react-router' {
  interface Register {
    router: ReturnType<typeof createAppRouter>;
  }
}
