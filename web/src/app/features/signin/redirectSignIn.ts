// The page that a redirect sign-in (mobile web) came back to says how it ended, once. The claim and
// the delivery live outside React: the store hands the result out ONCE, so an effect that StrictMode
// unmounts must neither ask twice nor drop the answer.
import type { GistiStore, SessionDto } from '../../../data/contract';
import type { Messages } from '../../../generated/i18n';
import type { ToastInput } from '../../ui/Toast';
import { signInFailureText } from './signInCopy';

/** Longer than the default: the person has just come back from another page. */
const NOTICE_MS = 10_000;

const claimed = new WeakSet<GistiStore>();

export function announceRedirectSignIn(store: GistiStore, t: Messages, show: (toast: ToastInput) => void): void {
  if (claimed.has(store)) return;
  claimed.add(store);
  void store
    .takeRedirectSignInResult()
    .then((result) => {
      if (!result) return;
      if (!result.ok) {
        const message = signInFailureText(t, result.reason);
        if (message) show({ message, tone: 'error', duration: NOTICE_MS });
        return;
      }
      onceSession(store, (session) => {
        const email = session?.googleEmail;
        show({
          message: email ? t.web_settings_signed_in_as(email) : t.google_sign_in_success(),
          duration: NOTICE_MS,
        });
      });
    })
    .catch((error: unknown) => console.error('[signin] redirect result failed', error));
}

/** The current session, one time; null if it cannot be read. */
function onceSession(store: GistiStore, onSession: (session: SessionDto | null) => void): void {
  let done = false;
  let unsubscribe: (() => void) | undefined;
  const finish = (session: SessionDto | null) => {
    if (done) return;
    done = true;
    unsubscribe?.();
    onSession(session);
  };
  unsubscribe = store.subscribeSession(finish, () => finish(null));
  // The value arrived during subscribe, before there was anything to unsubscribe with.
  if (done) unsubscribe();
}
