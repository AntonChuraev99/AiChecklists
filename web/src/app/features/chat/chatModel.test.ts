import { describe, expect, it } from 'vitest';
import type { ChatChoiceDto, ChatMessageDto, ChoiceObjectRowDto } from '../../../data/contract';
import { en } from '../../../generated/i18n';
import {
  bannerOf,
  batchLines,
  canStop,
  chipLabel,
  chipState,
  chipTone,
  chipsOf,
  choiceMode,
  editTarget,
  failureText,
  isSendKey,
  latestAssistantId,
  rowView,
  sendEffect,
} from './chatModel';

const dates = { locale: 'en-GB', now: Date.UTC(2026, 10, 18, 9), timeZone: 'UTC' };
const row = (r: Partial<ChoiceObjectRowDto>): ChoiceObjectRowDto => ({ kind: 'Item', emphasis: 'Detail', value: '', ...r });

describe('rowView', () => {
  it('renders the Name row as the card title and items as lines', () => {
    expect(rowView(row({ kind: 'Name', emphasis: 'Primary', value: 'Delhi trip' }), en, dates)).toEqual({ kind: 'title', text: 'Delhi trip', tone: 'primary' });
    expect(rowView(row({ kind: 'Preview', value: 'Sunscreen' }), en, dates)).toEqual({ kind: 'line', text: 'Sunscreen', tone: 'detail', glyph: 'bullet' });
  });

  it('formats Time from the machine value, not the Kotlin string', () => {
    const view = rowView(row({ kind: 'Time', value: 'ignored', at: Date.UTC(2026, 10, 20, 18, 30) }), en, dates);
    expect(view).toMatchObject({ kind: 'line', glyph: 'time' });
    expect(view.kind === 'line' && view.text).toContain('18:30');
    expect(view.kind === 'line' && view.text).not.toContain('ignored');
  });

  it('formats a date range and the overflow count', () => {
    const range = rowView(row({ kind: 'DateRange', at: Date.UTC(2026, 10, 20, 9), until: Date.UTC(2026, 10, 22, 9) }), en, dates);
    expect(range.kind === 'line' && range.text).toMatch(/–/);
    expect(rowView(row({ kind: 'Overflow', count: 9 }), en, dates)).toEqual({ kind: 'more', text: '…and 9 more' });
  });

  it('maps emphasis to a tone', () => {
    expect(rowView(row({ kind: 'Item', emphasis: 'Danger', value: 'x' }), en, dates)).toMatchObject({ tone: 'danger' });
    expect(rowView(row({ kind: 'Destination', emphasis: 'Accent', value: 'Inbox' }), en, dates)).toMatchObject({ tone: 'accent', glyph: 'list' });
  });
});

describe('chips', () => {
  const choice: ChatChoiceDto = {
    prompt: 'p',
    kind: null,
    objectRows: [],
    options: [
      { id: 'a', label: 'A', meta: null, role: 'Primary' as const, seedId: null },
      { id: 'b', label: 'B', meta: null, role: 'Destructive' as const, seedId: null },
    ],
    escape: { id: 'c', label: 'Cancel', meta: null, role: 'Escape' as const, seedId: null },
    showMemoryToggle: false,
    rememberChoice: false,
  };

  it('puts the escape last, as a ghost', () => {
    expect(chipsOf(choice).map((o) => o.id)).toEqual(['a', 'b', 'c']);
    expect(chipsOf(choice).map((o) => chipTone(o.role))).toEqual(['primary', 'danger', 'ghost']);
    expect(chipTone('Add')).toBe('add');
    expect(chipTone('Default')).toBe('default');
  });

  it('spins the chosen chip and dims the others', () => {
    expect(chipState('a', null)).toBe('idle');
    expect(chipState('a', 'a')).toBe('running');
    expect(chipState('b', 'a')).toBe('dimmed');
  });

  it('labels the executing chip with the session label, else the generic one', () => {
    const [a, b] = choice.options as [ChatChoiceDto['options'][0], ChatChoiceDto['options'][0]];
    expect(chipLabel(a, 'a', { ...choice, executingLabel: 'Creating…' }, 'Working…')).toBe('Creating…');
    expect(chipLabel(a, 'a', choice, 'Working…')).toBe('Working…');
    expect(chipLabel(b, 'a', { ...choice, executingLabel: 'Creating…' }, 'Working…')).toBe('B');
  });

  it('swaps the chips for the edit field and hides the memory row while editing', () => {
    expect(choiceMode(choice)).toEqual({ editing: false, memory: false });
    expect(choiceMode({ ...choice, showMemoryToggle: true })).toEqual({ editing: false, memory: true });
    expect(choiceMode({ ...choice, showMemoryToggle: true, editText: '' })).toEqual({ editing: true, memory: false });
  });

  it('confirms an edit through the Primary option, else the first', () => {
    expect(editTarget(choice)?.id).toBe('a');
    expect(editTarget({ ...choice, options: [choice.options[1]!] })?.id).toBe('b');
    expect(editTarget({ ...choice, options: [] })).toBeNull();
  });

  it('numbers the batch plan and keeps each step preview', () => {
    const lines = batchLines(
      [
        { text: 'Move the call', isDestructive: false, preview: [row({ kind: 'Item', emphasis: 'Primary', value: 'Call' })] },
        { text: 'Delete Passport', isDestructive: true, preview: [] },
      ],
      en,
      dates,
    );
    expect(lines.map((l) => [l.number, l.text, l.destructive, l.rows.length])).toEqual([
      [1, 'Move the call', false, 1],
      [2, 'Delete Passport', true, 0],
    ]);
    expect(batchLines(undefined, en, dates)).toEqual([]);
  });
});

describe('bannerOf', () => {
  it('maps each session banner and passes the Pro cap through', () => {
    expect(bannerOf({ kind: 'Guest' })).toEqual({ variant: 'guest', low: false, cap: null });
    expect(bannerOf({ kind: 'Free', cap: 777, lowBalance: false })).toEqual({ variant: 'free', low: false, cap: 777 });
    expect(bannerOf({ kind: 'Free', cap: null, lowBalance: true })).toEqual({ variant: 'free', low: true, cap: null });
    expect(bannerOf({ kind: 'Premium', lowBalance: false })).toEqual({ variant: 'premium', low: false, cap: null });
  });

  it('shows nothing when the session has no banner', () => {
    expect(bannerOf(null)).toBeNull();
    expect(bannerOf(undefined)).toBeNull();
  });
});

describe('sendEffect', () => {
  it('clears the composer for a sent turn and only the files for a files-only question', () => {
    expect(sendEffect({ ok: true, value: 'sent' })).toEqual({ clear: 'all', hint: null, failure: null });
    expect(sendEffect({ ok: true, value: 'sent_attachments_only' })).toEqual({ clear: 'files', hint: null, failure: null });
  });

  it('keeps the text and says why for blank and refused — never a silent no-op', () => {
    expect(sendEffect({ ok: false, reason: 'blank' })).toEqual({ clear: 'none', hint: 'blank', failure: null });
    expect(sendEffect({ ok: false, reason: 'refused' })).toEqual({ clear: 'none', hint: 'not_sent', failure: null });
    expect(sendEffect({ ok: false, reason: 'insufficient_credits', premiumDailyCredits: null })).toMatchObject({ hint: 'not_sent' });
  });

  it('hands an AI-side failure to the error bubble', () => {
    expect(sendEffect({ ok: false, reason: 'timeout' })).toEqual({ clear: 'none', hint: null, failure: { ok: false, reason: 'timeout' } });
  });
});

describe('canStop', () => {
  const m = (role: ChatMessageDto['role'], kind: ChatChoiceDto['kind'] | undefined) =>
    ({ id: 'x', role, choice: kind === undefined ? null : { kind } }) as ChatMessageDto;

  it('offers Stop while a turn runs and while a batch plan waits', () => {
    expect(canStop({ isProcessing: true, messages: [], executingOptionId: null })).toBe(true);
    expect(canStop({ isProcessing: false, messages: [m('ASSISTANT', 'Batch')], executingOptionId: null })).toBe(true);
  });

  it('not for an ordinary choice, nor while a chip executes', () => {
    expect(canStop({ isProcessing: false, messages: [m('ASSISTANT', 'CreateChecklist')], executingOptionId: null })).toBe(false);
    expect(canStop({ isProcessing: false, messages: [m('ASSISTANT', 'Batch')], executingOptionId: 'all' })).toBe(false);
    expect(canStop({ isProcessing: false, messages: [m('USER', undefined)], executingOptionId: null })).toBe(false);
  });
});

describe('composer and thread', () => {
  it('sends on Enter only', () => {
    expect(isSendKey({ key: 'Enter', shiftKey: false, isComposing: false })).toBe(true);
    expect(isSendKey({ key: 'Enter', shiftKey: true, isComposing: false })).toBe(false);
    expect(isSendKey({ key: 'Enter', shiftKey: false, isComposing: true })).toBe(false);
  });

  it('finds the latest assistant turn', () => {
    const m = (id: string, role: ChatMessageDto['role']) => ({ id, role }) as ChatMessageDto;
    expect(latestAssistantId([m('1', 'USER'), m('2', 'ASSISTANT'), m('3', 'USER')])).toBe('2');
    expect(latestAssistantId([m('1', 'USER')])).toBeNull();
  });

  it('turns an AI-side failure into bubble text and leaves gates to the banner', () => {
    expect(failureText(en, { ok: false, reason: 'timeout' })).toBe(en.chat_error_timeout());
    expect(failureText(en, { ok: false, reason: 'error', error: { kind: 'offline' } })).toBe(en.chat_error_offline());
    expect(failureText(en, { ok: false, reason: 'insufficient_credits', premiumDailyCredits: 300 })).toBeNull();
    expect(failureText(en, { ok: false, reason: 'cancelled' })).toBeNull();
  });
});
