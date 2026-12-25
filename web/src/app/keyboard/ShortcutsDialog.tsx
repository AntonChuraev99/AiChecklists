// The "?" sheet: every shortcut of DESIGN_SPEC §8, and a note when single keys are turned off.
import { AppDialog } from '../overlays/AppDialog';
import { useT } from '../providers/LocaleProvider';
import { Kbd } from '../ui/primitives';
import { KEY_HINT } from './shortcuts';

export function ShortcutsDialog({ open, onClose, singleKeys }: { open: boolean; onClose: () => void; singleKeys: boolean }) {
  const t = useT();
  const rows: [string[], string][] = [
    [[KEY_HINT.palette], t.web_search_or_ask()],
    [[KEY_HINT.quickAdd], t.inbox_quick_add_placeholder()],
    [[KEY_HINT.ask], t.nav_chat_fab_content_description()],
    [['G', 'I / T / C / P'], t.web_shortcut_go()],
    [['J / K'], t.web_shortcut_move()],
    [['Enter'], t.web_shortcut_open()],
    [['X'], t.web_shortcut_complete()],
    [[KEY_HINT.escape], t.web_shortcut_close()],
    [['?'], t.web_shortcut_help()],
  ];
  return (
    <AppDialog open={open} onClose={onClose} title={t.web_shortcuts_title()}>
      {!singleKeys && <p className="text-body-medium text-on-surface-variant">{t.web_shortcuts_off()}</p>}
      <dl className="grid grid-cols-[auto_1fr] items-center gap-x-6 gap-y-3">
        {rows.map(([keys, label]) => (
          <div key={label} className="contents">
            <dt className="flex items-center gap-1.5">
              {keys.map((k, i) => (
                <span key={k} className="flex items-center gap-1.5">
                  {i > 0 && <span className="text-body-small text-on-surface-variant">{t.web_shortcut_then()}</span>}
                  <Kbd>{k}</Kbd>
                </span>
              ))}
            </dt>
            <dd className="text-body-large text-on-surface">{label}</dd>
          </div>
        ))}
      </dl>
    </AppDialog>
  );
}
