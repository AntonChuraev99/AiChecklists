// In-app Upgrade dialog (DESIGN_SPEC §6.6, D5): compare Free and Premium, then hand the user to one
// of two ways to pay outside the browser — Google Play or Telegram Stars. It never takes a payment
// and never shows a price it cannot back. Premium reaches the web through `SessionDto.isPremium`;
// when it flips while the dialog is open, the dialog switches to "Paid" by itself.
import { useCallback, useEffect, useId, useRef, useState, type ReactNode } from 'react';
import type { LimitsDto, SessionDto, UpgradeSource } from '../../../data/contract';
import type { Messages } from '../../../generated/i18n';
import { useConnectivity, useLimits, useSession, useTelegramLink, useUsage, valueOf } from '../../data/hooks';
import { POLICY_URLS } from '../../lib/links';
import { AppDialog } from '../../overlays/AppDialog';
import { useT } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { useOverlays } from '../../routing/overlays';
import { GoogleSignInButton, TelegramLogo } from '../../ui/brand';
import { cx } from '../../ui/cx';
import { CheckIcon, ChevronDownIcon, ExternalIcon } from '../../ui/icons';
import { Button, Spinner } from '../../ui/primitives';
import { signInErrorText } from '../signin/signInCopy';
import {
  PLAY_SUBSCRIPTIONS_URL,
  TELEGRAM_PREMIUM_URL,
  compareRows,
  contextLine,
  paywallSourceOf,
  playUrl,
  resolveUpgradeView,
  telegramHref,
  tokenRefreshIn,
  type CompareCell,
  type CompareRowKey,
  type HeldToken,
  type UpgradeView,
} from './upgradeModel';

export function UpgradeDialog({ source }: { source: UpgradeSource | null }) {
  const t = useT();
  const { close } = useOverlays();
  const titleId = useId();
  const open = source !== null;
  // The title follows the state; it is read inside the body, so the body reports it up.
  const [title, setTitle] = useState(t.limit_upgrade());
  useUpgradeAnalytics(source);
  return (
    <AppDialog open={open} onClose={close} title={title} fullOnCompact titleId={titleId}>
      {open && <UpgradeBody source={source} onClose={close} onTitle={setTitle} titleId={titleId} />}
    </AppDialog>
  );
}

/**
 * One `shown` per opening and one `closed` for it. A Premium account sees "manage", not an offer, so
 * it reports nothing. The ref outlives StrictMode's double effect and a change of `source`.
 */
function useUpgradeAnalytics(source: UpgradeSource | null) {
  const store = useStore();
  const isPremium = valueOf(useSession())?.isPremium;
  const opening = useRef<'none' | 'shown' | 'premium'>('none');
  useEffect(() => {
    if (source === null) {
      if (opening.current === 'shown') store.upgradeClosed();
      opening.current = 'none';
      return;
    }
    if (opening.current !== 'none' || isPremium === undefined) return;
    opening.current = isPremium ? 'premium' : 'shown';
    if (!isPremium) store.upgradeShown(paywallSourceOf(source));
  }, [source, isPremium, store]);
}

function titleOf(t: Messages, view: UpgradeView): string {
  if (view === 'premium') return t.web_upgrade_premium_title();
  if (view === 'paid') return t.web_upgrade_paid_title();
  return t.limit_upgrade();
}

function UpgradeBody({
  source,
  onClose,
  onTitle,
  titleId,
}: {
  source: UpgradeSource;
  onClose: () => void;
  onTitle: (title: string) => void;
  titleId: string;
}) {
  const t = useT();
  const store = useStore();
  const session = valueOf(useSession());
  const limits = valueOf(useLimits());
  const usage = valueOf(useUsage());
  const link = valueOf(useTelegramLink());
  const online = valueOf(useConnectivity())?.online ?? true;
  const [noAccount, setNoAccount] = useState(false);
  const [announce, setAnnounce] = useState('');

  // isPremium the first time this dialog saw a Google session (Premium vs just Paid, §6.6.4).
  const baseline = useRef<boolean | null>(null);
  if (session?.kind === 'google' && baseline.current === null) baseline.current = session.isPremium;
  if (session?.kind === 'anonymous') baseline.current = null;
  const view = resolveUpgradeView({ session, premiumBaseline: baseline.current, noAccount });

  useEffect(() => onTitle(titleOf(t, view)), [onTitle, t, view]);
  useEffect(() => {
    if (view !== 'paid') return;
    setAnnounce(t.web_upgrade_paid_on());
    document.getElementById(titleId)?.focus();
  }, [view, t, titleId]);

  // Back from Play / Telegram (or a sleeping tab woke up): re-read the plan once (§6.6.3).
  const signedIn = session?.kind === 'google';
  useEffect(() => {
    if (!signedIn) return;
    const onVisible = () => {
      if (document.visibilityState === 'visible') void store.refreshPlan();
    };
    document.addEventListener('visibilitychange', onVisible);
    return () => document.removeEventListener('visibilitychange', onVisible);
  }, [store, signedIn]);

  const email = session?.googleEmail ?? '';

  return (
    <div className="flex flex-col gap-4">
      <p role="status" className="sr-only">
        {announce}
      </p>
      {(view === 'loading' || view === 'free' || view === 'signed_out') && (
        <>
          {view === 'free' && <ContextText source={source} limits={limits} usage={usage} />}
          <CompareTable limits={limits} showYourPlan={view === 'free'} />
        </>
      )}
      {view === 'signed_out' && <SignedOut online={online} />}
      {view === 'free' && (
        <FreeRoutes
          source={source}
          email={email}
          online={online}
          linked={link}
          onNoAccount={() => setNoAccount(true)}
          onAnnounce={setAnnounce}
          isPremiumNow={() => session?.isPremium ?? false}
        />
      )}
      {view === 'paid' && (
        <div key="paid" className="flex flex-col gap-4 motion-safe:animate-[fade-in_var(--dur-default)_ease-out]">
          <Confirmation title={t.web_upgrade_paid_on()} body={t.web_upgrade_premium_where(email)} />
          <Button variant="primary" onClick={onClose} className="self-start">
            {t.web_upgrade_done()}
          </Button>
        </div>
      )}
      {view === 'premium' && <PremiumState email={email} onClose={onClose} />}
      {(view === 'free' || view === 'signed_out' || view === 'loading') && <LegalRow />}
    </div>
  );
}

function ContextText({ source, limits, usage }: { source: UpgradeSource; limits: LimitsDto | undefined; usage: Parameters<typeof contextLine>[1] }) {
  const t = useT();
  const line = contextLine(source, usage, limits);
  if (!line) return null;
  let text: string;
  switch (line.key) {
    case 'credits':
      text = t.web_upgrade_context_credits();
      break;
    case 'checklists':
      text = t.web_upgrade_context_checklists(line.used, line.limit);
      break;
    case 'fills':
      text = t.web_upgrade_context_fills(line.used, line.limit);
      break;
    case 'reminders':
      text = t.web_upgrade_context_reminders(line.used, line.limit);
      break;
    case 'weekly':
      text = t.web_upgrade_context_weekly(line.used, line.limit);
      break;
    case 'attachments':
      text = t.web_upgrade_context_attachments(line.used, line.limit);
      break;
  }
  return <p className="-mt-2 text-body-large text-on-surface-variant">{text}</p>;
}

// ── Compare table ──────────────────────────────────────────────────────────────────────────────

const ROW_LABEL: Record<CompareRowKey, (t: Messages) => string> = {
  checklists: (t) => t.web_upgrade_row_checklists(),
  fills: (t) => t.web_upgrade_row_fills(),
  reminders: (t) => t.paywall_v1_compare_row_active_reminders(),
  weekly: (t) => t.web_upgrade_row_weekly(),
  attachments: (t) => t.web_upgrade_row_attachments(),
  calendar: (t) => t.web_upgrade_row_calendar(),
  credits: (t) => t.web_upgrade_row_credits(),
};
const ROW_KEYS: CompareRowKey[] = ['checklists', 'fills', 'reminders', 'weekly', 'attachments', 'calendar', 'credits'];

function cellText(t: Messages, cell: CompareCell): ReactNode {
  switch (cell.kind) {
    case 'count':
      return cell.value;
    case 'unlimited':
      return t.web_upgrade_value_unlimited();
    case 'included':
      return t.web_upgrade_value_included();
    case 'not_included':
      return (
        <>
          <span aria-hidden="true">—</span>
          <span className="sr-only">{t.web_upgrade_value_not_included()}</span>
        </>
      );
    case 'credits_start':
      return cell.value === null ? t.web_upgrade_credits_free_unknown() : t.web_upgrade_credits_free(cell.value);
    case 'credits_daily':
      return cell.value === null ? t.web_upgrade_credits_premium_unknown() : t.web_upgrade_credits_premium(cell.value);
  }
}

const premiumTint = 'bg-[color-mix(in_srgb,var(--primary-container)_45%,var(--surface-card))]';

function CompareTable({ limits, showYourPlan }: { limits: LimitsDto | undefined; showYourPlan: boolean }) {
  const t = useT();
  const rows = limits ? compareRows(limits) : null;
  const td = 'px-3 py-2 medium:px-4';
  return (
    <div className="overflow-hidden rounded-group border border-outline-variant bg-surface-card">
      <table className="w-full border-collapse text-left">
        <caption className="sr-only">{t.web_upgrade_table_caption()}</caption>
        <thead className="bg-surface-recessed text-label-large text-on-surface-variant">
          <tr>
            <th scope="col" className={cx(td, 'font-semibold')}>
              {t.web_upgrade_col_feature()}
            </th>
            <th scope="col" className={cx(td, 'text-right font-semibold')}>
              <span className="inline-flex flex-wrap items-center justify-end gap-x-2 gap-y-1">
                {t.web_upgrade_col_free()}
                {showYourPlan && (
                  <span className="hidden rounded-pill bg-surface-card px-2 py-0.5 text-label-small text-on-surface-variant medium:inline">
                    {t.web_upgrade_your_plan()}
                  </span>
                )}
              </span>
            </th>
            <th scope="col" className={cx(td, premiumTint, 'min-w-22 text-right font-bold text-primary')}>
              {t.web_upgrade_col_premium()}
            </th>
          </tr>
        </thead>
        <tbody className="text-body-medium">
          {ROW_KEYS.map((key, i) => {
            const row = rows?.[i];
            return (
              <tr key={key} className="border-t border-outline-variant">
                <th scope="row" className={cx(td, 'font-normal text-on-surface')}>
                  {ROW_LABEL[key](t)}
                </th>
                <td className={cx(td, 'text-right text-on-surface-variant tabular-nums')}>
                  {row ? cellText(t, row.free) : <SkeletonBar />}
                </td>
                <td className={cx(td, premiumTint, 'min-w-22 text-right font-semibold text-on-surface tabular-nums')}>
                  {row ? cellText(t, row.premium) : <SkeletonBar />}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

function SkeletonBar() {
  return <span aria-hidden="true" className="ml-auto block h-3 w-12 animate-pulse rounded-pill bg-surface-container-high motion-reduce:animate-none" />;
}

// ── Signed out ─────────────────────────────────────────────────────────────────────────────────

function SignedOut({ online }: { online: boolean }) {
  const t = useT();
  const store = useStore();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  return (
    <section aria-labelledby="upgrade-signin" className="flex flex-col items-start gap-3">
      <h3 id="upgrade-signin" className="text-title-medium text-on-surface">
        {t.web_upgrade_signin_title()}
      </h3>
      <p className="max-w-(--measure) text-body-medium text-on-surface-variant">{t.web_upgrade_signin_body()}</p>
      <GoogleSignInButton
        label={t.web_create_signin_cta()}
        busy={busy}
        disabled={busy || !online}
        onClick={async () => {
          setBusy(true);
          setError(null);
          const result = await store.signInWithGoogle();
          setBusy(false);
          if (result.ok) return;
          setError(result.reason === 'error' ? t.sign_in_unavailable() : signInErrorText(t, result.reason));
        }}
      />
      {!online && <p className="text-body-small text-on-surface-variant">{t.web_upgrade_offline()}</p>}
      {error && (
        <p role="alert" className="text-body-medium text-error">
          {error}
        </p>
      )}
      <SignedOutPayments />
    </section>
  );
}

/**
 * What a guest will be able to pay with once signed in. Information only: no fill, hover, chevron or
 * link, so the sign-in button above stays the one action.
 */
function SignedOutPayments() {
  const t = useT();
  const stars = valueOf(useLimits())?.telegramPremiumPriceStars ?? null;
  const headingId = useId();
  const item = 'flex min-w-0 flex-col gap-1 rounded-lg border border-outline-variant px-4 py-3';
  const name = 'flex min-h-6 items-center gap-2 text-label-large text-on-surface';
  const price = 'text-body-medium font-semibold text-on-surface tabular-nums';
  const note = 'text-body-small text-on-surface-variant';
  return (
    <div className="flex flex-col gap-2 self-stretch pt-1">
      <h4 id={headingId} className="text-label-large text-on-surface-variant">
        {t.web_upgrade_signin_pay_title()}
      </h4>
      <ul aria-labelledby={headingId} className="grid gap-3 medium:grid-cols-2">
        <li className={item}>
          <p className={name}>{t.web_upgrade_play_title()}</p>
          <p className={price}>{t.web_upgrade_play_price()}</p>
          <p className={note}>{t.web_upgrade_play_terms()}</p>
        </li>
        <li className={item}>
          <p className={name}>
            <TelegramLogo size={24} />
            {t.web_upgrade_tg_title()}
          </p>
          {stars !== null && <p className={price}>{t.web_upgrade_tg_price(stars)}</p>}
          <p className={note}>{t.web_upgrade_tg_lead()}</p>
        </li>
      </ul>
    </div>
  );
}

// ── Free: two routes + Already paid ────────────────────────────────────────────────────────────

function useHeldToken(enabled: boolean, onNoAccount: () => void): HeldToken | null {
  const store = useStore();
  const [token, setToken] = useState<HeldToken | null>(null);
  const [round, setRound] = useState(0);
  useEffect(() => {
    if (!enabled) return;
    let cancelled = false;
    void store.createTelegramLinkToken('premium').then((result) => {
      if (cancelled) return;
      if (result.ok) {
        setToken({ deepLink: result.value.deepLink, expiresAt: Date.now() + result.value.expiresInSec * 1000 });
      } else if (result.reason === 'no_account') {
        onNoAccount();
      } else {
        // Token failed: the button falls back to the plain bot link, no error block (§7).
        console.warn('[Upgrade] telegram token failed', result.reason);
        setToken(null);
      }
    });
    return () => {
      cancelled = true;
    };
  }, [enabled, store, round, onNoAccount]);
  // Replace the token one minute before it expires.
  useEffect(() => {
    if (!enabled || !token) return;
    const timer = window.setTimeout(() => setRound((n) => n + 1), tokenRefreshIn(token, Date.now()));
    return () => window.clearTimeout(timer);
  }, [enabled, token]);
  return enabled ? token : null;
}

function FreeRoutes({
  source,
  email,
  online,
  linked,
  onNoAccount,
  onAnnounce,
  isPremiumNow,
}: {
  source: UpgradeSource;
  email: string;
  online: boolean;
  linked: { linked: boolean; username: string | null } | undefined;
  onNoAccount: () => void;
  onAnnounce: (text: string) => void;
  isPremiumNow: () => boolean;
}) {
  const t = useT();
  const store = useStore();
  const limits = valueOf(useLimits());
  const notLinked = linked !== undefined && !linked.linked;
  const token = useHeldToken(notLinked, onNoAccount);
  const [waiting, setWaiting] = useState<{ play: boolean; tg: boolean }>({ play: false, tg: false });
  const tgHref = telegramHref(linked, token, Date.now());
  const stars = limits?.telegramPremiumPriceStars ?? null;

  const card = 'flex min-w-0 flex-col gap-2 rounded-lg border border-outline-variant bg-surface-card p-4';
  const linkClass =
    'inline-flex min-h-12 items-center gap-2 self-start rounded-button bg-fill-quiet px-4 text-label-large text-on-surface hover:bg-fill-quiet-strong';

  return (
    <>
      <section aria-labelledby="upgrade-pay" className="flex flex-col gap-3">
        <div>
          <h3 id="upgrade-pay" className="text-title-medium text-on-surface">
            {t.web_upgrade_pay_title()}
          </h3>
          <p className="mt-1 text-body-medium text-on-surface-variant">
            {t.web_upgrade_pay_sub('\u0000')
              .split('\u0000')
              .flatMap((part, i) => (i === 0 ? [part] : [<span key={i} className="text-on-surface [overflow-wrap:anywhere]">{email}</span>, part]))}
          </p>
        </div>
        <div className="grid gap-3 medium:grid-cols-2">
          <div className={card}>
            <h4 className="text-title-medium text-on-surface">{t.web_upgrade_play_title()}</h4>
            <p className="text-body-medium font-semibold text-on-surface">{t.web_upgrade_play_price()}</p>
            <p className="text-body-medium text-on-surface-variant">{t.web_upgrade_play_terms()}</p>
            <div className="mt-auto flex flex-col gap-2 pt-2">
              {/* Slot for the official Play badge (needs the owner's OK on the partner-hub terms). */}
              <a
                href={playUrl(source)}
                target="_blank"
                rel="noopener noreferrer"
                data-play-badge-slot=""
                onClick={() => {
                  store.upgradePlayClicked();
                  setWaiting((w) => ({ ...w, play: true }));
                  onAnnounce(t.web_upgrade_play_waiting());
                }}
                className={linkClass}
              >
                {t.web_upgrade_play_badge_alt()}
                <span className="sr-only"> {t.web_upgrade_new_tab()}</span>
                <ExternalIcon size={16} />
              </a>
              {waiting.play && <p className="text-body-small text-on-surface-variant">{t.web_upgrade_play_waiting()}</p>}
            </div>
          </div>
          <div className={card}>
            <h4 className="flex items-center gap-2 text-title-medium text-on-surface">
              <TelegramLogo size={24} />
              {t.web_upgrade_tg_title()}
            </h4>
            <p className="text-body-medium font-semibold text-on-surface">{t.web_upgrade_tg_lead()}</p>
            <p className="text-body-medium text-on-surface-variant">
              {t.web_upgrade_tg_terms()}
              {stars !== null && <span className="block tabular-nums">{t.web_upgrade_tg_price(stars)}</span>}
            </p>
            <div className="mt-auto flex flex-col gap-2 pt-2">
              <a
                href={tgHref}
                target="_blank"
                rel="noopener noreferrer"
                aria-label={t.web_upgrade_tg_cta_a11y()}
                onClick={() => {
                  setWaiting((w) => ({ ...w, tg: true }));
                  onAnnounce(t.web_upgrade_tg_waiting());
                }}
                className={linkClass}
              >
                <TelegramLogo size={24} />
                {t.web_upgrade_tg_cta()}
              </a>
              {waiting.tg ? (
                <div className="flex flex-wrap items-center gap-x-2">
                  <p className="text-body-small text-on-surface-variant">{t.web_upgrade_tg_waiting()}</p>
                  <a href={tgHref} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-10 items-center text-label-large text-primary hover:underline pointer-coarse:min-h-12">
                    {t.web_upgrade_tg_open_again()}
                  </a>
                </div>
              ) : (
                <p className="text-body-small text-on-surface-variant">
                  {linked?.linked ? t.web_upgrade_tg_hint_linked() : t.web_upgrade_tg_hint_not_linked()}
                </p>
              )}
            </div>
          </div>
        </div>
      </section>
      <AlreadyPaid online={online} onAnnounce={onAnnounce} isPremiumNow={isPremiumNow} />
    </>
  );
}

function AlreadyPaid({ online, onAnnounce, isPremiumNow }: { online: boolean; onAnnounce: (text: string) => void; isPremiumNow: () => boolean }) {
  const t = useT();
  const store = useStore();
  const panelId = useId();
  const [open, setOpen] = useState(false);
  const [checking, setChecking] = useState(false);
  const [result, setResult] = useState<string | null>(null);
  const latest = useRef(isPremiumNow);
  latest.current = isPremiumNow;

  const check = useCallback(async () => {
    setChecking(true);
    setResult(null);
    const outcome = await store.refreshPlan();
    setChecking(false);
    if (!outcome.ok) {
      const text = outcome.error.kind === 'offline' ? t.web_upgrade_offline() : t.chat_generic_error();
      setResult(text);
      onAnnounce(text);
      return;
    }
    // Premium switches the dialog to Paid through the session stream; otherwise say so.
    if (!latest.current()) {
      setResult(t.web_upgrade_still_free());
      onAnnounce(t.web_upgrade_still_free());
    }
  }, [store, t, onAnnounce]);

  return (
    <div className="border-t border-outline-variant pt-2">
      <button
        type="button"
        aria-expanded={open}
        aria-controls={panelId}
        onClick={() => setOpen((v) => !v)}
        className="-mx-3 inline-flex min-h-10 cursor-pointer items-center gap-2 rounded-button px-3 text-label-large text-primary hover:bg-state-hover pointer-coarse:min-h-12"
      >
        {t.web_upgrade_paid_toggle()}
        <ChevronDownIcon size={16} className={cx('transition-transform duration-(--dur-fast) motion-reduce:transition-none', open && 'rotate-180')} />
      </button>
      <div id={panelId} hidden={!open} className="flex flex-col gap-2 pt-2 pb-1">
        <p className="text-body-medium text-on-surface">{t.web_upgrade_paid_lead()}</p>
        <ul className="ml-5 list-disc text-body-medium text-on-surface-variant">
          <li>{t.web_upgrade_paid_play()}</li>
          <li>{t.web_upgrade_paid_tg()}</li>
        </ul>
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
          <Button variant="text" disabled={checking || !online} onClick={() => void check()} className="-mx-3 pointer-coarse:min-h-12">
            {checking && <Spinner />}
            {checking ? t.web_upgrade_checking() : t.web_upgrade_check_again()}
          </Button>
          {!online && <span className="text-body-small text-on-surface-variant">{t.web_upgrade_offline()}</span>}
        </div>
        {result && <p className="text-body-medium text-on-surface">{result}</p>}
      </div>
    </div>
  );
}

// ── Premium and Paid ───────────────────────────────────────────────────────────────────────────

function Confirmation({ title, body }: { title: string; body: string }) {
  return (
    <div className="flex items-start gap-4 rounded-lg bg-surface-card p-4">
      <span aria-hidden="true" className="grid size-12 shrink-0 place-items-center rounded-pill bg-success-container text-on-success-container">
        <CheckIcon size={24} />
      </span>
      <div className="min-w-0">
        <p className="text-title-medium text-on-surface">{title}</p>
        <p className="mt-0.5 text-body-medium text-on-surface-variant [overflow-wrap:anywhere]">{body}</p>
      </div>
    </div>
  );
}

function PremiumState({ email, onClose }: { email: string; onClose: () => void }) {
  const t = useT();
  const rows: { href: string; title: string; sub: string; icon?: ReactNode }[] = [
    { href: PLAY_SUBSCRIPTIONS_URL, title: t.web_upgrade_manage_play(), sub: t.web_upgrade_manage_play_sub() },
    { href: TELEGRAM_PREMIUM_URL, title: t.web_upgrade_manage_tg(), sub: t.web_upgrade_manage_tg_sub(), icon: <TelegramLogo size={24} /> },
  ];
  return (
    <div className="flex flex-col gap-4">
      <Confirmation title={t.web_upgrade_premium_have()} body={t.web_upgrade_premium_where(email)} />
      <section aria-labelledby="upgrade-manage" className="flex flex-col gap-2">
        <div>
          <h3 id="upgrade-manage" className="text-title-medium text-on-surface">
            {t.web_upgrade_manage_title()}
          </h3>
          <p className="text-body-medium text-on-surface-variant">{t.web_upgrade_manage_sub()}</p>
        </div>
        <ul className="overflow-hidden rounded-group border border-outline-variant bg-surface-card [&>li+li]:border-t [&>li+li]:border-outline-variant">
          {rows.map((row) => (
            <li key={row.href}>
              <a
                href={row.href}
                target="_blank"
                rel="noopener noreferrer"
                className="flex min-h-14 items-center gap-3 px-4 py-2 hover:bg-state-hover"
              >
                {row.icon}
                <span className="min-w-0 flex-1">
                  <span className="block text-body-large text-on-surface">{row.title}</span>
                  <span className="block text-body-small text-on-surface-variant">{row.sub}</span>
                </span>
                <span className="sr-only">{t.web_upgrade_new_tab()}</span>
                <ExternalIcon size={18} className="shrink-0 text-on-surface-variant" />
              </a>
            </li>
          ))}
        </ul>
      </section>
      <Button variant="primary" onClick={onClose} className="self-start">
        {t.web_upgrade_done()}
      </Button>
    </div>
  );
}

function LegalRow() {
  const t = useT();
  const linkClass = 'inline-flex min-h-10 items-center text-label-medium text-primary hover:underline';
  return (
    <p className="flex flex-wrap gap-x-4">
      <a href={POLICY_URLS.terms} target="_blank" rel="noopener noreferrer" className={linkClass}>
        {t.paywall_terms()}
      </a>
      <a href={POLICY_URLS.privacy} target="_blank" rel="noopener noreferrer" className={linkClass}>
        {t.paywall_privacy()}
      </a>
    </p>
  );
}

/** For the session-typed callers that only need the plan word. */
export function planLabel(t: Messages, session: SessionDto | undefined): string {
  return session?.isPremium ? t.web_plan_premium() : t.web_plan_free();
}
