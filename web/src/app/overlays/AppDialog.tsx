// Shared dialog chrome over Base UI Dialog: 32% scrim, surface-modal popup, radius-xl, title,
// close button. Focus trap, Escape, scroll lock and focus return come from Base UI.
//
// `fullOnCompact` (DESIGN_SPEC §6.6.2): below 640 the dialog takes the whole screen — inset 0, no
// radius, 100dvh, padding 0 16 24, the header row sticky on surface-modal, the safe area padded.
import { Dialog } from '@base-ui/react/dialog';
import { useRef, type ReactNode } from 'react';
import { useT } from '../providers/LocaleProvider';
import { cx } from '../ui/cx';

export function AppDialog({
  open,
  onClose,
  title,
  width = 'md',
  fullOnCompact = false,
  titleId,
  children,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  width?: 'md' | 'lg';
  fullOnCompact?: boolean;
  /** Lets the content point at the title (e.g. focus it on a state change). */
  titleId?: string;
  children: ReactNode;
}) {
  const t = useT();
  const titleRef = useRef<HTMLHeadingElement>(null);
  return (
    <Dialog.Root open={open} onOpenChange={(next) => !next && onClose()}>
      <Dialog.Portal>
        <Dialog.Backdrop className="fixed inset-0 z-40 bg-scrim opacity-(--opacity-scrim) transition-opacity duration-(--dur-default) data-[ending-style]:opacity-0 data-[starting-style]:opacity-0" />
        <Dialog.Popup
          // A long read-first dialog (Upgrade) starts at its title, not on the close button.
          initialFocus={fullOnCompact ? titleRef : undefined}
          className={cx(
            'fixed z-50 flex flex-col gap-4 overflow-y-auto bg-surface-modal text-on-surface outline-none transition-[opacity,scale] duration-(--dur-default) ease-(--ease-spatial) data-[ending-style]:scale-96 data-[ending-style]:opacity-0 data-[starting-style]:scale-96 data-[starting-style]:opacity-0 motion-reduce:data-[ending-style]:scale-100 motion-reduce:data-[starting-style]:scale-100',
            width === 'lg' ? 'max-w-[760px]' : 'max-w-[720px]',
            fullOnCompact
              ? 'inset-0 h-dvh w-full px-4 pb-[max(24px,env(safe-area-inset-bottom))] medium:inset-auto medium:top-1/2 medium:left-1/2 medium:h-auto medium:max-h-[calc(100dvh-32px)] medium:w-[calc(100vw-32px)] medium:-translate-x-1/2 medium:-translate-y-1/2 medium:rounded-xl medium:p-6'
              : 'top-1/2 left-1/2 max-h-[calc(100dvh-32px)] w-[calc(100vw-32px)] -translate-x-1/2 -translate-y-1/2 rounded-xl p-6',
          )}
        >
          <div
            className={cx(
              'flex items-start justify-between gap-4',
              fullOnCompact && 'sticky top-0 z-10 -mx-4 bg-surface-modal px-4 pt-3 pb-2 medium:static medium:mx-0 medium:p-0',
            )}
          >
            <Dialog.Title ref={titleRef} id={titleId} tabIndex={-1} className={cx('text-title-large text-on-surface outline-none', fullOnCompact && 'pt-1.5 medium:pt-0')}>
              {title}
            </Dialog.Title>
            <Dialog.Close
              aria-label={t.web_dialog_close()}
              className="-m-2 grid size-10 shrink-0 cursor-pointer place-items-center rounded-pill text-on-surface-variant hover:bg-state-hover pointer-coarse:size-12"
            >
              <svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true">
                <path d="M6 6l12 12M18 6L6 18" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
              </svg>
            </Dialog.Close>
          </div>
          {children}
        </Dialog.Popup>
      </Dialog.Portal>
    </Dialog.Root>
  );
}
