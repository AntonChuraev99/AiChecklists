# Mobile web Google sign-in: the account link must survive the redirect

**Date:** 2026-12-25 · **Category:** auth / web · **Status:** fixed in `fix(web): link Google account after redirect sign-in`

## Symptom

On the React web app (`app.gisti-ai.com`) on a phone: "Sign in with Google" opens the account chooser, the user picks an account, the page comes back — and shows the sign-in screen again. Desktop sign-in works.

## Root cause

- Desktop uses `signInWithPopup`; mobile (`Android|iPhone|iPad|iPod` UA) uses `signInWithRedirect` (`web/src/data/kotlin/ports/authPort.ts`), so the page unloads and reloads.
- The account link — `userDataRepository.linkGoogleAccount(idToken, platform)`, which sets `UserData.isGoogleLinked` — ran only inside `SessionCoordinatorImpl.signInWithGoogle()`, after the sign-in call returned a user. On the redirect path that call never returns a user: the page is gone.
- After the reload `GistiWebStore.start()` only called `restoreSession()`: Firebase restored the user (`authState = Authenticated`), `observeAndConverge()` switched `USER_ID_KEY` to the canonical doc, but nothing linked. `SessionState.kind` is `GOOGLE` only when `isGoogleLinked`, so the UI stayed a guest.
- The wasm web app had the same contract (`init.js.template` fire-and-forget `getRedirectResult`); it went unnoticed because the web had almost no users.

## Fix

- `SessionCoordinator.completeGoogleLinkAfterRestore(trackFunnel)` — if Firebase is authenticated and `UserData.isGoogleLinked == false`, links through the same post-sign-in path as the popup (`getIdToken → linkGoogleAccount → login_success | login_failed`). `null` = nothing to link.
- `shared/src/jsMain/kotlin/com/antonchuraev/homesearchchecklist/shared/web/WebRedirectSignIn.kt` (web only): writes a `web_google_redirect_pending` flag to DataStore before the sign-in call (the page may unload inside it), and on every page load runs `restoreSession()` then `completeGoogleLinkAfterRestore(trackFunnel = <flag>)`. Users already stuck in the half-signed-in state are linked on their next load, without funnel events.
- A redirect start is a typed `SignInRedirectStartedException` (`core/auth/api/SignInError.kt`) and no longer logs `login_failed`; the `login_started` → one terminal pair closes on the next load.
- The pending flag is read and cleared **before** `restoreSession()`, and the restore-time link is skipped while a sign-in started in the same page is still running. Otherwise a desktop click inside the restore window (`getRedirectResult` can hang up to its timeout) produced two terminals for one `login_started`, or a second `linkGoogleAccount`. `signIn` never waits for the restore: the popup must open inside the user-gesture window.
- The outcome of a returning redirect reaches the UI: `GistiWebStore.takeRedirectSignInResult()` (TS: `takeRedirectSignInResult(): Promise<Result<undefined, SignInFailure> | null>` in `web/src/data/contract.ts`) hands it out once; the app root shows it as a toast. Without it a failed link after the redirect was the original symptom again, just silent.
- Android never calls the new method; its sign-in path is unchanged.

## Rule for the future

Any step that must follow a sign-in (link, register, sync start) cannot live only in the continuation of the sign-in call on web: a redirect flow ends in a different page load. Put it behind a check that runs on restore ("authenticated but not linked → link"), and test it as a restore scenario, not as a sign-in scenario.

## Tests

- `feature/paywall/data/src/commonTest/kotlin/com/antonchuraev/homesearchchecklist/feature/paywall/domain/session/SessionCoordinatorTest.kt` — the `afterRestore…` tests (link once and the session becomes GOOGLE; already linked; no Firebase user; link fails) and `redirectStart_isNotALoginFailure_theFunnelStaysOpen`.
- `shared/src/jsTest/kotlin/com/antonchuraev/homesearchchecklist/shared/web/WebRedirectSignInTest.kt` — restore runs before the link; a redirect start leaves the pending flag set.

## Not covered

- Real-device check on Android Chrome and iOS Safari after deploy.
- Desktop Safari: the DataStore write adds an async hop before `signInWithPopup`; Chrome keeps the user gesture for about 5 s (приблизительно, источник: HTML user-activation model), Safari is stricter. If the popup is blocked, the port falls back to redirect.
