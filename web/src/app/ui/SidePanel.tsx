// Right-hand panel (details, chat slot). DESIGN_SPEC §3.2: docked beside the content on wide
// windows — a labelled complementary region, Esc closes, no focus trap (the list stays usable) —
// and a modal drawer over the content below that (Base UI Dialog: trap, Esc, scroll lock, focus
// return). On compact it covers the whole screen.
import { Dialog } from '@base-ui/react/dialog';
import { useEffect, useRef, type ReactNode } from 'react';
import { useT } from '../providers/LocaleProvider';
import { cx } from './cx';
import { CloseIcon } from './icons';

export function SidePanel({
  open,
  docked,
  onClose,
  label,
  header,
  children,
  footer,
  focusOnOpen = true,
}: {
  open: boolean;
  docked: boolean;
  onClose: () => void;
  /** Accessible name of the region / dialog. */
  label: string;
  /** Left part of the header row (breadcrumb, title); the close button is added. */
  header: ReactNode;
  children: ReactNode;
  footer?: ReactNode;
  focusOnOpen?: boolean;
}) {
  const t = useT();
  const asideRef = useRef<HTMLElement>(null);

  // Docked: move focus into the panel when it opens from a row (keyboard users land in it),
  // and hand it back to whatever opened it when it closes.
  useEffect(() => {
    if (!docked || !open || !focusOnOpen) return;
    const opener = document.activeElement as HTMLElement | null;
    asideRef.current?.focus({ preventScroll: true });
    return () => {
      if (opener?.isConnected) opener.focus({ preventScroll: true });
    };
  }, [docked, open, focusOnOpen]);

  const closeButton = (
    <button
      type="button"
      onClick={onClose}
      aria-label={t.web_dialog_close()}
      className="grid size-10 shrink-0 cursor-pointer place-items-center rounded-pill text-on-surface-variant hover:bg-state-hover"
    >
      <CloseIcon size={20} />
    </button>
  );

  const body = (
    <>
      <div className="flex min-h-14 shrink-0 items-center gap-2 border-b border-outline-variant py-2 pr-2 pl-5">
        <div className="min-w-0 flex-1">{header}</div>
        {closeButton}
      </div>
      <div className="min-h-0 flex-1 overflow-y-auto overscroll-contain px-5 py-4">{children}</div>
      {footer && <div className="shrink-0 border-t border-outline-variant px-5 py-3">{footer}</div>}
    </>
  );

  if (docked) {
    if (!open) return null;
    return (
      <aside
        ref={asideRef}
        tabIndex={-1}
        aria-label={label}
        onKeyDown={(e) => {
          if (e.key === 'Escape' && !e.defaultPrevented) {
            e.stopPropagation();
            onClose();
          }
        }}
        className="sticky top-(--topbar-h) flex h-[calc(100dvh-var(--topbar-h))] w-(--panel-w) shrink-0 flex-col border-l border-docked-seam bg-surface-docked outline-none wide:w-(--panel-w-wide)"
      >
        {body}
      </aside>
    );
  }

  return (
    <Dialog.Root open={open} onOpenChange={(next) => !next && onClose()}>
      <Dialog.Portal>
        <Dialog.Backdrop className="fixed inset-0 z-40 bg-scrim opacity-(--opacity-scrim) transition-opacity duration-(--dur-default) data-[ending-style]:opacity-0 data-[starting-style]:opacity-0" />
        <Dialog.Popup
          aria-label={label}
          className={cx(
            'fixed inset-y-0 right-0 z-50 flex w-full flex-col bg-surface-modal text-on-surface outline-none medium:w-(--panel-w-wide) medium:rounded-l-xl',
            'transition-[translate,opacity] duration-(--dur-spatial) ease-(--ease-spatial) data-[starting-style]:translate-x-8 data-[starting-style]:opacity-0 data-[ending-style]:translate-x-8 data-[ending-style]:opacity-0',
            'motion-reduce:data-[starting-style]:translate-x-0 motion-reduce:data-[ending-style]:translate-x-0',
          )}
        >
          {body}
        </Dialog.Popup>
      </Dialog.Portal>
    </Dialog.Root>
  );
}
