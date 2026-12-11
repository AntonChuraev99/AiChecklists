// Settings (DESIGN_SPEC §6.13): Account (sign in / out), Plan, Appearance (theme, language),
// Keyboard (single-key shortcuts switch, WCAG 2.1.4), Telegram status, Claude (MCP) and the legal
// links. /settings/{account|mcp|notifications} scrolls to that section.
import { useParams } from '@tanstack/react-router';
import { useEffect, useId, useState, type ReactNode } from 'react';
import type { LanguagePref, ThemeMode } from '../../../data/contract';
import type { Messages } from '../../../generated/i18n';
import type { LocalePref } from '../../../i18n/locale';
import { useConnectivity, useSession, useSettings, useTelegramLink, valueOf } from '../../data/hooks';
import { PageLayout } from '../../layout/PageLayout';
import { useShell } from '../../layout/ShellContext';
import { MCP_GUIDE_URL, POLICY_URLS } from '../../lib/links';
import { useLocale } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { useTheme, type ThemePref } from '../../providers/ThemeProvider';
import { useOverlays } from '../../routing/overlays';
import { GoogleSignInButton, TelegramLogo } from '../../ui/brand';
import { cx } from '../../ui/cx';
import { ChevronRightIcon, ExternalIcon } from '../../ui/icons';
import { errorMessage } from '../../ui/notices';
import { Button, Switch } from '../../ui/primitives';
import { useToast } from '../../ui/Toast';
import { TELEGRAM_BOT_URL } from '../upgrade/upgradeModel';
import { signInErrorText } from '../signin/signInCopy';

const THEMES: { pref: ThemePref; mode: ThemeMode; label: (t: Messages) => string }[] = [
  { pref: 'system', mode: 'System', label: (t) => t.settings_theme_system() },
  { pref: 'light', mode: 'Light', label: (t) => t.settings_theme_light() },
  { pref: 'dark', mode: 'Dark', label: (t) => t.settings_theme_dark() },
];

const LANGUAGES: { pref: LocalePref & LanguagePref; label: (t: Messages) => string }[] = [
  { pref: 'system', label: (t) => t.settings_language_system() },
  { pref: 'en', label: (t) => t.settings_language_english() },
  { pref: 'ru', label: (t) => t.settings_language_russian() },
  { pref: 'hi', label: (t) => t.settings_language_hindi() },
];

function Section({ id, title, children }: { id: string; title: string; children: ReactNode }) {
  return (
    <section id={`settings-${id}`} aria-labelledby={`settings-${id}-title`} className="scroll-mt-20">
      <h2 id={`settings-${id}-title`} className="mb-2 ml-1 text-title-small text-on-surface-variant">
        {title}
      </h2>
      <div className="overflow-hidden rounded-group border border-outline-variant bg-surface-card [&>*+*]:border-t [&>*+*]:border-outline-variant">
        {children}
      </div>
    </section>
  );
}

function Row({ children, className }: { children: ReactNode; className?: string }) {
  return <div className={cx('flex min-h-14 flex-wrap items-center gap-x-4 gap-y-2 px-4 py-3', className)}>{children}</div>;
}

function Segmented<T extends string>({ label, value, options, onChange }: { label: string; value: T; options: { value: T; label: string }[]; onChange: (v: T) => void }) {
  return (
    <div role="radiogroup" aria-label={label} className="flex flex-wrap gap-1 rounded-[14px] bg-surface-recessed p-1">
      {options.map((o) => (
        <button
          key={o.value}
          type="button"
          role="radio"
          aria-checked={value === o.value}
          onClick={() => onChange(o.value)}
          className={cx(
            'min-h-9 cursor-pointer rounded-[10px] px-3 text-label-large pointer-coarse:min-h-11',
            value === o.value ? 'bg-surface-card text-on-surface shadow-[0_0_0_1px_var(--outline-variant)]' : 'text-on-surface-variant hover:text-on-surface',
          )}
        >
          {o.label}
        </button>
      ))}
    </div>
  );
}

export function SettingsPage() {
  const { t, pref: localePref, setPref: setLocalePref } = useLocale();
  const theme = useTheme();
  const store = useStore();
  const toast = useToast();
  const shell = useShell();
  const { openUpgrade } = useOverlays();
  const session = valueOf(useSession());
  const settings = valueOf(useSettings());
  const link = valueOf(useTelegramLink());
  const online = valueOf(useConnectivity())?.online ?? true;
  const { section } = useParams({ strict: false }) as { section?: string };
  const ids = useId();
  const [busy, setBusy] = useState(false);
  const [signInError, setSignInError] = useState<string | null>(null);

  useEffect(() => {
    if (!section) return;
    document.getElementById(`settings-${section}`)?.scrollIntoView({ block: 'start' });
  }, [section]);

  const save = async (patch: Parameters<typeof store.updateSettings>[0]) => {
    const result = await store.updateSettings(patch);
    if (!result.ok) toast.show({ message: errorMessage(t, result.error, t.error_save_failed()), tone: 'error' });
  };

  const signedIn = session?.kind === 'google';

  return (
    <PageLayout>
      <h1 className="mb-6 text-headline-large text-on-surface">{t.settings_title()}</h1>
      <div className="flex flex-col gap-7">
        <Section id="account" title={t.drawer_account()}>
          {signedIn ? (
            <Row>
              {session.googlePhotoUrl ? (
                <img src={session.googlePhotoUrl} alt="" className="size-10 shrink-0 rounded-pill" referrerPolicy="no-referrer" />
              ) : (
                <span aria-hidden="true" className="grid size-10 shrink-0 place-items-center rounded-pill bg-primary-container text-title-medium text-on-primary-container">
                  {Array.from(session.googleDisplayName ?? session.googleEmail ?? '?')[0]?.toLocaleUpperCase()}
                </span>
              )}
              <div className="min-w-0 flex-[1_1_12rem]">
                <p className="truncate text-body-large text-on-surface">{session.googleDisplayName ?? session.googleEmail}</p>
                <p className="text-body-small break-all text-on-surface-variant">{t.web_settings_signed_in_as(session.googleEmail ?? '')}</p>
              </div>
              <Button
                variant="secondary"
                onClick={async () => {
                  const result = await store.signOut();
                  if (!result.ok) toast.show({ message: errorMessage(t, result.error, t.chat_generic_error()), tone: 'error' });
                }}
              >
                {t.drawer_sign_out()}
              </Button>
            </Row>
          ) : (
            <Row className="items-start">
              <div className="min-w-0 flex-[1_1_16rem]">
                <p className="text-body-large text-on-surface">{t.web_account_guest()}</p>
                <p className="mt-0.5 text-body-medium text-on-surface-variant">{t.web_settings_guest_body()}</p>
                {signInError && (
                  <p role="alert" className="mt-1 text-body-medium text-error">
                    {signInError}
                  </p>
                )}
              </div>
              <GoogleSignInButton
                label={t.web_create_signin_cta()}
                busy={busy}
                disabled={busy || !online || !session}
                onClick={async () => {
                  setBusy(true);
                  setSignInError(null);
                  const result = await store.signInWithGoogle();
                  setBusy(false);
                  if (!result.ok) setSignInError(result.reason === 'error' ? t.sign_in_unavailable() : signInErrorText(t, result.reason));
                }}
              />
            </Row>
          )}
        </Section>

        <Section id="plan" title={t.web_settings_plan()}>
          <Row>
            <div className="min-w-0 flex-1">
              <p className="text-body-large text-on-surface">{session?.isPremium ? t.web_plan_premium() : t.web_plan_free()}</p>
              {session && <p className="text-body-small text-on-surface-variant tabular-nums">{t.credits_display(session.aiCredits)}</p>}
            </div>
            <Button variant={session?.isPremium ? 'secondary' : 'primary'} onClick={() => openUpgrade('settings')}>
              {session?.isPremium ? t.web_settings_manage_plan() : t.web_settings_see_plans()}
            </Button>
          </Row>
        </Section>

        <Section id="appearance" title={t.web_settings_appearance()}>
          <Row>
            <span id={`${ids}-theme`} className="min-w-28 flex-1 text-body-large text-on-surface">
              {t.settings_theme()}
            </span>
            <Segmented
              label={t.settings_theme()}
              value={theme.pref}
              options={THEMES.map((x) => ({ value: x.pref, label: x.label(t) }))}
              onChange={(pref) => {
                theme.setPref(pref);
                void save({ theme: THEMES.find((x) => x.pref === pref)!.mode });
              }}
            />
          </Row>
          <Row>
            <label htmlFor={`${ids}-lang`} className="min-w-28 flex-1 text-body-large text-on-surface">
              {t.settings_language()}
            </label>
            <select
              id={`${ids}-lang`}
              value={localePref}
              onChange={(e) => {
                const pref = e.target.value as LocalePref & LanguagePref;
                setLocalePref(pref);
                void save({ language: pref });
              }}
              className="min-h-10 cursor-pointer rounded-sm border border-outline bg-surface-card px-3 text-body-large text-on-surface pointer-coarse:min-h-12"
            >
              {LANGUAGES.map((l) => (
                <option key={l.pref} value={l.pref}>
                  {l.label(t)}
                </option>
              ))}
            </select>
          </Row>
        </Section>

        <Section id="keyboard" title={t.web_shortcuts_title()}>
          <Row>
            <div className="min-w-0 flex-1">
              <p id={`${ids}-keys`} className="text-body-large text-on-surface">
                {t.web_settings_keyboard()}
              </p>
              <p className="text-body-small text-on-surface-variant">{t.web_settings_keyboard_body()}</p>
            </div>
            <Switch
              checked={settings?.keyboardShortcuts ?? true}
              labelledBy={`${ids}-keys`}
              onChange={(on) => void save({ keyboardShortcuts: on })}
            />
          </Row>
          <button type="button" onClick={shell.openShortcuts} className="flex min-h-12 w-full cursor-pointer items-center gap-3 px-4 text-left text-body-large text-on-surface hover:bg-state-hover">
            <span className="flex-1">{t.web_settings_show_shortcuts()}</span>
            <ChevronRightIcon size={18} className="text-on-surface-variant" />
          </button>
        </Section>

        <Section id="notifications" title={t.telegram_title()}>
          <Row>
            <TelegramLogo size={28} />
            <div className="min-w-0 flex-1">
              <p className="text-body-large text-on-surface">
                {link?.linked
                  ? t.web_settings_telegram_linked(link.username ? `@${link.username}` : t.telegram_linked_no_username())
                  : t.web_settings_telegram_not_linked()}
              </p>
              <p className="text-body-small text-on-surface-variant">{t.telegram_promo_body_web()}</p>
            </div>
            <a
              href={TELEGRAM_BOT_URL}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex min-h-10 items-center gap-1.5 rounded-pill px-3 text-label-large text-primary shadow-[inset_0_0_0_1px_var(--outline)] hover:bg-state-hover"
            >
              {t.telegram_open_bot_cta()}
              <ExternalIcon size={16} />
            </a>
          </Row>
        </Section>

        <Section id="mcp" title={t.mcp_title()}>
          <Row>
            <div className="min-w-0 flex-1">
              <p className="text-body-large text-on-surface">{t.mcp_hero_title()}</p>
              <p className="text-body-small text-on-surface-variant">{t.mcp_requires_google()}</p>
            </div>
            <a
              href={MCP_GUIDE_URL}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex min-h-10 items-center gap-1.5 rounded-pill px-3 text-label-large text-primary shadow-[inset_0_0_0_1px_var(--outline)] hover:bg-state-hover"
            >
              {t.mcp_cta_guide()}
              <ExternalIcon size={16} />
            </a>
          </Row>
        </Section>

        <nav aria-label={t.web_settings_legal()} className="flex flex-wrap gap-x-5 px-1">
          <a href={POLICY_URLS.terms} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-10 items-center text-label-large text-primary hover:underline">
            {t.paywall_terms()}
          </a>
          <a href={POLICY_URLS.privacy} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-10 items-center text-label-large text-primary hover:underline">
            {t.paywall_privacy()}
          </a>
        </nav>
      </div>
    </PageLayout>
  );
}
