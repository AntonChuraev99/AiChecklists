// `screen_view` of the web app: path → screen. Names are the app's `AnalyticsScreens`
// (core/common/api AnalyticsEvents.kt), so one series spans Android, the former Compose/wasm web app and this one.
// The last group has no screen_view in the app and is named in the same style.

export type ScreenName =
  | 'inbox'
  | 'projects'
  | 'checklist_detail'
  | 'fill_detail'
  | 'templates'
  | 'update_feed'
  // Web only.
  | 'today'
  | 'calendar'
  | 'template_preview'
  | 'settings'
  | 'sign_in';

export interface Screen {
  name: ScreenName;
  /** Changes when the screen does: another project is another screen, an open task is not. */
  key: string;
}

const screen = (name: ScreenName, id?: string): Screen => ({ name, key: id === undefined ? name : `${name}:${id}` });

/**
 * The screen a path shows, or null when it is not a screen of its own: `/`, the dialog URLs
 * (`/create`, `/upgrade`), `/chat` (the chat is a panel; it reports itself when it opens) and
 * unknown paths.
 */
export function screenOf(pathname: string): Screen | null {
  const [root, id, sub, subId] = pathname.split('/').filter(Boolean);
  switch (root) {
    case 'inbox':
    case 'today':
    case 'calendar':
    case 'projects':
      return screen(root);
    case 'p':
      if (!id) return null;
      return sub === 'fill' && subId ? screen('fill_detail', subId) : screen('checklist_detail', id);
    case 'templates':
      return id ? screen('template_preview', id) : screen('templates');
    case 'updates':
      return screen('update_feed');
    case 'settings':
      return screen('settings');
    case 'signin':
      return screen('sign_in');
    default:
      return null;
  }
}
