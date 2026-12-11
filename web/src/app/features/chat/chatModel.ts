// Pure mapping of the chat thread to what the panel renders (DESIGN_SPEC §6.9): object rows, chip
// tones, the out-of-credits banner variant, the error bubble. No React; copy comes from i18n.
import type {
  ChatBatchItemDto,
  ChatChoiceDto,
  ChatFailure,
  ChatMessageDto,
  ChatSendOutcome,
  ChatSendRefusal,
  ChatThreadDto,
  ChoiceObjectRowDto,
  ChoiceOptionDto,
  ChoiceRole,
  EpochMs,
  OutOfCreditsDto,
  Result,
} from '../../../data/contract';
import type { Messages } from '../../../generated/i18n';
import { formatFullDateTime, type DateContext } from '../../lib/dates';

export type RowView =
  | { kind: 'title'; text: string; tone: RowTone }
  | { kind: 'line'; text: string; tone: RowTone; glyph: 'bullet' | 'list' | 'time' | 'file' | 'count' }
  | { kind: 'more'; text: string };

export type RowTone = 'primary' | 'detail' | 'accent' | 'danger';

function toneOf(row: ChoiceObjectRowDto): RowTone {
  switch (row.emphasis) {
    case 'Primary':
      return 'primary';
    case 'Accent':
      return 'accent';
    case 'Danger':
      return 'danger';
    default:
      return 'detail';
  }
}

/** One object row of a choice card. Time / DateRange / Overflow are formatted here from machine values. */
export function rowView(row: ChoiceObjectRowDto, t: Messages, dates: DateContext): RowView {
  const tone = toneOf(row);
  switch (row.kind) {
    case 'Name':
      return { kind: 'title', text: row.value, tone };
    case 'Overflow':
      return { kind: 'more', text: t.chat_object_more(String(row.count ?? 0)) };
    case 'Time':
      return { kind: 'line', text: row.at !== undefined ? formatFullDateTime(row.at, dates) : row.value, tone, glyph: 'time' };
    case 'DateRange': {
      if (row.at === undefined) return { kind: 'line', text: row.value, tone, glyph: 'time' };
      const from = formatFullDateTime(row.at, dates);
      const to = row.until !== undefined ? formatFullDateTime(row.until, dates) : null;
      return { kind: 'line', text: to ? `${from} – ${to}` : from, tone, glyph: 'time' };
    }
    case 'File':
      return { kind: 'line', text: row.value, tone, glyph: 'file' };
    case 'Destination':
      return { kind: 'line', text: row.value, tone, glyph: 'list' };
    case 'Count':
      return { kind: 'line', text: row.value || String(row.count ?? ''), tone, glyph: 'count' };
    case 'Item':
    case 'Preview':
      return { kind: 'line', text: row.value, tone, glyph: 'bullet' };
  }
}

export type ChipTone = 'primary' | 'default' | 'danger' | 'add' | 'ghost';

export function chipTone(role: ChoiceRole): ChipTone {
  switch (role) {
    case 'Primary':
      return 'primary';
    case 'Destructive':
      return 'danger';
    case 'Add':
      return 'add';
    case 'Escape':
      return 'ghost';
    default:
      return 'default';
  }
}

/** Chips in render order: the options, then the escape (ghost, same row). */
export function chipsOf(choice: ChatChoiceDto): ChoiceOptionDto[] {
  return choice.escape ? [...choice.options, choice.escape] : [...choice.options];
}

/** While an option executes, that chip spins and every other chip of the card dims and locks. */
export function chipState(optionId: string, executingOptionId: string | null): 'idle' | 'running' | 'dimmed' {
  if (executingOptionId === null) return 'idle';
  return optionId === executingOptionId ? 'running' : 'dimmed';
}

/** The executing chip reads the session's label ("Creating…"), else the generic "Working…". */
export function chipLabel(option: ChoiceOptionDto, executingOptionId: string | null, choice: ChatChoiceDto, fallback: string): string {
  if (option.id !== executingOptionId) return option.label;
  return choice.executingLabel || fallback;
}

/**
 * What the action area of a choice shows: the inline edit field (it replaces the chips) or the
 * chips; the "Remember my choice" row only on the which-list picker and never while editing.
 */
export function choiceMode(choice: ChatChoiceDto): { editing: boolean; memory: boolean } {
  const editing = choice.editText !== undefined;
  return { editing, memory: choice.showMemoryToggle && !editing };
}

/** The option "Save" confirms while editing: the Primary one, else the first (PendingChoice rule). */
export function editTarget(choice: ChatChoiceDto): ChoiceOptionDto | null {
  return choice.options.find((o) => o.role === 'Primary') ?? choice.options[0] ?? null;
}

export interface BatchLine {
  number: number;
  text: string;
  destructive: boolean;
  rows: RowView[];
}

/** Agent batch plan → numbered lines; destructive steps are error-tinted, the preview rides below. */
export function batchLines(items: ChatBatchItemDto[] | undefined, t: Messages, dates: DateContext): BatchLine[] {
  return (items ?? []).map((item, i) => ({
    number: i + 1,
    text: item.text,
    destructive: item.isDestructive,
    rows: item.preview.map((row) => rowView(row, t, dates)),
  }));
}

/** The latest assistant message — the only one that carries the feedback row. */
export function latestAssistantId(messages: ChatMessageDto[]): string | null {
  for (let i = messages.length - 1; i >= 0; i -= 1) if (messages[i]!.role === 'ASSISTANT') return messages[i]!.id;
  return null;
}

export interface BannerView {
  variant: 'guest' | 'free' | 'premium';
  /** Refused while some credits remain → "Not enough AI credits" instead of "used up". */
  low: boolean;
  /** Free body: what Pro refills to a day; null → the copy without a number. */
  cap: number | null;
}

/**
 * The out-of-credits banner above the composer comes from the session (`thread.outOfCredits`), not
 * from the last send: Guest → sign in, Free → Upgrade, Premium → refill time, no upsell. It never
 * disables Send — the server is the gate.
 */
export function bannerOf(outOfCredits: OutOfCreditsDto | null | undefined): BannerView | null {
  if (!outOfCredits) return null;
  switch (outOfCredits.kind) {
    case 'Guest':
      return { variant: 'guest', low: false, cap: null };
    case 'Free':
      return { variant: 'free', low: outOfCredits.lowBalance, cap: outOfCredits.cap };
    case 'Premium':
      return { variant: 'premium', low: outOfCredits.lowBalance, cap: null };
  }
}

/** What the composer does with a send result (SendResult → host, ChatViewModel.send). */
export interface SendEffect {
  /** `all`: the turn is in the thread; `files`: files became a question, the text stays; `none`: keep everything. */
  clear: 'all' | 'files' | 'none';
  hint: 'blank' | 'not_sent' | null;
  /** A failure the panel shows as an error bubble with Retry. */
  failure: ChatFailure | null;
}

export function sendEffect(result: Result<ChatSendOutcome, ChatFailure | ChatSendRefusal>): SendEffect {
  if (result.ok) return { clear: result.value === 'sent' ? 'all' : 'files', hint: null, failure: null };
  switch (result.reason) {
    case 'blank':
      return { clear: 'none', hint: 'blank', failure: null };
    case 'refused':
    case 'insufficient_credits':
    case 'sign_in_required':
      return { clear: 'none', hint: 'not_sent', failure: null };
    case 'error':
      return { clear: 'none', hint: null, failure: null };
    default:
      return { clear: 'none', hint: null, failure: result };
  }
}

/**
 * The Stop control: while a turn is on the network, and while an agent plan waits for consent
 * (cancel drops the plan). The plan wait is not `isProcessing` — the controller releases it.
 */
export function canStop(thread: Pick<ChatThreadDto, 'isProcessing' | 'messages' | 'executingOptionId'>): boolean {
  if (thread.isProcessing) return true;
  if (thread.executingOptionId !== null) return false;
  const last = thread.messages.at(-1);
  return last?.role === 'ASSISTANT' && last.choice?.kind === 'Batch';
}

/** Failures shown as an error bubble with Retry (the turn was sent and the AI side failed). */
export function failureText(t: Messages, failure: ChatFailure | { ok: false; reason: 'error'; error: { kind: string } }): string | null {
  switch (failure.reason) {
    case 'ai_unavailable':
      return t.chat_error_service();
    case 'timeout':
      return t.chat_error_timeout();
    case 'message_too_long':
      return t.chat_error_message_too_long();
    case 'error':
      return failure.error.kind === 'offline' ? t.chat_error_offline() : t.chat_generic_error();
    default:
      return null;
  }
}

/** Enter sends, Shift+Enter is a new line (D6); IME composition never sends. */
export function isSendKey(event: { key: string; shiftKey: boolean; isComposing: boolean }): boolean {
  return event.key === 'Enter' && !event.shiftKey && !event.isComposing;
}

/** The day label between messages: only when the day changes. */
export function startsNewDay(prev: EpochMs | null, next: EpochMs, dayOf: (ms: EpochMs) => number): boolean {
  return prev === null || dayOf(prev) !== dayOf(next);
}
