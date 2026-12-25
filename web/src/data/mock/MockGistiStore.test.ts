import { describe, expect, it } from 'vitest';
import type {
  ChatThreadDto,
  InboxViewDto,
  LimitsDto,
  ProjectViewDto,
  SessionDto,
  StoreError,
  TaskDto,
  TaskRef,
  TelegramLinkDto,
  UsageDto,
} from '../contract';
import { MockGistiStore } from './MockGistiStore';
import { DEFAULT_MOCK_NOW } from './seed';

/** First value a stream emits (mock streams emit synchronously on subscribe). */
function first<T>(subscribe: (onValue: (v: T) => void, onError: (e: StoreError) => void) => () => void): T {
  let value: T | undefined;
  const unsubscribe = subscribe(
    (v) => {
      value = v;
    },
    (e) => {
      throw new Error(`stream error: ${e.kind}`);
    },
  );
  unsubscribe();
  if (value === undefined) throw new Error('stream did not emit');
  return value;
}

describe('MockGistiStore', () => {
  it('is deterministic for the same clock', () => {
    const a = new MockGistiStore();
    const b = new MockGistiStore();
    expect(first<InboxViewDto>((v, e) => a.subscribeInbox(v, e))).toEqual(first<InboxViewDto>((v, e) => b.subscribeInbox(v, e)));
  });

  it('splits the Inbox into the four sections, open tasks only', () => {
    const store = new MockGistiStore({ now: () => DEFAULT_MOCK_NOW });
    const inbox = first<InboxViewDto>((v, e) => store.subscribeInbox(v, e));
    expect(inbox.sections.map((s) => s.kind)).toEqual(['OVERDUE', 'TODAY', 'UPCOMING', 'ANYTIME']);
    expect(inbox.sections.flatMap((s) => s.tasks).every((t) => !t.checked)).toBe(true);
    expect(inbox.sections.find((s) => s.kind === 'OVERDUE')!.tasks.map((t) => t.text)).toEqual(['Renew passport']);
    expect(inbox.openCount).toBe(6);
  });

  it('re-emits after a command and undoes it', async () => {
    const store = new MockGistiStore();
    const seen: InboxViewDto[] = [];
    const unsubscribe = store.subscribeInbox((v) => seen.push(v), () => {});
    const task = seen[0]!.sections.find((s) => s.kind === 'ANYTIME')!.tasks[0]!;
    const ref: TaskRef = { checklistId: task.checklistId, fillId: task.fillId, itemId: task.id };
    const result = await store.setTaskChecked(ref, true);
    expect(seen.at(-1)!.openCount).toBe(5);
    if (!result.ok) throw new Error('setTaskChecked failed');
    await store.undo(result.value);
    expect(seen.at(-1)!.openCount).toBe(6);
    unsubscribe();
  });

  it('refuses the 6th free checklist with a typed limit result, not a string', async () => {
    const store = new MockGistiStore({ scenario: 'free_limit' });
    expect(first<UsageDto>((v, e) => store.subscribeUsage(v, e)).checklistCount).toBe(5);
    expect(await store.createChecklist('One more')).toEqual({ ok: false, reason: 'free_checklist_limit', limit: 5 });
  });

  it('lets a premium user past the free limit', async () => {
    const store = new MockGistiStore({ scenario: 'premium' });
    await store.createChecklist('Extra');
    const result = await store.createChecklist('Another');
    expect(result.ok).toBe(true);
  });

  it('delivers the error scenario through onError, never as a value', async () => {
    const store = new MockGistiStore({ scenario: 'error' });
    const errors: StoreError[] = [];
    store.subscribeInbox(
      () => {
        throw new Error('must not emit a value');
      },
      (e) => errors.push(e),
    );
    await Promise.resolve();
    expect(errors).toEqual([{ kind: 'storage_unavailable', detail: 'mock scenario' }]);
    expect(await store.createChecklist('x')).toEqual({ ok: false, reason: 'error', error: { kind: 'storage_unavailable' } });
  });

  it('reports a deleted task as not_found on its stream', async () => {
    const store = new MockGistiStore();
    const ref: TaskRef = { checklistId: 1, fillId: 101, itemId: 'in-5' };
    const errors: StoreError[] = [];
    store.subscribeTask(ref, () => {}, (e) => errors.push(e));
    await store.deleteTask(ref);
    expect(errors).toEqual([{ kind: 'not_found' }]);
  });

  it('hands the Inbox over in manual order with checked tasks, for the Display projection', () => {
    const store = new MockGistiStore();
    const inbox = first<InboxViewDto>((v, e) => store.subscribeInbox(v, e));
    expect(inbox.tasks.map((t) => t.id)).toEqual(['in-1', 'in-2', 'in-3', 'in-4', 'in-5', 'in-6', 'in-7']);
    expect(inbox.tasks.find((t) => t.id === 'in-7')!.checked).toBe(true);
  });

  it('moves a task between folders of the same list, and refuses an unknown folder', async () => {
    const store = new MockGistiStore();
    const ref: TaskRef = { checklistId: 2, fillId: 201, itemId: 'bt-4' };
    expect(await store.setTaskFolder(ref, 'f-docs')).toEqual({ ok: true });
    expect(first<TaskDto>((v, e) => store.subscribeTask(ref, v, e)).folderId).toBe('f-docs');
    expect(await store.setTaskFolder(ref, null)).toEqual({ ok: true });
    expect(first<TaskDto>((v, e) => store.subscribeTask(ref, v, e)).folderId).toBeNull();
    expect(await store.setTaskFolder(ref, 'f-nope')).toEqual({ ok: false, reason: 'error', error: { kind: 'not_found' } });
  });

  it('anchors the next occurrence on the reminder when a repeat is set, and clears it with the rule', async () => {
    const store = new MockGistiStore();
    const ref: TaskRef = { checklistId: 1, fillId: 101, itemId: 'in-2' };
    const rule = { type: 'DAILY' as const, interval: 1, weekDays: null, endCondition: { kind: 'never' as const }, resetChecks: false };
    await store.updateTask(ref, { repeatRule: rule });
    const repeating = first<TaskDto>((v, e) => store.subscribeTask(ref, v, e));
    expect(repeating.repeatNextAt).toBe(repeating.reminderAt);
    await store.updateTask(ref, { repeatRule: null });
    expect(first<TaskDto>((v, e) => store.subscribeTask(ref, v, e)).repeatNextAt).toBeNull();
  });

  describe('reminder limit: active one-off and repeating together', () => {
    const later = DEFAULT_MOCK_NOW + 3_600_000;
    const daily = { type: 'DAILY' as const, interval: 1, weekDays: null, endCondition: { kind: 'never' as const }, resetChecks: false };
    const at = (itemId: string): TaskRef => ({ checklistId: 1, fillId: 101, itemId });
    const used = (store: MockGistiStore) => first<UsageDto>((v, e) => store.subscribeUsage(v, e)).activeReminderCount;
    const task = (store: MockGistiStore, ref: TaskRef) => first<TaskDto>((v, e) => store.subscribeTask(ref, v, e));
    const refusal = { ok: false, reason: 'free_reminder_limit', limit: 5 };

    it('counts what can still ring and refuses the 6th of either kind, leaving nothing behind', async () => {
      const store = new MockGistiStore();
      // Four one-offs ahead and one repeat; two dates that already passed take no place.
      expect(used(store)).toBe(5);
      expect(await store.addTask({ checklistId: 1, fillId: null, text: 'Sixth', reminderAt: later })).toEqual(refusal);
      expect(first<InboxViewDto>((v, e) => store.subscribeInbox(v, e)).tasks.map((t) => t.text)).not.toContain('Sixth');
      expect(await store.updateTask(at('in-5'), { reminderAt: later })).toEqual(refusal);
      expect(await store.updateTask(at('in-5'), { repeatRule: daily })).toEqual(refusal);
    });

    it('moves an active reminder for free, and a done task gives its place back', async () => {
      const store = new MockGistiStore();
      expect(await store.updateTask(at('in-2'), { reminderAt: later })).toEqual({ ok: true });
      await store.setTaskChecked(at('in-2'), true);
      expect(used(store)).toBe(4);
      expect(await store.updateTask(at('in-5'), { reminderAt: later })).toEqual({ ok: true });
      expect(used(store)).toBe(5);
    });

    it('holds the limit at the configured value, not at 5', async () => {
      const store = new MockGistiStore({ scenario: 'odd_limits' });
      for (const id of ['in-5', 'in-6', 'gr-1', 'gr-3']) {
        const ref = id.startsWith('gr') ? { checklistId: 3, fillId: 301, itemId: id } : at(id);
        expect(await store.updateTask(ref, { reminderAt: later })).toEqual({ ok: true });
      }
      expect(used(store)).toBe(9);
      expect(await store.updateTask(at('in-1'), { reminderAt: later })).toEqual({ ok: false, reason: 'free_reminder_limit', limit: 9 });
    });

    it.each([
      ['the repeat', { repeatRule: null }],
      ['the date', { reminderAt: null }],
      ['both', { reminderAt: null, repeatRule: null }],
    ])('removing %s of a done task is never refused and leaves it done', async (_name, patch) => {
      const store = new MockGistiStore();
      await store.updateTask(at('in-2'), { repeatRule: daily });
      await store.setTaskChecked(at('in-2'), true);
      // Back at the limit while the task is done.
      expect(await store.updateTask(at('in-5'), { reminderAt: later })).toEqual({ ok: true });
      expect(used(store)).toBe(5);
      expect(await store.updateTask(at('in-2'), patch)).toEqual({ ok: true });
      expect(task(store, at('in-2')).checked).toBe(true);
    });

    it('keeps the repeat running when only the date is removed', async () => {
      const store = new MockGistiStore();
      await store.updateTask(at('in-2'), { repeatRule: daily });
      const before = task(store, at('in-2')).repeatNextAt;
      await store.updateTask(at('in-2'), { reminderAt: null });
      expect(task(store, at('in-2')).repeatNextAt).toBe(before);
    });

    it('reopens a done task when a reminder is set, not when it is removed', async () => {
      const store = new MockGistiStore();
      await store.setTaskChecked(at('in-2'), true);
      await store.updateTask(at('in-2'), { reminderAt: later });
      expect(task(store, at('in-2')).checked).toBe(false);
      await store.setTaskChecked(at('in-2'), true);
      await store.updateTask(at('in-2'), { reminderAt: null, repeatRule: null });
      expect(task(store, at('in-2')).checked).toBe(true);
    });
  });

  it('builds the project view with folder progress and fills', () => {
    const store = new MockGistiStore();
    const view = first<ProjectViewDto>((v, e) => store.subscribeProject(2, null, v, e));
    expect(view.fills.map((f) => f.name)).toEqual(['Business Trip', 'Delhi · Nov 11']);
    expect(view.folders.find((f) => f.id === 'f-docs')).toEqual({ id: 'f-docs', text: 'Documents', checked: 1, total: 3 });
  });

  it('charges Create with AI and refuses it without credits', async () => {
    const store = new MockGistiStore();
    const steps: string[] = [];
    const created = await store.createWithAi(
      { source: 'text', text: 'pack for Delhi' },
      { kind: 'new_checklist' },
      (s) => steps.push(s),
      new AbortController().signal,
    );
    expect(created.ok).toBe(true);
    expect(steps).toEqual(['uploading', 'reading', 'building']);
    const broke = new MockGistiStore({ scenario: 'free_limit' });
    expect(
      await broke.createWithAi({ source: 'text', text: 'x' }, { kind: 'inbox' }, () => {}, new AbortController().signal),
    ).toEqual({ ok: false, reason: 'insufficient_credits', required: 20, available: 0 });
  });

  describe('W2 contract', () => {
    const chat = (store: MockGistiStore) => first<ChatThreadDto>((v, e) => store.subscribeChat(v, e));

    it('takes a turn, then answers it with the task context and charges for it', async () => {
      const store = new MockGistiStore();
      const before = first<SessionDto>((v, e) => store.subscribeSession(v, e)).aiCredits;
      const ref = { checklistId: 1, fillId: 1, itemId: 'x' };
      expect(await store.sendChatMessage('what next', [], { kind: 'task', ref, text: 'Renew passport' })).toEqual({ ok: true, value: 'sent' });
      expect(chat(store).isProcessing).toBe(true);
      expect(chat(store).messages.at(-1)!.content).toBe('what next');
      expect(await store.sendChatMessage('again', [])).toEqual({ ok: false, reason: 'refused' });
      await store.whenChatIdle();
      const thread = chat(store);
      expect(thread.isProcessing).toBe(false);
      expect(thread.messages.at(-1)!.content).toBe('Noted: what next (Renew passport)');
      expect(first<SessionDto>((v, e) => store.subscribeSession(v, e)).aiCredits).toBeLessThan(before);
    });

    it('refuses a blank send with a reason, not silently', async () => {
      const store = new MockGistiStore();
      const n = chat(store).messages.length;
      expect(await store.sendChatMessage('   ', [])).toEqual({ ok: false, reason: 'blank' });
      expect(chat(store).messages).toHaveLength(n);
    });

    it('turns files without text into the create-from-file question', async () => {
      const store = new MockGistiStore();
      const file = new File(['x'], 'receipt.pdf', { type: 'application/pdf' });
      expect(await store.sendChatMessage('', [file])).toEqual({ ok: true, value: 'sent_attachments_only' });
      const last = chat(store).messages.at(-1)!;
      expect(last.choice?.objectRows).toEqual([{ kind: 'File', emphasis: 'Primary', value: 'receipt.pdf' }]);
    });

    it('latches the out-of-credits banner on a refusal and adds no turn', async () => {
      const guest = new MockGistiStore({ scenario: 'anonymous' });
      expect(chat(guest).outOfCredits).toEqual({ kind: 'Guest' });
      const n = chat(guest).messages.length;
      expect(await guest.sendChatMessage('hi', [])).toEqual({ ok: false, reason: 'refused' });
      expect(chat(guest).messages).toHaveLength(n);
      const broke = new MockGistiStore({ scenario: 'free_limit' });
      expect(await broke.sendChatMessage('hi', [])).toEqual({ ok: false, reason: 'refused' });
      expect(chat(broke).outOfCredits).toEqual({ kind: 'Free', cap: 300, lowBalance: false });
      const paid = new MockGistiStore();
      expect(chat(paid).outOfCredits).toBeNull();
    });

    it('answers an AI-side failure with a retryable bubble, keeping the user turn', async () => {
      const store = new MockGistiStore({ chatFailure: 'timeout' });
      expect(await store.sendChatMessage('hi', [])).toEqual({ ok: true, value: 'sent' });
      await store.whenChatIdle();
      const [user, reply] = chat(store).messages.slice(-2);
      expect(user!.content).toBe('hi');
      expect(reply!.retryText).toBe('hi');
    });

    it('opens, edits and confirms the inline edit; a blank edit is refused', async () => {
      const store = new MockGistiStore();
      const card = chat(store).messages.at(-1)!;
      await store.chooseChatOption(card.id, 'edit');
      expect(chat(store).messages.at(-1)!.choice!.editText).toBe('Delhi trip');
      await store.editChatChoice('  ');
      expect(await store.confirmChatChoiceEdit()).toEqual({ ok: false, reason: 'blank' });
      await store.editChatChoice('Delhi, 4 days');
      expect(await store.confirmChatChoiceEdit()).toEqual({ ok: true });
      const thread = chat(store);
      expect(thread.messages.some((m) => m.choice)).toBe(false);
      expect(thread.messages.at(-1)!.content).toContain('Delhi, 4 days');
    });

    it('remembers the pick only on the which-list picker, and says so', async () => {
      const store = new MockGistiStore({ chatState: 'which_list' });
      const card = chat(store).messages.at(-1)!;
      expect(card.choice).toMatchObject({ showMemoryToggle: true, rememberChoice: false });
      expect(await store.setRememberChoice(true)).toEqual({ ok: true });
      expect(chat(store).messages.at(-1)!.choice!.rememberChoice).toBe(true);
      await store.chooseChatOption(card.id, 'l-3');
      expect(chat(store).messages.at(-1)!.content).toContain('by default');
    });

    it('cancel drops a waiting plan (true) but not a turn already on the network (false)', async () => {
      const plan = new MockGistiStore({ chatState: 'batch' });
      expect(chat(plan).messages.at(-1)!.choice!.batchItems).toHaveLength(3);
      expect(await plan.cancelChat()).toBe(true);
      expect(chat(plan).messages.some((m) => m.choice)).toBe(false);
      expect(await plan.cancelChat()).toBe(false);
      const busy = new MockGistiStore();
      await busy.sendChatMessage('slow one', []);
      expect(await busy.cancelChat()).toBe(false);
      await busy.whenChatIdle();
      expect(chat(busy).messages.at(-1)!.content).toBe('Noted: slow one');
    });

    it('finds tasks by text, prefix matches first, at most the limit', async () => {
      const store = new MockGistiStore();
      const result = await store.searchTasks('pass', 3);
      if (!result.ok) throw new Error('searchTasks failed');
      expect(result.value.length).toBeGreaterThan(0);
      expect(result.value.length).toBeLessThanOrEqual(3);
      expect(result.value[0]!.text.toLowerCase().startsWith('pass') || result.value.every((t) => !t.text.toLowerCase().startsWith('pass'))).toBe(true);
      expect(result.value.every((t) => t.text.toLowerCase().includes('pass'))).toBe(true);
      const none = await store.searchTasks('zzzz-nothing', 5);
      expect(none).toEqual({ ok: true, value: [] });
    });

    it('links Telegram only for a Google session and reads the token kind', async () => {
      const guest = new MockGistiStore({ scenario: 'anonymous' });
      expect(await guest.createTelegramLinkToken('premium')).toEqual({ ok: false, reason: 'sign_in_required' });
      const store = new MockGistiStore();
      const token = await store.createTelegramLinkToken('premium');
      if (!token.ok) throw new Error('token failed');
      expect(token.value.deepLink).toContain(`start=premium_${token.value.token}`);
      expect(await store.claimTelegramLink('expired-abc')).toEqual({ ok: false, reason: 'token_expired' });
      expect(await store.claimTelegramLink('unknown-abc')).toEqual({ ok: false, reason: 'token_unknown' });
      const linked = await store.claimTelegramLink('good-token-1');
      expect(linked.ok).toBe(true);
      expect(first<TelegramLinkDto>((v, e) => store.subscribeTelegramLink(v, e)).linked).toBe(true);
    });

    it('refreshes the plan, fails offline, and flips Premium on demand', async () => {
      const store = new MockGistiStore();
      expect(await store.refreshPlan()).toEqual({ ok: true });
      expect(store.refreshPlanCalls).toBe(1);
      store.setPremium(true);
      expect(first<SessionDto>((v, e) => store.subscribeSession(v, e)).isPremium).toBe(true);
      const offline = new MockGistiStore({ scenario: 'offline' });
      expect(await offline.refreshPlan()).toEqual({ ok: false, reason: 'error', error: { kind: 'offline' } });
    });

    it('serves the credits config as null until it is loaded', () => {
      const limits = first<LimitsDto>((v, e) => new MockGistiStore({ scenario: 'config_partial' }).subscribeLimits(v, e));
      expect([limits.freeStartCredits, limits.premiumDailyCreditsCap, limits.telegramPremiumPriceStars]).toEqual([null, null, null]);
    });
  });
});
