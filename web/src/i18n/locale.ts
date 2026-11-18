import { LOCALES, type Locale } from '../generated/i18n';

export type LocalePref = 'system' | Locale;

export function parseLocalePref(raw: string | null): LocalePref {
  return raw === 'system' || (LOCALES as readonly string[]).includes(raw ?? '') ? (raw as LocalePref) : 'system';
}

/** First supported language in the browser's preference list (`hi-IN` → `hi`), else EN. */
export function resolveLocale(pref: LocalePref, browserLanguages: readonly string[]): Locale {
  if (pref !== 'system') return pref;
  for (const tag of browserLanguages) {
    const base = tag.toLowerCase().split('-')[0];
    const match = LOCALES.find((l) => l === base);
    if (match) return match;
  }
  return 'en';
}
