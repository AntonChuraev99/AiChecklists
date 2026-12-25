import { describe, expect, it, vi } from 'vitest';
import type { GistiStore } from '../../../data/contract';
import { en } from '../../../generated/i18n';
import { announceRedirectSignIn } from './redirectSignIn';

type Outcome = Awaited<ReturnType<GistiStore['takeRedirectSignInResult']>>;

/** Hands the outcome out once, like the real store. */
function fakeStore(outcome: Outcome, googleEmail: string | null = null) {
  let left = outcome;
  const take = vi.fn(() => {
    const value = left;
    left = null;
    return Promise.resolve(value);
  });
  const unsubscribe = vi.fn();
  const store = {
    takeRedirectSignInResult: take,
    subscribeSession: (onValue: (session: { googleEmail: string | null }) => void) => {
      onValue({ googleEmail });
      return unsubscribe;
    },
  } as unknown as GistiStore;
  return { store, take, unsubscribe };
}

const flush = () => new Promise((resolve) => setTimeout(resolve, 0));

async function shownFor(outcome: Outcome, email: string | null = null) {
  const show = vi.fn();
  announceRedirectSignIn(fakeStore(outcome, email).store, en, show);
  await flush();
  return show.mock.calls.map(([toast]) => [toast.message, toast.tone]);
}

describe('announceRedirectSignIn', () => {
  it('asks once and shows once when the effect runs twice (StrictMode)', async () => {
    const { store, take } = fakeStore({ ok: false, reason: 'link_failed' });
    const show = vi.fn();
    announceRedirectSignIn(store, en, show);
    announceRedirectSignIn(store, en, show);
    await flush();
    expect(take).toHaveBeenCalledTimes(1);
    expect(show).toHaveBeenCalledTimes(1);
  });

  it('says what failed', async () => {
    expect(await shownFor({ ok: false, reason: 'link_failed' })).toEqual([[en.web_signin_link_failed(), 'error']]);
    expect(await shownFor({ ok: false, reason: 'unavailable' })).toEqual([[en.sign_in_unavailable(), 'error']]);
    expect(await shownFor({ ok: false, reason: 'network' })).toEqual([[en.sign_in_network(), 'error']]);
  });

  it('says nothing for no redirect or a cancelled one', async () => {
    expect(await shownFor(null)).toEqual([]);
    expect(await shownFor({ ok: false, reason: 'cancelled' })).toEqual([]);
  });

  it('names the account after a success and lets go of the session stream', async () => {
    const { store, unsubscribe } = fakeStore({ ok: true }, 'alex@example.com');
    const show = vi.fn();
    announceRedirectSignIn(store, en, show);
    await flush();
    expect(show.mock.calls[0]?.[0].message).toBe(en.web_settings_signed_in_as('alex@example.com'));
    expect(unsubscribe).toHaveBeenCalledTimes(1);
  });

  it('confirms a success without an e-mail', async () => {
    expect(await shownFor({ ok: true })).toEqual([[en.google_sign_in_success(), undefined]]);
  });
});
