/**
 * `/start` deep links: the `start` parameter parser and the "link the account, then sell" flow.
 *
 * `https://t.me/gisti_app_bot?start=…`
 *   (empty)            welcome
 *   premium            the `/premium` screen
 *   <token>            link the account
 *   premium_<token>    link the account, then the `/premium` screen (51 chars, Telegram allows 64)
 */

import { InternalApiError, type TelegramLink } from "./backend";
import type { Strings } from "./i18n";
import type { KvStore } from "./queue";

/** Shape of the one-time link token (contract: 32 random bytes, base64url, 43 chars). */
const TOKEN_RE = /^[A-Za-z0-9_-]{16,64}$/;
/** Exactly 43 chars after the prefix, so a plain token that happens to start with "premium_" stays a token. */
const PREMIUM_TOKEN_RE = /^premium_([A-Za-z0-9_-]{43})$/;

export type StartArg =
  | { kind: "welcome" }
  | { kind: "premium" }
  | { kind: "link"; token: string }
  | { kind: "premium_link"; token: string }
  | { kind: "invalid" };

export function parseStartArg(arg: string): StartArg {
  if (!arg) return { kind: "welcome" };
  if (arg === "premium") return { kind: "premium" };
  const token = PREMIUM_TOKEN_RE.exec(arg)?.[1];
  if (token) return { kind: "premium_link", token };
  return TOKEN_RE.test(arg) ? { kind: "link", token: arg } : { kind: "invalid" };
}

/** One key per chat, overwritten by the next `premium_<token>` link. */
export const PREMIUM_START_KEY = "premiumStart";

/** The account step of this update is over; only the subscription screen (and the offer) is left. */
interface PremiumStartMark {
  updateId: number;
  /** The token this chat itself has spent; it stays in the chat's own storage and is one-time. */
  token: string;
  /** False when the tap found an account linked earlier: nothing to announce or offer. */
  linkedNow: boolean;
  googleUid: string | null;
}

export interface PremiumLinkDeps {
  store: Pick<KvStore, "get" | "put">;
  /** `consume_app_token`; throws InternalApiError on a refusal. */
  consume: (token: string) => Promise<Record<string, unknown>>;
  getLink: () => Promise<TelegramLink | null>;
  send: (text: string) => Promise<void>;
  showPremium: () => Promise<void>;
  /** Best-effort, never throws. */
  offerChannel: (googleUid: string | null) => Promise<void>;
  /** `tg_link_completed`; never throws. */
  trackLinked: (creditUserId: string | null) => Promise<void>;
}

const str = (v: unknown): string | null => (typeof v === "string" ? v : null);

/**
 * `premium_<token>`: «connected» → the subscription screen → the reminder channel offer.
 *
 * A failed subscription screen throws, so the queue replays the whole update. The mark, stored right
 * after «connected», makes the replay skip to that screen: no second «connected» and no «link
 * expired» for a token the first attempt has already used.
 */
export async function linkThenPremium(
  deps: PremiumLinkDeps,
  s: Strings,
  token: string,
  updateId: number,
  attempt: number,
): Promise<void> {
  const stored = await deps.store.get<PremiumStartMark>(PREMIUM_START_KEY);
  let mark = stored?.updateId === updateId ? stored : null;
  if (!mark) {
    const account = await resolveAccount(deps, s, token, attempt, stored);
    if (!account) return;
    if (account.linkedNow) await deps.send(s.linked);
    mark = { updateId, token, linkedNow: account.linkedNow, googleUid: account.googleUid };
    await deps.store.put(PREMIUM_START_KEY, mark);
    if (account.linkedNow) await deps.trackLinked(account.creditUserId);
  }
  await deps.showPremium();
  if (mark.linkedNow) await deps.offerChannel(mark.googleUid);
}

interface Account {
  linkedNow: boolean;
  googleUid: string | null;
  creditUserId: string | null;
}

/** Consume the token. Null = refused, and the user has been told why. */
async function resolveAccount(
  deps: PremiumLinkDeps,
  s: Strings,
  token: string,
  attempt: number,
  stored: PremiumStartMark | undefined,
): Promise<Account | null> {
  try {
    const r = await deps.consume(token);
    return { linkedNow: true, googleUid: str(r["google_uid"]), creditUserId: str(r["credit_user_id"]) };
  } catch (e) {
    if (!(e instanceof InternalApiError)) throw e;
    if (e.status === 409) {
      await deps.send(s.noAccount);
      return null;
    }
    if (e.status !== 404 && e.status !== 410) throw e;
    // Only a token spent HERE may lead to the account linked here. Any other one (expired, or used by
    // another Telegram) was minted for an account this chat may not be linked to, and the payment
    // would go to the wrong one.
    const link = e.code === "token_used" ? await deps.getLink() : null;
    const spentHere = stored?.token === token;
    // With a mark: the same account must still be linked. Without one: a retry whose earlier attempt
    // used the token, but «connected» never went out.
    const sells = spentHere ? link?.googleUid === stored.googleUid : attempt > 1;
    if (!link || !sells) {
      await deps.send(s.premiumLinkExpired);
      return null;
    }
    return { linkedNow: !spentHere, googleUid: link.googleUid, creditUserId: link.creditUserId };
  }
}
