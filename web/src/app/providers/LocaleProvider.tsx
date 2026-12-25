import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { en, loadMessages, type Locale, type Messages } from '../../generated/i18n';
import { parseLocalePref, resolveLocale, type LocalePref } from '../../i18n/locale';
import { STORAGE_KEYS, readPref, writePref } from '../storage';

interface LocaleContextValue {
  pref: LocalePref;
  locale: Locale;
  /** Typed message functions for the active locale (missing keys fall back to EN). */
  t: Messages;
  setPref(pref: LocalePref): void;
}

const LocaleContext = createContext<LocaleContextValue | null>(null);

function browserLanguages(): readonly string[] {
  return typeof navigator === 'undefined' ? [] : navigator.languages ?? [navigator.language];
}

export function LocaleProvider({ children }: { children: ReactNode }) {
  const [pref, setPrefState] = useState<LocalePref>(() => parseLocalePref(readPref(STORAGE_KEYS.locale)));
  const locale = resolveLocale(pref, browserLanguages());
  // Messages are keyed by the locale they belong to, so a stale load can never be shown.
  const [loaded, setLoaded] = useState<{ locale: Locale; t: Messages }>({ locale: 'en', t: en });
  const [booted, setBooted] = useState(locale === 'en');

  useEffect(() => {
    document.documentElement.lang = locale;
    if (loaded.locale === locale) return;
    let cancelled = false;
    loadMessages(locale)
      .then((t) => {
        if (cancelled) return;
        setLoaded({ locale, t });
        setBooted(true);
      })
      .catch((error: unknown) => {
        // The chunk failed to load (offline, stale deploy): show EN rather than a blank app.
        console.error('[i18n] failed to load messages for', locale, error);
        if (cancelled) return;
        setLoaded({ locale, t: en });
        setBooted(true);
      });
    return () => {
      cancelled = true;
    };
  }, [locale, loaded.locale]);

  const setPref = useCallback((next: LocalePref) => {
    setPrefState(next);
    writePref(STORAGE_KEYS.locale, next);
  }, []);

  const value = useMemo(
    () => ({ pref, locale: loaded.locale, t: loaded.t, setPref }),
    [pref, loaded, setPref],
  );
  // Hold the first paint until a non-EN locale has loaded, so a Hindi user never sees an EN flash.
  // Later switches keep the previous language on screen until the new one arrives.
  if (!booted) return null;
  return <LocaleContext.Provider value={value}>{children}</LocaleContext.Provider>;
}

export function useLocale(): LocaleContextValue {
  const value = useContext(LocaleContext);
  if (!value) throw new Error('useLocale outside LocaleProvider');
  return value;
}

/** Shorthand: `const t = useT(); t.inbox_title()`. */
export function useT(): Messages {
  return useLocale().t;
}
