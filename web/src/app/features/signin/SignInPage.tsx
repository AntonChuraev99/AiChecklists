// /signin (DESIGN_SPEC §6.14): one card outside the shell — logo, why to sign in, the Google button.
// Signing in keeps what the anonymous session already holds on this device (the store links the
// anonymous account). The Telegram bot sends unlinked users here with `?tg_link=`; RootLayout claims
// the token once the session is Google.
import { Link, useNavigate } from '@tanstack/react-router';
import { useState } from 'react';
import { useConnectivity, useSession, valueOf } from '../../data/hooks';
import { POLICY_URLS } from '../../lib/links';
import { useT } from '../../providers/LocaleProvider';
import { useStore } from '../../providers/StoreProvider';
import { GoogleSignInButton } from '../../ui/brand';
import { ChevronRightIcon } from '../../ui/icons';
import { LogoMark } from '../../ui/LogoMark';
import { Button, SkeletonPlate } from '../../ui/primitives';
import { signInErrorText } from './signInCopy';

export function SignInPage() {
  const t = useT();
  const store = useStore();
  const navigate = useNavigate();
  const session = valueOf(useSession());
  const online = valueOf(useConnectivity())?.online ?? true;
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  return (
    <main id="content" className="grid min-h-dvh place-items-center bg-surface px-4 py-10">
      <div className="flex w-full max-w-[420px] flex-col gap-5 rounded-lg border border-outline-variant bg-surface-card p-6 medium:p-8">
        <LogoMark label={t.drawer_logo_content_description()} />
        {!session && <SkeletonPlate rows={2} label={t.web_loading()} />}
        {session?.kind === 'google' && (
          <>
            <div>
              <h1 className="text-headline-small text-on-surface">{t.web_signin_signed_in()}</h1>
              <p className="mt-2 text-body-medium break-all text-on-surface-variant">{session.googleEmail}</p>
            </div>
            <Button variant="primary" onClick={() => void navigate({ to: '/inbox' })} className="self-start">
              {t.web_signin_continue()}
            </Button>
          </>
        )}
        {session?.kind === 'anonymous' && (
          <>
            <div>
              <h1 className="text-headline-small text-on-surface">{t.web_signin_title()}</h1>
              <p className="mt-2 text-body-medium text-on-surface-variant">{t.web_signin_body()}</p>
            </div>
            <GoogleSignInButton
              label={t.web_create_signin_cta()}
              busy={busy}
              disabled={busy || !online}
              className="w-full"
              onClick={async () => {
                setBusy(true);
                setError(null);
                const result = await store.signInWithGoogle();
                setBusy(false);
                if (result.ok) {
                  void navigate({ to: '/inbox', replace: true });
                  return;
                }
                setError(result.reason === 'error' ? t.sign_in_unavailable() : signInErrorText(t, result.reason));
              }}
            />
            {!online && <p className="text-body-small text-on-surface-variant">{t.web_upgrade_offline()}</p>}
            {error && (
              <p role="alert" className="text-body-medium text-error">
                {error}
              </p>
            )}
            <p className="text-body-small text-on-surface-variant">{t.web_signin_keeps_local()}</p>
          </>
        )}
        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-outline-variant pt-4">
          <Link to="/inbox" className="-ml-2 inline-flex min-h-10 items-center gap-1 rounded-button px-2 text-label-large text-primary hover:bg-state-hover">
            <ChevronRightIcon size={18} className="rotate-180" />
            {t.web_signin_back()}
          </Link>
          <span className="flex gap-3">
            <a href={POLICY_URLS.terms} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-10 items-center text-label-medium text-on-surface-variant hover:underline">
              {t.paywall_terms()}
            </a>
            <a href={POLICY_URLS.privacy} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-10 items-center text-label-medium text-on-surface-variant hover:underline">
              {t.paywall_privacy()}
            </a>
          </span>
        </div>
      </div>
    </main>
  );
}
