// AuthPort on Firebase Auth — the former Compose/wasm web app's `__googleSignIn` / `__authReadyPromise` /
// redirect-return consumer, behaviour unchanged: popup on desktop, redirect on mobile web (and when
// the browser blocks the popup). Error codes go to Kotlin verbatim (PortGoogleAuthRepository maps them).
import type { FirebaseApp } from 'firebase/app';
import {
  GoogleAuthProvider,
  getAuth,
  getRedirectResult,
  onAuthStateChanged,
  signInWithPopup,
  signInWithRedirect,
  signOut,
  type Auth,
  type User,
} from 'firebase/auth';
import { AuthPort, WebAuthUser, WebSignInResult } from 'gisti-shared';

/** getRedirectResult can hang on a slow / blocked network; the session restore must not. */
const REDIRECT_RESULT_TIMEOUT_MS = 5000;
/** How long a redirect that could not start takes to reject (it navigates away otherwise). */
const REDIRECT_START_GRACE_MS = 1500;

export function isMobileWeb(userAgent: string): boolean {
  return /Android|iPhone|iPad|iPod/i.test(userAgent);
}

function toWebUser(user: User): WebAuthUser {
  return new WebAuthUser(user.uid, user.email, user.displayName, user.photoURL);
}

function errorCode(error: unknown): string {
  return (error as { code?: string } | null)?.code ?? 'unknown';
}

function errorMessage(error: unknown): string {
  return (error as { message?: string } | null)?.message ?? String(error);
}

export class FirebaseAuthPort implements AuthPort {
  readonly [AuthPort.Symbol] = true as const;
  private readonly auth: Auth;
  private readonly provider = new GoogleAuthProvider();
  private restored: Promise<WebAuthUser | null> | null = null;

  constructor(app: FirebaseApp, private readonly userAgent: string = navigator.userAgent) {
    this.auth = getAuth(app);
  }

  restoreSession(): Promise<WebAuthUser | null> {
    this.restored ??= this.consumeRedirectResult().then(
      () =>
        new Promise<WebAuthUser | null>((resolve) => {
          const unsubscribe = onAuthStateChanged(this.auth, (user) => {
            unsubscribe();
            resolve(user ? toWebUser(user) : null);
          });
        }),
    );
    return this.restored;
  }

  async signInWithGoogle(): Promise<WebSignInResult> {
    if (isMobileWeb(this.userAgent)) return this.redirect();
    try {
      const result = await signInWithPopup(this.auth, this.provider);
      return new WebSignInResult(toWebUser(result.user), null, null, false);
    } catch (error) {
      if (errorCode(error) === 'auth/popup-blocked') return this.redirect();
      return new WebSignInResult(null, errorCode(error), errorMessage(error), false);
    }
  }

  async getIdToken(): Promise<string | null> {
    return (await this.auth.currentUser?.getIdToken()) ?? null;
  }

  signOut(): Promise<void> {
    return signOut(this.auth);
  }

  /** The page navigates to Google; the result arrives after the reload through restoreSession(). */
  private async redirect(): Promise<WebSignInResult> {
    // signInWithRedirect never resolves on success (the page unloads); it rejects quickly when the
    // redirect cannot start. Wait a moment for that rejection, then report "redirecting".
    const started = signInWithRedirect(this.auth, this.provider).then(
      () => new WebSignInResult(null, null, null, true),
      (error: unknown) => new WebSignInResult(null, errorCode(error), errorMessage(error), false),
    );
    const leaving = new Promise<WebSignInResult>((resolve) =>
      setTimeout(() => resolve(new WebSignInResult(null, null, null, true)), REDIRECT_START_GRACE_MS),
    );
    return Promise.race([started, leaving]);
  }

  /** After a redirect sign-in, Firebase needs getRedirectResult() once on the returning page load. */
  private async consumeRedirectResult(): Promise<void> {
    let timer: ReturnType<typeof setTimeout> | undefined;
    const timeout = new Promise<null>((resolve) => {
      timer = setTimeout(() => {
        console.warn(`[AuthRedirect] getRedirectResult timed out after ${REDIRECT_RESULT_TIMEOUT_MS} ms`);
        resolve(null);
      }, REDIRECT_RESULT_TIMEOUT_MS);
    });
    try {
      await Promise.race([getRedirectResult(this.auth), timeout]);
    } catch (error) {
      console.warn('[AuthRedirect]', errorCode(error), errorMessage(error));
    } finally {
      clearTimeout(timer);
    }
  }
}
