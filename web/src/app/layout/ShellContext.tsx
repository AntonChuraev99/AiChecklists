// What screens need from the shell: the chat slot, the quick-add target for the Q shortcut, the
// shortcuts sheet and the palette trigger. Kept separate from AppShell so pages do not import it.
import { createContext, useContext } from 'react';
import type { ChatContext } from '../../data/contract';

/** A request for the chat panel: prefill the composer, attach a context, or send right away. */
export interface ChatRequest {
  /** Changes on every request, so the same text twice is still two requests. */
  id: number;
  draft?: string;
  context?: ChatContext | null;
  /** ⌘K "Ask Gisti: …" sends the typed text at once. */
  send?: boolean;
}

export interface ShellApi {
  chatOpen: boolean;
  setChatOpen(open: boolean): void;
  /**
   * True when the chat holds the docked right slot (≥ 1024 and open). The details panel then opens
   * as a drawer over it instead of a second docked column (DESIGN_SPEC §12 pitfall a).
   */
  chatDocked: boolean;
  /** Opens the chat with a prefilled draft / context, or sends `draft` (palette). */
  askGisti(request: Omit<ChatRequest, 'id'>): void;
  chatRequest: ChatRequest | null;
  openPalette(): void;
  openShortcuts(): void;
  /** A screen with an InlineAddTask registers its focus function; returns the unregister. */
  registerQuickAdd(focus: () => void): () => void;
}

export const ShellContext = createContext<ShellApi | null>(null);

export function useShell(): ShellApi {
  const api = useContext(ShellContext);
  if (!api) throw new Error('useShell outside AppShell');
  return api;
}
