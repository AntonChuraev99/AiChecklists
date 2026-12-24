// Account chip at the top of the sidebar / end of the compact top bar: avatar + name, a menu with
// Settings and Sign out. Without an account: a Sign in link, in the sidebar beside the app's name.
import { Menu } from '@base-ui/react/menu';
import { Link, useNavigate } from '@tanstack/react-router';
import type { SessionDto } from '../../data/contract';
import { useT } from '../providers/LocaleProvider';
import { useStore } from '../providers/StoreProvider';
import { cx } from '../ui/cx';
import { ChevronDownIcon } from '../ui/icons';
import { LogoMark } from '../ui/LogoMark';
import { useToast } from '../ui/Toast';
import { menuItemClass, menuPopupClass } from '../ui/menu';

function initialOf(session: SessionDto | undefined): string {
  const name = session?.googleDisplayName ?? session?.googleEmail ?? '';
  return Array.from(name.trim())[0]?.toLocaleUpperCase() ?? '';
}

export function Avatar({ session, size = 32 }: { session: SessionDto | undefined; size?: 32 | 36 }) {
  const box = size === 36 ? 'size-9' : 'size-8';
  if (session?.googlePhotoUrl) {
    return <img src={session.googlePhotoUrl} alt="" className={cx(box, 'shrink-0 rounded-pill object-cover')} />;
  }
  return (
    <span aria-hidden="true" className={cx(box, 'grid shrink-0 place-items-center rounded-pill bg-primary-container text-label-large text-on-primary-container')}>
      {initialOf(session)}
    </span>
  );
}

/** Not signed in: there is no account to show, so the sidebar shows the app itself, and both offer to sign in. */
function GuestAccount({ variant }: { variant: 'sidebar' | 'icon' }) {
  const t = useT();
  const signIn = (
    <Link
      to="/signin"
      className={cx(
        'inline-flex min-h-10 shrink-0 items-center rounded-button text-label-large whitespace-nowrap text-primary hover:bg-state-hover pointer-coarse:min-h-12',
        variant === 'sidebar' ? 'px-3' : 'px-4',
      )}
    >
      {t.drawer_sign_in()}
    </Link>
  );
  if (variant === 'icon') return signIn;
  return (
    <div className="flex h-12 shrink-0 items-center gap-3 pl-2">
      <LogoMark />
      <span className="min-w-0 flex-1 truncate text-title-medium text-on-surface">{t.chat_header_title()}</span>
      {signIn}
    </div>
  );
}

export function AccountButton({ session, variant }: { session: SessionDto | undefined; variant: 'sidebar' | 'icon' }) {
  const t = useT();
  const store = useStore();
  const toast = useToast();
  const navigate = useNavigate();

  // Still loading: hold the place, so that neither the guest's nor the user's version flashes.
  if (!session) return <div aria-hidden="true" className={variant === 'sidebar' ? 'h-12 shrink-0' : 'size-12'} />;
  if (session.kind !== 'google') return <GuestAccount variant={variant} />;

  return (
    <Menu.Root>
      <Menu.Trigger
        aria-label={t.drawer_account()}
        className={cx(
          'flex cursor-pointer items-center gap-3 rounded-sm text-left hover:bg-state-hover',
          variant === 'sidebar' ? 'h-12 w-full px-2' : 'size-12 justify-center',
        )}
      >
        <Avatar session={session} />
        {variant === 'sidebar' && (
          <>
            <span className="min-w-0 flex-1 truncate text-title-small text-on-surface">{session.googleDisplayName ?? session.googleEmail}</span>
            <ChevronDownIcon size={16} className="text-on-surface-variant" />
          </>
        )}
      </Menu.Trigger>
      <Menu.Portal>
        <Menu.Positioner sideOffset={6} align="start" className="z-50">
          <Menu.Popup className={menuPopupClass}>
            <div className="px-3 pt-2 pb-1 text-body-small text-on-surface-variant">{session.googleEmail}</div>
            <Menu.Item className={menuItemClass} onClick={() => navigate({ to: '/settings' })}>
              {t.settings_title()}
            </Menu.Item>
            <Menu.Item
              className={menuItemClass}
              onClick={async () => {
                const result = await store.signOut();
                if (!result.ok) toast.show({ message: t.error(), tone: 'error' });
              }}
            >
              {t.drawer_sign_out()}
            </Menu.Item>
          </Menu.Popup>
        </Menu.Positioner>
      </Menu.Portal>
    </Menu.Root>
  );
}
