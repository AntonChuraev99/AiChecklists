// Shared dialog chrome over Base UI Dialog: 32% scrim, surface-modal popup, radius-xl, title,
// close button. Focus trap, Escape, scroll lock and focus return come from Base UI.
import { Dialog } from '@base-ui/react/dialog';
import type { ReactNode } from 'react';
import { useT } from '../providers/LocaleProvider';

export function AppDialog({
  open,
  onClose,
  title,
  width = 'md',
  children,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  width?: 'md' | 'lg';
  children: ReactNode;
}) {
  const t = useT();
  return (
    <Dialog.Root open={open} onOpenChange={(next) => !next && onClose()}>
      <Dialog.Portal>
        <Dialog.Backdrop className="fixed inset-0 z-40 bg-scrim opacity-(--opacity-scrim) transition-opacity duration-(--dur-default) data-[ending-style]:opacity-0 data-[starting-style]:opacity-0" />
        <Dialog.Popup
          className={`fixed top-1/2 left-1/2 z-50 flex max-h-[calc(100dvh-32px)] w-[calc(100vw-32px)] -translate-x-1/2 -translate-y-1/2 flex-col gap-4 overflow-y-auto rounded-xl bg-surface-modal p-6 text-on-surface outline-none transition-[opacity,scale] duration-(--dur-default) ease-(--ease-spatial) data-[ending-style]:scale-96 data-[ending-style]:opacity-0 data-[starting-style]:scale-96 data-[starting-style]:opacity-0 motion-reduce:data-[ending-style]:scale-100 motion-reduce:data-[starting-style]:scale-100 ${width === 'lg' ? 'max-w-[760px]' : 'max-w-[720px]'}`}
        >
          <div className="flex items-start justify-between gap-4">
            <Dialog.Title className="text-title-large text-on-surface">{title}</Dialog.Title>
            <Dialog.Close
              aria-label={t.web_dialog_close()}
              className="-m-2 grid size-10 shrink-0 place-items-center rounded-pill text-on-surface-variant hover:bg-state-hover"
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
