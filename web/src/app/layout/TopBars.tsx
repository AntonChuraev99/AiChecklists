// Top bars. AppTopBar (≥ 640, beside the sidebar or rail): ⌘K search trigger, credits, Create with
// AI, Ask Gisti. CompactTopBar (< 640): logo, search, account. Page titles stay in the page H1.
import { useSession, valueOf } from '../data/hooks';
import { KEY_HINT } from '../keyboard/shortcuts';
import { useT } from '../providers/LocaleProvider';
import { useOverlays } from '../routing/overlays';
import { cx } from '../ui/cx';
import { SearchIcon, SparkleIcon } from '../ui/icons';
import { LogoMark } from '../ui/LogoMark';
import { Button, IconButton, Kbd, SparkleTile } from '../ui/primitives';
import { AccountButton } from './AccountButton';
import { useShell } from './ShellContext';

export function AppTopBar() {
  const t = useT();
  const shell = useShell();
  const { openCreate } = useOverlays();
  const session = valueOf(useSession());
  return (
    <header className="sticky top-0 z-20 flex h-(--topbar-h) shrink-0 items-center gap-2 border-b border-outline-variant bg-surface/95 px-4 backdrop-blur-sm expanded:px-6">
      <button
        type="button"
        onClick={shell.openPalette}
        aria-keyshortcuts="Meta+K Control+K"
        className="flex h-10 min-w-0 flex-1 cursor-pointer items-center gap-2 rounded-pill bg-surface-recessed px-4 text-body-medium text-on-surface-variant hover:bg-state-hover expanded:max-w-[420px]"
      >
        <SearchIcon size={18} />
        <span className="min-w-0 flex-1 truncate text-left">{t.web_search_or_ask()}</span>
        <Kbd className="hidden medium:inline">{KEY_HINT.palette}</Kbd>
      </button>
      <div className="ml-auto flex shrink-0 items-center gap-2">
        {session && (
          <span className="hidden items-center gap-1.5 rounded-pill bg-surface-recessed px-3 py-1.5 text-label-medium text-on-surface-variant tabular-nums expanded:inline-flex">
            <SparkleIcon size={14} className="text-primary" />
            {t.credits_display(session.aiCredits)}
          </span>
        )}
        <Button variant="secondary" onClick={() => openCreate('photo')} className="hidden expanded:inline-flex">
          {t.main_create_with_ai_action()}
        </Button>
        <button
          type="button"
          onClick={() => shell.setChatOpen(!shell.chatOpen)}
          aria-pressed={shell.chatOpen}
          aria-keyshortcuts="A"
          className={cx(
            'flex h-10 cursor-pointer items-center gap-2 rounded-pill pr-3 pl-1.5 text-label-large text-on-surface shadow-[inset_0_0_0_1px_var(--outline-variant)] hover:bg-state-hover',
            shell.chatOpen && 'bg-state-selected',
          )}
        >
          <SparkleTile size={28} round />
          <span className="hidden medium:inline">{t.nav_chat_fab_content_description()}</span>
          <Kbd className="hidden expanded:inline">{KEY_HINT.ask}</Kbd>
        </button>
      </div>
    </header>
  );
}

export function CompactTopBar() {
  const t = useT();
  const shell = useShell();
  const session = valueOf(useSession());
  return (
    <header className="sticky top-0 z-20 flex h-(--topbar-h) shrink-0 items-center gap-1 bg-surface/95 pr-1 pl-4 backdrop-blur-sm">
      <LogoMark label={t.drawer_logo_content_description()} />
      <div className="ml-auto flex items-center">
        <IconButton label={t.web_search_or_ask()} onClick={shell.openPalette}>
          <SearchIcon size={22} />
        </IconButton>
        <AccountButton session={session} variant="icon" />
      </div>
    </header>
  );
}
