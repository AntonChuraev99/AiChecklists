// Compact bottom plate (DESIGN_SPEC §3.1, < 640; Android v2 dock): the Ask pill (attach · label ·
// mic) over four tabs — Inbox, Calendar, Projects, Overview. Overview opens the sidebar content in
// a sheet. The call button of the Android pill is not on the web (voice call is Android-only).
import { Dialog } from '@base-ui/react/dialog';
import { Link } from '@tanstack/react-router';
import { useState } from 'react';
import { useChecklists, valueOf } from '../data/hooks';
import { useT } from '../providers/LocaleProvider';
import { useOverlays } from '../routing/overlays';
import { cx } from '../ui/cx';
import { CalendarIcon, CloseIcon, FolderIcon, InboxIcon, MicIcon, OverviewIcon, PaperclipIcon } from '../ui/icons';
import { SparkleTile } from '../ui/primitives';
import { SidebarContent } from './AppSidebar';
import { useShell } from './ShellContext';

const tabClass = 'group flex min-h-14 flex-1 cursor-pointer flex-col items-center justify-center gap-1 text-label-small text-on-surface-variant';
const pillClass =
  'grid h-8 w-16 place-items-center rounded-pill transition-colors duration-(--dur-fast) group-[.is-active]:bg-state-selected group-[.is-active]:text-primary';
const activeTab = { className: 'is-active !text-on-surface', 'aria-current': 'page' as const };

export function BottomPlate() {
  const t = useT();
  const shell = useShell();
  const { openCreate } = useOverlays();
  const [overview, setOverview] = useState(false);
  const inboxCount = valueOf(useChecklists())?.find((l) => l.isInbox)?.openCount ?? 0;

  return (
    <>
      <div className="fixed inset-x-0 bottom-0 z-30 rounded-t-xl border-t border-bottom-chrome-seam bg-bottom-chrome px-3 pt-3 pb-[max(env(safe-area-inset-bottom),4px)]">
        <div className="flex h-12 items-center gap-1 rounded-pill bg-bottom-chrome-raised pr-1 pl-1">
          <button
            type="button"
            onClick={() => openCreate('photo')}
            aria-label={t.nav_ask_pill_attach_description()}
            className="grid size-10 shrink-0 cursor-pointer place-items-center rounded-pill text-on-surface-variant hover:bg-state-hover"
          >
            <PaperclipIcon size={20} />
          </button>
          <button
            type="button"
            onClick={() => shell.setChatOpen(true)}
            className="flex h-10 min-w-0 flex-1 cursor-pointer items-center gap-2 rounded-pill px-2 text-left text-body-large text-on-surface-variant"
          >
            <SparkleTile size={24} round />
            {/* Two lines, not an ellipsis: RU is wider than the pill on a phone. */}
            <span className="line-clamp-2 min-w-0 leading-5">{t.nav_ask_pill_label()}</span>
          </button>
          <button
            type="button"
            onClick={() => openCreate('voice')}
            aria-label={t.main_ask_gisti_mic()}
            className="grid size-10 shrink-0 cursor-pointer place-items-center rounded-pill text-on-surface-variant hover:bg-state-hover"
          >
            <MicIcon size={20} />
          </button>
        </div>
        <nav aria-label={t.web_nav_main_label()} className="mt-1 flex">
          <Link to="/inbox" className={tabClass} activeProps={activeTab}>
            <span className={cx(pillClass, 'relative')}>
              <InboxIcon size={22} />
              {inboxCount > 0 && (
                <span className="absolute -top-1 right-2 min-w-4 rounded-pill bg-primary px-1 text-center text-[10px] leading-4 font-semibold text-on-primary tabular-nums">
                  {inboxCount > 99 ? '99+' : inboxCount}
                </span>
              )}
            </span>
            {t.nav_tab_inbox()}
          </Link>
          <Link to="/calendar" className={tabClass} activeProps={activeTab}>
            <span className={pillClass}>
              <CalendarIcon size={22} />
            </span>
            {t.calendar_title()}
          </Link>
          <Link to="/projects" className={tabClass} activeProps={activeTab}>
            <span className={pillClass}>
              <FolderIcon size={22} />
            </span>
            {t.nav_tab_projects()}
          </Link>
          <button type="button" onClick={() => setOverview(true)} aria-haspopup="dialog" className={cx(tabClass, overview && 'is-active')}>
            <span className={pillClass}>
              <OverviewIcon size={22} />
            </span>
            {t.nav_tab_overview()}
          </button>
        </nav>
      </div>

      <Dialog.Root open={overview} onOpenChange={setOverview}>
        <Dialog.Portal>
          <Dialog.Backdrop className="fixed inset-0 z-40 bg-scrim opacity-(--opacity-scrim) transition-opacity duration-(--dur-default) data-[ending-style]:opacity-0 data-[starting-style]:opacity-0" />
          <Dialog.Popup className="fixed inset-x-0 bottom-0 z-50 flex max-h-[88dvh] flex-col rounded-t-xl bg-surface-modal pb-[env(safe-area-inset-bottom)] text-on-surface outline-none transition-[translate] duration-(--dur-spatial) ease-(--ease-spatial) data-[ending-style]:translate-y-full data-[starting-style]:translate-y-full motion-reduce:transition-none">
            <div className="flex items-center justify-between py-2 pr-2 pl-5">
              <Dialog.Title className="text-title-medium">{t.nav_tab_overview()}</Dialog.Title>
              <Dialog.Close
                aria-label={t.web_dialog_close()}
                className="grid size-12 cursor-pointer place-items-center rounded-pill text-on-surface-variant hover:bg-state-hover"
              >
                <CloseIcon size={20} />
              </Dialog.Close>
            </div>
            <div className="min-h-0 flex-1 overflow-y-auto px-3 pb-4">
              <SidebarContent onNavigate={() => setOverview(false)} showAccount={false} />
            </div>
          </Dialog.Popup>
        </Dialog.Portal>
      </Dialog.Root>
    </>
  );
}
