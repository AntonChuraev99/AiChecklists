import { Outlet, useNavigate, useRouterState, useSearch } from '@tanstack/react-router';
import { useEffect, useRef } from 'react';
import { useSession, valueOf } from '../data/hooks';
import { announceRedirectSignIn } from '../features/signin/redirectSignIn';
import { UpgradeDialog } from '../features/upgrade/UpgradeDialog';
import { CreateDialog } from '../overlays/CreateDialog';
import { useT } from '../providers/LocaleProvider';
import { useStore } from '../providers/StoreProvider';
import { screenOf } from '../routing/screenViews';
import { readPendingTgLink, tgLinkStep, writePendingTgLink } from '../routing/telegramLink';
import { useToast } from '../ui/Toast';

/**
 * `?tg_link=<token>` (DESIGN_SPEC §6.6.3): the bot sends an unlinked user here to sign in. The
 * token is parked in sessionStorage and dropped from the URL; a Google session claims it, an
 * anonymous one is sent to /signin first and claims it on return.
 */
function TelegramLinkClaimer({ fromUrl }: { fromUrl: string | undefined }) {
  const t = useT();
  const store = useStore();
  const toast = useToast();
  const navigate = useNavigate();
  const session = valueOf(useSession());
  const claiming = useRef(false);

  useEffect(() => {
    if (!fromUrl) return;
    writePendingTgLink(fromUrl);
    void navigate({ to: '.', search: (prev) => ({ ...prev, tg_link: undefined }), replace: true });
  }, [fromUrl, navigate]);

  const kind = session?.kind;
  useEffect(() => {
    const token = fromUrl ?? readPendingTgLink();
    if (!token || claiming.current) return;
    const step = tgLinkStep(kind);
    if (step === 'wait') return;
    if (step === 'sign_in') {
      if (location.pathname !== '/signin') void navigate({ to: '/signin', search: {} });
      return;
    }
    claiming.current = true;
    void store.claimTelegramLink(token).then((result) => {
      claiming.current = false;
      writePendingTgLink(null);
      if (result.ok) {
        const name = result.value.username;
        toast.show({ message: name ? t.telegram_linked_snackbar(name) : t.telegram_linked_no_username() });
        return;
      }
      const message =
        result.reason === 'token_expired' || result.reason === 'token_unknown'
          ? t.telegram_link_expired()
          : t.telegram_link_failed();
      toast.show({ message, tone: 'error' });
    });
  }, [kind, fromUrl, store, navigate, toast, t]);

  return null;
}

/** A toast with how a redirect sign-in (mobile web) ended; nothing when there was none. */
function RedirectSignInNotice() {
  const t = useT();
  const store = useStore();
  const toast = useToast();

  useEffect(() => {
    announceRedirectSignIn(store, t, toast.show);
  }, [store, t, toast]);

  return null;
}

/** One `screen_view` per screen change; a task panel, a dialog or a query change is not one. */
function ScreenViewTracker() {
  const store = useStore();
  const pathname = useRouterState({ select: (state) => state.location.pathname });
  const reported = useRef<string | null>(null);

  useEffect(() => {
    const screen = screenOf(pathname);
    // The ref outlives StrictMode's double effect. A path that is no screen keeps the last one.
    if (!screen || screen.key === reported.current) return;
    reported.current = screen.key;
    store.screenView(screen.name);
  }, [pathname, store]);

  return null;
}

export function RootLayout() {
  const { create, upgrade, tg_link } = useSearch({ strict: false });
  return (
    <>
      <Outlet />
      <CreateDialog source={create ?? null} />
      <UpgradeDialog source={upgrade ?? null} />
      <TelegramLinkClaimer fromUrl={tg_link} />
      <ScreenViewTracker />
      <RedirectSignInNotice />
    </>
  );
}
