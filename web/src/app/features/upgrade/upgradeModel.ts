// Pure rules of the Upgrade dialog (DESIGN_SPEC §6.6): which state shows, the compare table cells,
// the context line, both route links. No React, no copy — the dialog maps these to i18n.
import type { LimitsDto, SessionDto, TelegramLinkDto, UpgradeSource, UsageDto } from '../../../data/contract';

export type UpgradeView = 'loading' | 'signed_out' | 'free' | 'premium' | 'paid';

/**
 * - `loading`: the session is not resolved yet.
 * - `signed_out`: anonymous, or the Google link failed server-side (`telegram_account` 409 no_account).
 * - `premium`: Premium when the dialog first saw a Google session (opened by a Premium user).
 * - `paid`: `isPremium` turned true while the dialog was open.
 */
export function resolveUpgradeView(input: {
  session: SessionDto | undefined;
  /** isPremium the first time this dialog saw a Google session; null = not seen yet. */
  premiumBaseline: boolean | null;
  noAccount: boolean;
}): UpgradeView {
  const { session, premiumBaseline, noAccount } = input;
  if (!session) return 'loading';
  if (session.kind === 'anonymous' || noAccount) return 'signed_out';
  if (!session.isPremium) return 'free';
  return premiumBaseline === false ? 'paid' : 'premium';
}

export type CompareCell =
  | { kind: 'count'; value: number }
  | { kind: 'unlimited' }
  | { kind: 'included' }
  | { kind: 'not_included' }
  /** AI credits; value null = credits config not loaded ("Limited" / "Refilled daily"). */
  | { kind: 'credits_start'; value: number | null }
  | { kind: 'credits_daily'; value: number | null };

export type CompareRowKey = 'checklists' | 'fills' | 'reminders' | 'weekly' | 'attachments' | 'calendar' | 'credits';

export interface CompareRow {
  key: CompareRowKey;
  free: CompareCell;
  premium: CompareCell;
}

/** The seven rows of §6.6.2, every number from LimitsDto — never a constant. */
export function compareRows(limits: LimitsDto): CompareRow[] {
  const count = (value: number): CompareCell => ({ kind: 'count', value });
  const unlimited: CompareCell = { kind: 'unlimited' };
  return [
    { key: 'checklists', free: count(limits.maxChecklistsFree), premium: unlimited },
    { key: 'fills', free: count(limits.maxFillsPerChecklistFree), premium: unlimited },
    { key: 'reminders', free: count(limits.maxRemindersFree), premium: unlimited },
    { key: 'weekly', free: count(limits.maxWeeklyChecklistsFree), premium: unlimited },
    { key: 'attachments', free: count(limits.maxAttachmentsPerItemFree), premium: unlimited },
    { key: 'calendar', free: { kind: 'not_included' }, premium: { kind: 'included' } },
    {
      key: 'credits',
      free: { kind: 'credits_start', value: limits.freeStartCredits },
      premium: { kind: 'credits_daily', value: limits.premiumDailyCreditsCap },
    },
  ];
}

export type ContextLine =
  | { key: 'checklists' | 'fills' | 'reminders' | 'weekly' | 'attachments'; used: number; limit: number }
  | { key: 'credits' };

/**
 * The context line under the title (§6.6.1), Free state only. A limit notice opened the dialog, so
 * the user is AT that limit: fills and attachments (per checklist / per task, not in UsageDto) read
 * `limit of limit`; the others use the live usage, capped at the limit.
 */
export function contextLine(source: UpgradeSource, usage: UsageDto | undefined, limits: LimitsDto | undefined): ContextLine | null {
  if (source === 'insufficient_credits' || source === 'create_credits') return { key: 'credits' };
  if (!limits) return null;
  const capped = (used: number | undefined, limit: number) => ({ used: Math.min(used ?? limit, limit), limit });
  switch (source) {
    case 'limit_checklists':
      return usage ? { key: 'checklists', ...capped(usage.checklistCount, limits.maxChecklistsFree) } : null;
    case 'limit_reminders':
      return usage ? { key: 'reminders', ...capped(usage.activeReminderCount, limits.maxRemindersFree) } : null;
    case 'limit_weekly':
      return usage ? { key: 'weekly', ...capped(usage.weeklyChecklistCount, limits.maxWeeklyChecklistsFree) } : null;
    case 'limit_fills':
      return { key: 'fills', ...capped(undefined, limits.maxFillsPerChecklistFree) };
    case 'limit_attachments':
      return { key: 'attachments', ...capped(undefined, limits.maxAttachmentsPerItemFree) };
    default:
      return null;
  }
}

/** Gisti on Google Play (same listing as the Android app). */
export const PLAY_LISTING_URL = 'https://play.google.com/store/apps/details?id=com.antonchuraev.aichecklists';
/** TelegramConfig.BOT_URL. */
export const TELEGRAM_BOT_URL = 'https://t.me/gisti_app_bot';
/** The bot's Premium screen: an invoice for a Free account, the subscription for a Premium one. */
export const TELEGRAM_PREMIUM_URL = `${TELEGRAM_BOT_URL}?start=premium`;
/** All Play subscriptions of the signed-in account (the per-SKU link needs the product id). */
export const PLAY_SUBSCRIPTIONS_URL = 'https://play.google.com/store/account/subscriptions';

/**
 * `paywall_shown.source`: the app's value for the same entry, so one series spans both. Entries the
 * app does not have keep the web's own name; a typed URL is the app's "unknown".
 */
const PAYWALL_SOURCE: Record<UpgradeSource, string> = {
  limit_checklists: 'checklist_limit',
  limit_fills: 'detail_fill_limit',
  limit_reminders: 'detail_item_reminder_limit',
  limit_weekly: 'weekly_limit',
  insufficient_credits: 'chat_insufficient_credits',
  create_credits: 'analyze_insufficient_credits',
  update_feed: 'update_feed',
  direct: 'unknown',
  limit_attachments: 'limit_attachments',
  plan_card: 'plan_card',
  settings: 'settings',
  calendar: 'calendar',
};

export const paywallSourceOf = (source: UpgradeSource): string => PAYWALL_SOURCE[source];

/** Play link with the install referrer in the gallery / bot shape (§6.6.3). */
export function playUrl(source: UpgradeSource): string {
  const referrer = `utm_source=web_app&utm_medium=upgrade&utm_campaign=${source}`;
  return `${PLAY_LISTING_URL}&referrer=${encodeURIComponent(referrer)}`;
}

export interface HeldToken {
  deepLink: string;
  /** Epoch ms when the token stops working. */
  expiresAt: number;
}

/** Refresh a prefetched token when under 60 s of its life remain (§6.6.3). */
export const TOKEN_REFRESH_MARGIN_MS = 60_000;

/**
 * The Telegram CTA href, always ready before the click (never `window.open` after an `await`):
 * linked → the bot's Premium screen; a live token → its deep link (`start=premium_<token>`, used as
 * is); otherwise the Premium screen too (the bot answers an unlinked user with its sign-in link back
 * to the web).
 */
export function telegramHref(link: TelegramLinkDto | undefined, token: HeldToken | null, now: number): string {
  if (link?.linked) return TELEGRAM_PREMIUM_URL;
  if (token && token.expiresAt - now > 0) return token.deepLink;
  return TELEGRAM_PREMIUM_URL;
}

/** Milliseconds until the held token must be replaced (0 = now). */
export function tokenRefreshIn(token: HeldToken, now: number): number {
  return Math.max(0, token.expiresAt - TOKEN_REFRESH_MARGIN_MS - now);
}
