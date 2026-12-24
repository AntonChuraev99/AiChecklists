import { describe, expect, it } from 'vitest';
import type { LimitsDto, SessionDto } from '../../../data/contract';
import { DEFAULT_LIMITS } from '../../../data/mock/seed';
import {
  TELEGRAM_BOT_URL,
  compareRows,
  contextLine,
  playUrl,
  resolveUpgradeView,
  telegramHref,
  tokenRefreshIn,
} from './upgradeModel';

const google: SessionDto = {
  userId: 'u',
  kind: 'google',
  googleEmail: 'a@example.com',
  googleDisplayName: 'A',
  googlePhotoUrl: null,
  isPremium: false,
  aiCredits: 10,
  isOnboardingPassed: true,
};

describe('resolveUpgradeView', () => {
  it('is loading until the session resolves', () => {
    expect(resolveUpgradeView({ session: undefined, premiumBaseline: null, noAccount: false })).toBe('loading');
  });

  it('is signed out for an anonymous session and for a failed Google link', () => {
    expect(resolveUpgradeView({ session: { ...google, kind: 'anonymous' }, premiumBaseline: null, noAccount: false })).toBe('signed_out');
    expect(resolveUpgradeView({ session: google, premiumBaseline: false, noAccount: true })).toBe('signed_out');
  });

  it('tells a Premium user who opened the dialog from one who just paid', () => {
    expect(resolveUpgradeView({ session: google, premiumBaseline: false, noAccount: false })).toBe('free');
    const premium = { ...google, isPremium: true };
    expect(resolveUpgradeView({ session: premium, premiumBaseline: true, noAccount: false })).toBe('premium');
    expect(resolveUpgradeView({ session: premium, premiumBaseline: false, noAccount: false })).toBe('paid');
    // Baseline not captured yet (the first emission is already Premium) → treated as opened by Premium.
    expect(resolveUpgradeView({ session: premium, premiumBaseline: null, noAccount: false })).toBe('premium');
  });
});

describe('compareRows', () => {
  it('takes every Free number from LimitsDto, so unusual values show through', () => {
    const odd: LimitsDto = { ...DEFAULT_LIMITS, maxChecklistsFree: 7, maxFillsPerChecklistFree: 9, freeStartCredits: 1500, premiumDailyCreditsCap: 2500 };
    const rows = compareRows(odd);
    expect(rows.map((r) => r.key)).toEqual(['checklists', 'fills', 'reminders', 'weekly', 'attachments', 'calendar', 'credits']);
    expect(rows[0]!.free).toEqual({ kind: 'count', value: 7 });
    expect(rows[1]!.free).toEqual({ kind: 'count', value: 9 });
    expect(rows[6]).toEqual({ key: 'credits', free: { kind: 'credits_start', value: 1500 }, premium: { kind: 'credits_daily', value: 2500 } });
  });

  it('leaves the credits numbers empty while the credits config is missing', () => {
    const rows = compareRows({ ...DEFAULT_LIMITS, freeStartCredits: null, premiumDailyCreditsCap: null });
    expect(rows[6]!.free).toEqual({ kind: 'credits_start', value: null });
    expect(rows[6]!.premium).toEqual({ kind: 'credits_daily', value: null });
  });
});

describe('contextLine', () => {
  const usage = { checklistCount: 4, activeReminderCount: 12, weeklyChecklistCount: 1 };
  it('uses live usage, capped at the limit', () => {
    expect(contextLine('limit_checklists', usage, DEFAULT_LIMITS)).toEqual({ key: 'checklists', used: 4, limit: 5 });
    expect(contextLine('limit_reminders', usage, DEFAULT_LIMITS)).toEqual({ key: 'reminders', used: 5, limit: 5 });
  });

  it('reads fills and attachments as limit of limit (per entity, not in usage)', () => {
    expect(contextLine('limit_fills', usage, { ...DEFAULT_LIMITS, maxFillsPerChecklistFree: 9 })).toEqual({ key: 'fills', used: 9, limit: 9 });
    expect(contextLine('limit_attachments', undefined, DEFAULT_LIMITS)).toEqual({ key: 'attachments', used: 3, limit: 3 });
  });

  it('has a credits line and no line for neutral sources', () => {
    expect(contextLine('insufficient_credits', undefined, undefined)).toEqual({ key: 'credits' });
    expect(contextLine('plan_card', usage, DEFAULT_LIMITS)).toBeNull();
    expect(contextLine('settings', usage, DEFAULT_LIMITS)).toBeNull();
  });
});

describe('route links', () => {
  it('puts the source into the Play install referrer', () => {
    expect(playUrl('limit_fills')).toBe(
      'https://play.google.com/store/apps/details?id=com.antonchuraev.aichecklists&referrer=utm_source%3Dweb_app%26utm_medium%3Dupgrade%26utm_campaign%3Dlimit_fills',
    );
  });

  it('opens the Premium screen of the bot, or the deep link while a token lives', () => {
    const premium = 'https://t.me/gisti_app_bot?start=premium';
    const token = { deepLink: `${TELEGRAM_BOT_URL}?start=premium_abc`, expiresAt: 1_000_000 };
    expect(telegramHref({ linked: true, username: 'x' }, token, 0)).toBe(premium);
    expect(telegramHref({ linked: false, username: null }, token, 999_999)).toBe(token.deepLink);
    expect(telegramHref({ linked: false, username: null }, token, 1_000_000)).toBe(premium);
    expect(telegramHref(undefined, null, 0)).toBe(premium);
  });

  it('refreshes the token one minute before it expires', () => {
    expect(tokenRefreshIn({ deepLink: '', expiresAt: 600_000 }, 0)).toBe(540_000);
    expect(tokenRefreshIn({ deepLink: '', expiresAt: 600_000 }, 590_000)).toBe(0);
  });
});
