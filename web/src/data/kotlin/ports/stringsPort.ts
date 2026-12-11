// StringsPort on the web i18n bundle (generated from the same strings.xml, ADR §8): the texts the
// shared Kotlin logic produces itself (chat replies, the Inbox name, default checklist names).
// Synchronous by contract, so it serves the messages already in memory and follows the UI language
// lazily: LocaleProvider sets `<html lang>`; a change loads that locale's bundle, and until it has
// arrived the previous language answers.
import { en, loadMessages, LOCALES, type Locale, type Messages } from '../../../generated/i18n';
import { StringsPort } from 'gisti-shared';

type MessageFn = (...args: never[]) => string;

function asLocale(tag: string): Locale {
  const base = tag.toLowerCase().split('-')[0];
  return LOCALES.find((l) => l === base) ?? 'en';
}

export class WebStringsPort implements StringsPort {
  readonly [StringsPort.Symbol] = true as const;
  private locale: Locale = 'en';
  private messages: Messages = en;
  private loading: Locale | null = null;

  constructor(private readonly currentLocale: () => string = () => document.documentElement.lang || 'en') {}

  /** Loads [locale] now — the store calls it at boot so the first texts are already localized. */
  async use(locale: Locale): Promise<void> {
    try {
      const messages = await loadMessages(locale);
      this.locale = locale;
      this.messages = messages;
    } catch (error) {
      console.error('[i18n] strings port could not load', locale, error);
    }
  }

  text(resName: string, args: string[]): string {
    const fn = this.lookup(resName);
    if (!fn) {
      console.error(`[i18n] missing string "${resName}"`);
      return resName;
    }
    return (fn as (...a: string[]) => string)(...args);
  }

  plural(resName: string, count: number): string {
    const fn = this.lookup(resName);
    if (!fn) {
      console.error(`[i18n] missing plural "${resName}"`);
      return String(count);
    }
    // `(count)` when %1$d is the only placeholder, else `(quantity, a1, …)` — Kotlin's contract is
    // "%d replaced by count", so every argument is the count.
    return (fn as (...a: number[]) => string)(...Array.from({ length: Math.max(fn.length, 1) }, () => count));
  }

  formatDateTime(epochMs: number): string {
    return new Intl.DateTimeFormat(this.locale, {
      weekday: 'long',
      month: 'long',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    }).format(new Date(epochMs));
  }

  formatDay(epochMs: number): string {
    return new Intl.DateTimeFormat(this.locale, { weekday: 'long', month: 'long', day: 'numeric' }).format(
      new Date(epochMs),
    );
  }

  private lookup(resName: string): MessageFn | undefined {
    this.followUiLocale();
    const fn = (this.messages as unknown as Record<string, MessageFn | undefined>)[resName];
    return typeof fn === 'function' ? fn : undefined;
  }

  private followUiLocale(): void {
    const wanted = asLocale(this.currentLocale());
    if (wanted === this.locale || wanted === this.loading) return;
    this.loading = wanted;
    void this.use(wanted).finally(() => {
      if (this.loading === wanted) this.loading = null;
    });
  }
}
