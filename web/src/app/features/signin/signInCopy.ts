import type { SignInFailure } from '../../../data/contract';
import type { Messages } from '../../../generated/i18n';

/** The inline error under a sign-in button; null = say nothing (the user closed the popup). */
export function signInErrorText(t: Messages, reason: SignInFailure['reason']): string | null {
  switch (reason) {
    case 'cancelled':
      return null;
    case 'popup_blocked':
      return t.web_upgrade_signin_popup_blocked();
    case 'network':
      return t.sign_in_network();
    case 'unavailable':
      return t.sign_in_unavailable();
    case 'link_failed':
      return t.web_signin_link_failed();
  }
}

/** The same, for any failed sign-in result: a store error (`error`) reads as "unavailable". */
export function signInFailureText(t: Messages, reason: SignInFailure['reason'] | 'error'): string | null {
  return reason === 'error' ? t.sign_in_unavailable() : signInErrorText(t, reason);
}
