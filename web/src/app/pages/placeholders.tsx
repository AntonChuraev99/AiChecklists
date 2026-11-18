// Placeholder pages for every app route; step 3.4 replaces them screen by screen.
import { Link, useParams, useSearch } from '@tanstack/react-router';
import { useCallback } from 'react';
import { CREATE_SOURCES, type ChecklistSummaryDto, type InboxSectionKind, type InboxViewDto } from '../../data/contract';
import type { Messages } from '../../generated/i18n';
import { useFlow } from '../../data/useFlow';
import { useLocale, useT } from '../providers/LocaleProvider';
import { useStore } from '../providers/StoreProvider';
import { useTheme, type ThemePref } from '../providers/ThemeProvider';
import { useOverlays } from '../routing/overlays';
import { idParam } from '../routing/searchParams';
import { PlaceholderPage } from '../ui/PlaceholderPage';
import type { LocalePref } from '../../i18n/locale';
import { sourceLabel } from '../overlays/CreateDialog';

function sectionTitle(t: Messages, kind: InboxSectionKind): string {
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

function TaskPanelNote() {
  const t = useT();
  const { taskId } = useParams({ strict: false });
  if (!taskId) return null;
  return (
    <aside aria-label={t.web_task_details_title()} className="rounded-md border border-outline-variant bg-surface-card p-4">
      <h2 className="text-title-medium text-on-surface">{t.web_task_details_title()}</h2>
      <p className="mt-1 truncate text-body-medium text-on-surface-variant">{taskId}</p>
    </aside>
  );
}

export function InboxPage() {
  const t = useT();
  const store = useStore();
  const { openCreate, openUpgrade } = useOverlays();
  const inbox = useFlow<InboxViewDto>(useCallback((onValue, onError) => store.subscribeInbox(onValue, onError), [store]));
  return (
    <PlaceholderPage title={t.inbox_title()}>
      {inbox.status === 'ready' && (
        <ul className="flex flex-wrap gap-2" aria-label={t.inbox_title()}>
          {inbox.value.sections.map((section) => (
            <li key={section.kind} className="rounded-pill bg-surface-recessed px-3 py-1 text-label-medium text-on-surface-variant">
              {sectionTitle(t, section.kind)} {section.tasks.length}
            </li>
          ))}
        </ul>
      )}
      <div className="flex flex-wrap gap-2">
        {CREATE_SOURCES.map((source) => (
          <button
            key={source}
            type="button"
            onClick={() => openCreate(source)}
            className="h-10 rounded-button border border-outline px-4 text-label-large text-on-surface hover:bg-state-hover"
          >
            {sourceLabel(t, source)}
          </button>
        ))}
        <button
          type="button"
          onClick={openUpgrade}
          className="h-10 rounded-button bg-primary px-4 text-label-large text-on-primary"
        >
          {t.premium_banner_upgrade()}
        </button>
      </div>
      <TaskPanelNote />
    </PlaceholderPage>
  );
}

export function TodayPage() {
  const t = useT();
  return (
    <PlaceholderPage title={t.today_title()}>
      <TaskPanelNote />
    </PlaceholderPage>
  );
}

export function CalendarPage() {
  const t = useT();
  const { view, date } = useSearch({ strict: false });
  return (
    <PlaceholderPage title={t.calendar_title()}>
      {(view || date) && (
        <p className="text-body-medium text-on-surface-variant">
          {[view, date].filter(Boolean).join(' · ')}
        </p>
      )}
    </PlaceholderPage>
  );
}

export function ProjectsPage() {
  const t = useT();
  const store = useStore();
  const lists = useFlow<ChecklistSummaryDto[]>(
    useCallback((onValue, onError) => store.subscribeChecklists(onValue, onError), [store]),
  );
  return (
    <PlaceholderPage title={t.nav_tab_projects()}>
      {lists.status === 'ready' && (
        <ul className="flex flex-col gap-1">
          {lists.value
            .filter((list) => !list.isInbox)
            .map((list) => (
              <li key={list.id}>
                <Link
                  to="/p/$id"
                  params={{ id: String(list.id) }}
                  className="text-body-large text-primary underline-offset-2 hover:underline"
                >
                  {list.name}
                </Link>
              </li>
            ))}
        </ul>
      )}
    </PlaceholderPage>
  );
}

export function ProjectPage() {
  const t = useT();
  const store = useStore();
  const params = useParams({ strict: false });
  const checklistId = idParam(params.id ?? '');
  const fillId = params.fillId ? idParam(params.fillId) : null;
  const project = useFlow(
    useCallback(
      (onValue: Parameters<typeof store.subscribeProject>[2], onError: Parameters<typeof store.subscribeProject>[3]) => {
        if (checklistId === null) {
          onError({ kind: 'not_found' });
          return () => {};
        }
        return store.subscribeProject(checklistId, fillId, onValue, onError);
      },
      [store, checklistId, fillId],
    ),
  );
  const title = project.status === 'ready' ? project.value.checklist.name : t.web_project_title();
  return (
    <PlaceholderPage title={title}>
      {project.status === 'error' && <p className="text-body-medium text-error">{t.checklist_not_found()}</p>}
      <TaskPanelNote />
    </PlaceholderPage>
  );
}

export function TemplatesPage() {
  const t = useT();
  return <PlaceholderPage title={t.templates_title()} />;
}

export function TemplatePage() {
  const t = useT();
  const { slug } = useParams({ strict: false });
  const { use } = useSearch({ strict: false });
  return (
    <PlaceholderPage title={t.web_template_title()}>
      <p className="truncate text-body-large text-on-surface">{slug}</p>
      {use && <p className="text-body-medium text-on-surface-variant">{t.web_template_use_pending()}</p>}
    </PlaceholderPage>
  );
}

export function ChatPage() {
  const t = useT();
  return <PlaceholderPage title={t.nav_ai_chat()} />;
}

export function UpdatesPage() {
  const t = useT();
  return <PlaceholderPage title={t.update_feed_title()} />;
}

export function SignInPage() {
  const t = useT();
  return (
    <main id="content" className="mx-auto w-full max-w-(--content-max) px-4 py-10">
      <PlaceholderPage title={t.drawer_sign_in()} />
    </main>
  );
}

const THEME_OPTIONS: ThemePref[] = ['system', 'light', 'dark'];
const LOCALE_OPTIONS: LocalePref[] = ['system', 'en', 'ru', 'hi'];

export function SettingsPage() {
  const t = useT();
  const { pref: themePref, setPref: setThemePref } = useTheme();
  const { pref: localePref, setPref: setLocalePref } = useLocale();
  const themeLabel = (p: ThemePref) =>
    p === 'light' ? t.settings_theme_light() : p === 'dark' ? t.settings_theme_dark() : t.settings_theme_system();
  const localeLabel = (p: LocalePref) =>
    p === 'en'
      ? t.settings_language_english()
      : p === 'ru'
        ? t.settings_language_russian()
        : p === 'hi'
          ? t.settings_language_hindi()
          : t.settings_language_system();
  return (
    <PlaceholderPage title={t.settings_title()}>
      <fieldset className="flex flex-col gap-1">
        <legend className="mb-1 text-title-small text-on-surface">{t.settings_theme()}</legend>
        {THEME_OPTIONS.map((p) => (
          <label key={p} className="flex h-10 items-center gap-3 text-body-large text-on-surface">
            <input type="radio" name="theme" checked={themePref === p} onChange={() => setThemePref(p)} className="size-4 accent-primary" />
            {themeLabel(p)}
          </label>
        ))}
      </fieldset>
      <label className="flex flex-col gap-1 text-title-small text-on-surface">
        {t.settings_language()}
        <select
          value={localePref}
          onChange={(e) => setLocalePref(e.target.value as LocalePref)}
          className="h-10 max-w-xs rounded-sm border border-outline bg-surface-card px-3 text-body-large"
        >
          {LOCALE_OPTIONS.map((p) => (
            <option key={p} value={p}>
              {localeLabel(p)}
            </option>
          ))}
        </select>
      </label>
    </PlaceholderPage>
  );
}
