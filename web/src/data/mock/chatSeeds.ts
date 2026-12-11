// Chat session states the mock can open on (`?mock_chat_state=<state>`), for screenshots and e2e.
// Each mirrors a ChatSessionController state the shared facade will hand over: an agent batch plan
// waiting for consent, the which-list picker with "Remember my choice", the inline edit field, a
// chip executing, a turn in flight.
import type { ChatChoiceDto, ChatMessageDto, EpochMs } from '../contract';

export const MOCK_CHAT_STATES = ['batch', 'which_list', 'editing', 'executing', 'processing'] as const;
export type MockChatState = (typeof MOCK_CHAT_STATES)[number];

export interface ChatSeed {
  messages: ChatMessageDto[];
  /** A batch plan is waiting for consent: `cancelChat` drops it and returns true. */
  planWaiting: boolean;
  /** A turn is on the network: the typing bubble and Stop. */
  processing: boolean;
  executingOptionId: string | null;
}

function turn(id: string, role: ChatMessageDto['role'], content: string, at: EpochMs, choice: ChatChoiceDto | null = null): ChatMessageDto {
  return {
    id,
    role,
    content,
    timestamp: at,
    costCredits: role === 'ASSISTANT' ? 3 : 0,
    linkedChecklistId: null,
    attachments: [],
    choice,
    retryText: null,
    paywallCtaCredits: null,
    feedback: null,
  };
}

export function chatSeed(state: MockChatState, base: ChatMessageDto[], now: EpochMs): ChatSeed {
  const at = now - 2 * 60_000;
  const none = { planWaiting: false, processing: false, executingOptionId: null };
  switch (state) {
    case 'batch':
      return {
        ...none,
        planWaiting: true,
        messages: [
          turn('m-b1', 'USER', 'Tidy my Saturday: move the bank call, drop the old passport task, add groceries', at),
          turn('m-b2', 'ASSISTANT', 'Here is what I would do.', at + 30_000, {
            prompt: 'Apply these actions?',
            kind: 'Batch',
            objectRows: [],
            options: [{ id: 'all', label: 'Do it all', meta: null, role: 'Primary', seedId: null }],
            escape: { id: 'cancel', label: 'Cancel', meta: null, role: 'Escape', seedId: null },
            showMemoryToggle: false,
            rememberChoice: false,
            batchItems: [
              {
                text: 'Move "Call the bank about the card" to Saturday 10:00',
                isDestructive: false,
                preview: [
                  { kind: 'Item', emphasis: 'Primary', value: 'Call the bank about the card' },
                  { kind: 'Time', emphasis: 'Accent', value: '', at: now + 3 * 86_400_000 },
                ],
              },
              {
                text: 'Delete "Passport" from Business Trip',
                isDestructive: true,
                preview: [
                  { kind: 'Item', emphasis: 'Danger', value: 'Passport' },
                  { kind: 'Destination', emphasis: 'Detail', value: 'Business Trip' },
                ],
              },
              {
                text: 'Add 3 items to Weekly groceries',
                isDestructive: false,
                preview: [
                  { kind: 'Preview', emphasis: 'Detail', value: 'Eggs' },
                  { kind: 'Preview', emphasis: 'Detail', value: 'Tomatoes' },
                  { kind: 'Preview', emphasis: 'Detail', value: 'Rice' },
                ],
              },
            ],
          }),
        ],
      };
    case 'which_list':
      return {
        ...none,
        messages: [
          turn('m-w1', 'USER', 'add oat milk', at),
          turn('m-w2', 'ASSISTANT', '', at + 30_000, {
            prompt: 'Which list?',
            kind: 'PickList',
            objectRows: [{ kind: 'Item', emphasis: 'Primary', value: 'Oat milk' }],
            options: [
              { id: 'l-3', label: 'Weekly groceries', meta: '3', role: 'Default', seedId: 301 },
              { id: 'l-1', label: 'Inbox', meta: null, role: 'Default', seedId: 101 },
              { id: 'l-2', label: 'Business Trip', meta: '9', role: 'Default', seedId: 201 },
            ],
            escape: { id: 'cancel', label: 'Cancel', meta: null, role: 'Escape', seedId: null },
            showMemoryToggle: true,
            rememberChoice: false,
          }),
        ],
      };
    case 'editing':
    case 'executing': {
      const last = base.at(-1);
      if (!last?.choice) return { ...none, messages: base };
      const choice: ChatChoiceDto =
        state === 'editing' ? { ...last.choice, editText: 'Delhi trip, 3 days' } : { ...last.choice, executingLabel: 'Creating…' };
      return { ...none, executingOptionId: state === 'executing' ? 'create' : null, messages: [...base.slice(0, -1), { ...last, choice }] };
    }
    case 'processing':
      return { ...none, processing: true, messages: [...base, turn('m-p1', 'USER', 'Plan my week around the move', now - 5_000)] };
  }
}
