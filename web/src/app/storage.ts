// Per-viewer preferences in localStorage. Every access is guarded: storage can be blocked (private
// mode, disabled site data) and the app must still work, just without remembering.
//
// Keys are `gisti_web_*`: the Kotlin AppDatastore owns `gisti_<datastore name>` JSON snapshots on
// the same origin (ADR §6), so web-only keys stay in their own sub-prefix.

export const STORAGE_KEYS = {
  theme: 'gisti_web_theme',
  locale: 'gisti_web_locale',
  /** The docked chat panel reopens where the user left it (DESIGN_SPEC §3.2). */
  chatOpen: 'gisti_web_chat_open',
  projectsLayout: 'gisti_web_projects_layout',
} as const;

export function readPref(key: string): string | null {
  try {
    return window.localStorage.getItem(key);
  } catch {
    return null;
  }
}

/** @returns false when the value could not be saved (the caller keeps the in-memory value). */
export function writePref(key: string, value: string): boolean {
  try {
    window.localStorage.setItem(key, value);
    return true;
  } catch {
    return false;
  }
}
