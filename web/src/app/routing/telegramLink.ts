// `?tg_link=<token>`: the bot's sign-in link back to the web (DESIGN_SPEC §6.6.3 fallback path). The
// web claims the token once the session is a Google one; an anonymous visitor signs in first, so the
// token waits in sessionStorage across the /signin round trip.

/** Tokens are URL-safe base64 / hex from the CF; anything else is not ours and is dropped. */
const TOKEN_RE = /^[A-Za-z0-9_-]{8,128}$/;

export const TG_LINK_STORAGE_KEY = 'gisti_web_tg_link';

export function parseTgLink(value: unknown): string | undefined {
  if (typeof value !== 'string') return undefined;
  const token = value.trim();
  return TOKEN_RE.test(token) ? token : undefined;
}

/** What the claimer does with a token, given the session. */
export type TgLinkStep = 'claim' | 'sign_in' | 'wait';

export function tgLinkStep(sessionKind: 'anonymous' | 'google' | undefined): TgLinkStep {
  if (sessionKind === 'google') return 'claim';
  if (sessionKind === 'anonymous') return 'sign_in';
  return 'wait';
}

export function readPendingTgLink(): string | null {
  try {
    return parseTgLink(window.sessionStorage.getItem(TG_LINK_STORAGE_KEY)) ?? null;
  } catch {
    return null;
  }
}

export function writePendingTgLink(token: string | null): void {
  try {
    if (token) window.sessionStorage.setItem(TG_LINK_STORAGE_KEY, token);
    else window.sessionStorage.removeItem(TG_LINK_STORAGE_KEY);
  } catch {
    // Storage blocked: the claim still runs in this page; only the /signin round trip loses it.
  }
}
