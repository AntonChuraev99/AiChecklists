// Top bars. AppTopBar (≥ 640, beside the sidebar or rail): ⌘K search trigger, credits, Create with
// AI, Ask Gisti. CompactTopBar (< 640): logo, search, account. Page titles stay in the page H1.
import { useSession, valueOf } from '../data/hooks';
import { KEY_HINT } from '../keyboard/shortcuts';
import { useT } from '../providers/LocaleProvider';
import { useOverlays } from '../routing/overlays';
import { cx } from '../ui/cx';
import { ChatIcon, CreateIcon, CreditsIcon, SearchIcon } from '../ui/icons';
import { LogoMark } from '../ui/LogoMark';
import { Button, IconButton, Kbd } from '../ui/primitives';
import { AccountButton } from './AccountButton';
import { useShell } from './ShellContext';

export function AppTopBar() {
  const t = useT();
  const shell = useShell();
  const { openCreate } = useOverlays();
  const session = valueOf(useSession());
  return (
    <header className="sticky top-0 z-20 flex h-(--topbar-h) shrink-0 items-center gap-2 bg-surface/95 px-4 backdrop-blur-sm expanded:px-6">
      <button
        type="button"
        onClick={shell.openPalette}
        aria-keyshortcuts="Meta+K Control+K"
        className="flex h-10 min-w-0 flex-1 cursor-pointer items-center gap-2 rounded-button bg-surface-recessed px-3 text-body-medium text-on-surface-variant hover:bg-state-hover expanded:max-w-[420px]"
      >
        <SearchIcon size={18} />
        <span className="min-w-0 flex-1 truncate text-left">{t.web_search_or_ask()}</span>
        <Kbd plain className="hidden medium:inline">{KEY_HINT.palette}</Kbd>
      </button>
      <div className="ml-auto flex shrink-0 items-center gap-2">
        {session && (
          <span className="hidden h-10 items-center gap-1.5 px-1.5 text-label-medium font-medium text-on-surface-variant tabular-nums expanded:inline-flex">
            <CreditsIcon size={16} />
            {t.credits_display(session.aiCredits)}
          </span>
        )}
        <Button variant="secondary" onClick={() => openCreate('photo')} className="hidden expanded:inline-flex">
          <CreateIcon size={18} />
          {t.main_create_with_ai_action()}
        </Button>
        <button
          type="button"
          onClick={() => shell.setChatOpen(!shell.chatOpen)}
          aria-pressed={shell.chatOpen}
          aria-keyshortcuts="A"
          className={cx(
            'flex h-10 cursor-pointer items-center gap-2 rounded-button px-3 text-label-large whitespace-nowrap transition-[background-color,filter] duration-(--dur-fast)',
            shell.chatOpen ? 'bg-primary-container text-on-surface hover:brightness-97' : 'bg-primary text-on-primary hover:brightness-110',
          )}
        >
          <ChatIcon size={20} className={shell.chatOpen ? 'text-primary' : undefined} />
          <span className="hidden medium:inline">{t.nav_chat_fab_content_description()}</span>
          <Kbd plain className="hidden expanded:inline">{KEY_HINT.ask}</Kbd>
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
