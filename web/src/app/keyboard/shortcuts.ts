// DESIGN_SPEC §8 keyboard map as a pure interpreter: a key event (plus whether a `G` is pending)
// in, an action out. Single-key shortcuts never fire while typing or when the user turned them off
// (WCAG 2.1.4); ⌘K / Ctrl K always works.

export type ShortcutAction =
  | 'palette'
  | 'quick_add'
  | 'ask'
  | 'go_inbox'
  | 'go_today'
  | 'go_calendar'
  | 'go_projects'
  | 'next'
  | 'prev'
  | 'open'
  | 'complete'
  | 'help';

export interface KeyInput {
  key: string;
  metaKey: boolean;
  ctrlKey: boolean;
  altKey: boolean;
  /** Focus is in an input, textarea, select or contenteditable. */
  inTextField: boolean;
}

export interface KeyResult {
  action: ShortcutAction | null;
  /** True after a bare `G`, waiting for the second key. */
  pendingG: boolean;
}

const GO: Record<string, ShortcutAction> = { i: 'go_inbox', t: 'go_today', c: 'go_calendar', p: 'go_projects' };

export function interpretKey(input: KeyInput, pendingG: boolean, singleKeysEnabled: boolean): KeyResult {
  const key = input.key.length === 1 ? input.key.toLowerCase() : input.key;
  if ((input.metaKey || input.ctrlKey) && !input.altKey && key === 'k') return { action: 'palette', pendingG: false };
  if (!singleKeysEnabled || input.inTextField || input.metaKey || input.ctrlKey || input.altKey) {
    return { action: null, pendingG: false };
  }
  if (pendingG) return { action: GO[key] ?? null, pendingG: false };
  switch (key) {
    case 'g':
      return { action: null, pendingG: true };
    case 'q':
      return { action: 'quick_add', pendingG: false };
    case 'a':
      return { action: 'ask', pendingG: false };
    case 'j':
    case 'ArrowDown':
      return { action: 'next', pendingG: false };
    case 'k':
    case 'ArrowUp':
      return { action: 'prev', pendingG: false };
    case 'x':
      return { action: 'complete', pendingG: false };
    case '?':
      return { action: 'help', pendingG: false };
    default:
      return { action: null, pendingG: false };
  }
}

export function isTextField(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false;
  if (target.isContentEditable) return true;
  const tag = target.tagName;
  if (tag === 'TEXTAREA' || tag === 'SELECT') return true;
  if (tag !== 'INPUT') return false;
  const type = (target as HTMLInputElement).type;
  return !['checkbox', 'radio', 'button', 'submit', 'reset', 'file', 'range', 'color'].includes(type);
}

/** Key glyphs shown in `<kbd>` hints — key names, not UI copy. */
export const KEY_HINT = {
  palette: typeof navigator !== 'undefined' && /mac|iphone|ipad/i.test(navigator.platform) ? '⌘K' : 'Ctrl K',
  quickAdd: 'Q',
  ask: 'A',
  escape: 'Esc',
} as const;
