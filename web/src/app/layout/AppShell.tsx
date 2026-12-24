// The app shell (DESIGN_SPEC §2–§3): sidebar ≥ 1024, rail 640–1023, top bar + bottom plate < 640.
// Owns the skip link, the one `main` landmark, the offline banner, the chat slot, the global
// keyboard map (§8) and the shortcuts sheet. Pages render their own content column and, when a
// task is open, their own details panel beside it.
import { Outlet, useNavigate } from '@tanstack/react-router';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useConnectivity, useSettings, valueOf } from '../data/hooks';
import { useStore } from '../providers/StoreProvider';
import { interpretKey, isTextField, type ShortcutAction } from '../keyboard/shortcuts';
import { ShortcutsDialog } from '../keyboard/ShortcutsDialog';
import { CommandPalette } from '../features/palette/CommandPalette';
import { useT } from '../providers/LocaleProvider';
import { STORAGE_KEYS, readPref, writePref } from '../storage';
import { OfflineIcon } from '../ui/icons';
import { AppRail } from './AppRail';
import { AppSidebar } from './AppSidebar';
import { BottomPlate } from './BottomPlate';
import { ChatSlot } from './ChatSlot';
import { ShellContext, type ChatRequest, type ShellApi } from './ShellContext';
import { AppTopBar, CompactTopBar } from './TopBars';
import { atLeast, useWindowClass } from './useWindowClass';

/** Height the compact plate covers at the bottom (pill 48 + tabs 56 + paddings). */
const PLATE_H = '124px';

function OfflineBanner() {
  const t = useT();
  const connectivity = valueOf(useConnectivity());
  if (!connectivity || connectivity.online) return null;
  return (
    <div role="status" className="flex items-center gap-2 bg-surface-recessed px-4 py-2 text-body-medium text-on-surface medium:px-6">
      <OfflineIcon size={18} className="shrink-0 text-on-surface-variant" />
      <span>{t.web_offline_banner()}</span>
    </div>
  );
}

function focusRow(direction: 1 | -1) {
  const rows = Array.from(document.querySelectorAll<HTMLElement>('main [data-task-open]'));
  if (rows.length === 0) return;
  const current = (document.activeElement as HTMLElement | null)?.closest('[data-task-row]');
  const index = current ? rows.findIndex((r) => current.contains(r)) : -1;
  const next = rows[index === -1 ? (direction === 1 ? 0 : rows.length - 1) : Math.min(rows.length - 1, Math.max(0, index + direction))];
  next?.focus();
  next?.scrollIntoView({ block: 'nearest' });
}

function completeFocusedRow() {
  const row = (document.activeElement as HTMLElement | null)?.closest('[data-task-row]');
  row?.querySelector<HTMLElement>('[data-task-check]')?.click();
}

export function AppShell() {
  const t = useT();
  const navigate = useNavigate();
  const windowClass = useWindowClass();
  const settings = valueOf(useSettings());
  const singleKeys = settings?.keyboardShortcuts ?? true;
  const wideEnough = atLeast(windowClass, 'expanded');
  // The docked panel reopens where the user left it; a compact full-screen sheet never auto-opens.
  const [chatOpen, setChatOpenState] = useState(() => readPref(STORAGE_KEYS.chatOpen) === '1' && atLeast(windowClass, 'expanded'));
  const [chatRequest, setChatRequest] = useState<ChatRequest | null>(null);
  const [paletteOpen, setPaletteOpen] = useState(false);
  const [shortcutsOpen, setShortcutsOpen] = useState(false);
  const quickAdd = useRef<(() => void) | null>(null);
  const pendingQuickAdd = useRef(false);
  const pendingG = useRef(false);
  const requestId = useRef(0);

  const setChatOpen = useCallback((open: boolean) => {
    setChatOpenState(open);
    writePref(STORAGE_KEYS.chatOpen, open ? '1' : '0');
  }, []);
  const askGisti = useCallback(
    (request: Omit<ChatRequest, 'id'>) => {
      requestId.current += 1;
      setChatRequest({ ...request, id: requestId.current });
      setChatOpen(true);
    },
    [setChatOpen],
  );
  const openPalette = useCallback(() => setPaletteOpen(true), []);
  const chatDocked = chatOpen && wideEnough;

  // Reported here, not by the panel: the panel stays mounted while closed and remounts on dock ↔ drawer.
  const store = useStore();
  const chatWasOpen = useRef(false);
  useEffect(() => {
    if (chatOpen && !chatWasOpen.current) store.chatOpened();
    chatWasOpen.current = chatOpen;
  }, [chatOpen, store]);

  const shell = useMemo<ShellApi>(
    () => ({
      chatOpen,
      setChatOpen,
      chatDocked,
      askGisti,
      chatRequest,
      openPalette,
      openShortcuts: () => setShortcutsOpen(true),
      registerQuickAdd(focus) {
        quickAdd.current = focus;
        if (pendingQuickAdd.current) {
          pendingQuickAdd.current = false;
          requestAnimationFrame(focus);
        }
        return () => {
          if (quickAdd.current === focus) quickAdd.current = null;
        };
      },
    }),
    [chatOpen, setChatOpen, chatDocked, askGisti, chatRequest, openPalette],
  );

  const compact = windowClass === 'compact';
  useEffect(() => {
    document.documentElement.style.setProperty('--plate-h', compact ? PLATE_H : '0px');
  }, [compact]);

  useEffect(() => {
    const run = (action: ShortcutAction) => {
      switch (action) {
        case 'palette':
          return openPalette();
        case 'quick_add':
          if (quickAdd.current) return quickAdd.current();
          pendingQuickAdd.current = true;
          return void navigate({ to: '/inbox' });
        case 'ask':
          return setChatOpen(true);
        case 'go_inbox':
          return void navigate({ to: '/inbox' });
        case 'go_today':
          return void navigate({ to: '/today' });
        case 'go_calendar':
          return void navigate({ to: '/calendar' });
        case 'go_projects':
          return void navigate({ to: '/projects' });
        case 'next':
          return focusRow(1);
        case 'prev':
          return focusRow(-1);
        case 'complete':
          return completeFocusedRow();
        case 'help':
          return setShortcutsOpen(true);
        case 'open':
          return;
      }
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.defaultPrevented || event.isComposing) return;
      const target = event.target as HTMLElement | null;
      // A dialog or menu owns the keyboard while it is open.
      const inOverlay = !!target?.closest?.('[role="dialog"],[role="menu"],[role="listbox"]');
      const result = interpretKey(
        { key: event.key, metaKey: event.metaKey, ctrlKey: event.ctrlKey, altKey: event.altKey, inTextField: isTextField(target) },
        pendingG.current,
        singleKeys && !inOverlay,
      );
      pendingG.current = result.pendingG;
      if (!result.action) return;
      // Arrow keys move between rows only when focus is already on a task row.
      if ((event.key === 'ArrowDown' || event.key === 'ArrowUp') && !target?.closest?.('[data-task-row]')) return;
      event.preventDefault();
      run(result.action);
    };
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, [navigate, openPalette, singleKeys, setChatOpen]);

  return (
    <ShellContext.Provider value={shell}>
      <a
        href="#content"
        className="sr-only z-50 rounded-button bg-primary px-4 py-2 text-label-large text-on-primary focus:not-sr-only focus:fixed focus:top-2 focus:left-2"
      >
        {t.web_skip_to_content()}
      </a>
      <div className="flex min-h-dvh bg-surface">
        {windowClass === 'expanded' || windowClass === 'wide' ? <AppSidebar /> : windowClass === 'medium' ? <AppRail /> : null}
        <div className="flex min-w-0 flex-1 flex-col">
          {compact ? <CompactTopBar /> : <AppTopBar />}
          <OfflineBanner />
          <div className="flex min-w-0 flex-1">
            <main
              id="content"
              tabIndex={-1}
              className="flex min-w-0 flex-1 outline-none"
              style={compact ? { paddingBottom: PLATE_H } : undefined}
            >
              <Outlet />
            </main>
            {/* ≥ 1024 the chat takes the docked right slot beside main; below, a drawer / full sheet. */}
            {chatDocked && <ChatSlot open docked onClose={() => setChatOpen(false)} />}
          </div>
        </div>
      </div>
      {compact && <BottomPlate />}
      {!wideEnough && <ChatSlot open={chatOpen} docked={false} onClose={() => setChatOpen(false)} />}
      <CommandPalette open={paletteOpen} onClose={() => setPaletteOpen(false)} />
      <ShortcutsDialog open={shortcutsOpen} onClose={() => setShortcutsOpen(false)} singleKeys={singleKeys} />
    </ShellContext.Provider>
  );
}
