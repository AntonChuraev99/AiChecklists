// In-memory GistiStore for development, tests and screenshots (VITE_DATA_SOURCE=mock).
// Deterministic: the clock is injected and ids come from counters. Scenarios reproduce every
// screen state of DESIGN_SPEC §7 (empty, loading, error, offline, free limit).

import type {
  CalendarEntryDto,
  ChatChoiceDto,
  ChatContext,
  ChatFailure,
  ChatSendOutcome,
  ChatSendRefusal,
  ChatMessageDto,
  ChatThreadDto,
  ChecklistId,
  ChecklistSummaryDto,
  OutOfCreditsDto,
  ConnectivityDto,
  CreateDestination,
  CreateFailure,
  CreateInput,
  CreateProgress,
  EpochMs,
  FillId,
  FillSummaryDto,
  GistiStore,
  InboxViewDto,
  ItemId,
  LimitReason,
  LimitsDto,
  NewTask,
  OnError,
  ProjectViewDto,
  Result,
  SessionDto,
  SettingsDto,
  SignInFailure,
  StoreError,
  TaskDto,
  TaskPatch,
  TaskRef,
  TelegramFailure,
  TelegramLinkDto,
  TelegramLinkPurpose,
  TelegramLinkTokenDto,
  TodayViewDto,
  UndoToken,
  Unsubscribe,
  UpdateGroupDto,
  UsageDto,
  AttachmentDto,
  TemplateCategoryDto,
  TemplateDto,
} from '../contract';
import { INBOX_SECTION_ORDER, dueAt, endOfLocalDay, inboxSectionOf, paletteIndex, startOfLocalDay } from '../derive';
import type { MockChecklist, MockFill, MockFillItem, MockState } from './model';
import { DEFAULT_MOCK_NOW, seedState } from './seed';
import { chatSeed, type MockChatState } from './chatSeeds';

export const MOCK_SCENARIOS = [
  'default',
  'empty',
  'loading',
  'error',
  'offline',
  'free_limit',
  'premium',
  'anonymous',
  /** The credits config has not loaded (Upgrade: "Limited" / "Refilled daily"). */
  'config_partial',
  /** Unusual limits (7 / 9), a 4-digit credits cap and a 60-character email: hard-coded numbers show up. */
  'odd_limits',
] as const;
export type MockScenario = (typeof MOCK_SCENARIOS)[number];

export function isMockScenario(value: unknown): value is MockScenario {
  return typeof value === 'string' && (MOCK_SCENARIOS as readonly string[]).includes(value);
}

export interface MockStoreOptions {
  /** Fixed by default so screens are byte-stable; pass `Date.now` for a live clock. */
  now?: () => EpochMs;
  scenario?: MockScenario;
  /** Delay before command results resolve, to see spinners. 0 = next microtask. */
  latencyMs?: number;
  /** Makes `signInWithGoogle` fail with this reason (sign-in error states). */
  signInFailure?: SignInFailure['reason'];
  /** What the sign-in that left the page ended with (`takeRedirectSignInResult`); none by default. */
  redirectSignIn?: SignInFailure['reason'] | 'ok';
  /** Makes every chat turn answer with an AI-side error (a bubble with Retry). */
  chatFailure?: 'ai_unavailable' | 'timeout' | 'message_too_long';
  /** Opens the chat on a session state (batch plan, which-list, edit, executing, in flight). */
  chatState?: MockChatState;
}

export const MOCK_SIGNIN_FAILURES = ['cancelled', 'popup_blocked', 'network', 'unavailable', 'link_failed'] as const;
export const MOCK_CHAT_FAILURES = ['ai_unavailable', 'timeout', 'message_too_long'] as const;
export const MOCK_BOT_URL = 'https://t.me/gisti_app_bot';

type Listener = () => void;

const ok = { ok: true } as const;
const okValue = <T,>(value: T) => ({ ok: true as const, value });
const fail = (error: StoreError) => ({ ok: false as const, reason: 'error' as const, error });

function applyScenario(state: MockState, scenario: MockScenario, now: EpochMs): MockState {
  switch (scenario) {
    case 'empty':
      return {
        ...state,
        checklists: state.checklists
          .filter((c) => c.isInbox)
          .map((c) => ({ ...c, fills: c.fills.map((f) => ({ ...f, items: [] })) })),
        chat: [],
      };
    case 'offline':
      return { ...state, online: false, pendingWrites: 2 };
    case 'free_limit':
      return {
        ...state,
        session: { ...state.session, aiCredits: 0 },
        checklists: [
          ...state.checklists,
          {
            ...state.checklists[4]!,
            id: 6,
            name: 'Gym routine',
            position: 5,
            fills: [{ id: 601, name: 'Gym routine', isDefault: true, createdAt: now, items: [] }],
          },
        ],
      };
    case 'premium':
      return {
        ...state,
        session: { ...state.session, isPremium: true, aiCredits: 1250 },
        telegram: { linked: true, username: 'alex_morgan' },
      };
    case 'config_partial':
      return {
        ...state,
        limits: { ...state.limits, freeStartCredits: null, premiumDailyCreditsCap: null, telegramPremiumPriceStars: null },
      };
    case 'odd_limits':
      return {
        ...state,
        session: { ...state.session, googleEmail: 'alexandra.morgan-whitfield.longaddress@example-company.com' },
        limits: {
          ...state.limits,
          maxChecklistsFree: 7,
          maxFillsPerChecklistFree: 9,
          maxRemindersFree: 9,
          maxWeeklyChecklistsFree: 7,
          maxAttachmentsPerItemFree: 9,
          freeStartCredits: 1500,
          premiumDailyCreditsCap: 2500,
          telegramPremiumPriceStars: 1250,
        },
      };
    case 'anonymous':
      return {
        ...state,
        session: {
          ...state.session,
          kind: 'anonymous',
          googleEmail: null,
          googleDisplayName: null,
          aiCredits: 0,
        },
      };
    default:
      return state;
  }
}

export class MockGistiStore implements GistiStore {
  private state: MockState;
  private readonly listeners = new Set<Listener>();
  private readonly now: () => EpochMs;
  private readonly scenario: MockScenario;
  private readonly latencyMs: number;
  private nextId = 1000;
  private readonly undoStack = new Map<string, MockState>();
  private chatProcessing = false;
  private executingOptionId: string | null = null;
  /** Balance at the last refused turn (the out-of-credits latch), null = released. */
  private refusalLatch: number | null = null;
  /** A batch plan waits for consent — what `cancelChat` can drop. */
  private planWaiting = false;
  private turn: Promise<void> | null = null;
  private readonly signInFailure: SignInFailure['reason'] | undefined;
  private redirectSignIn: SignInFailure['reason'] | 'ok' | undefined;
  private readonly chatFailure: MockStoreOptions['chatFailure'];
  /** Count of `refreshPlan` calls — tests assert the dialog's visibility refresh. */
  refreshPlanCalls = 0;
  /** What the UI reported to analytics, for tests and e2e (`window.__gistiMock`). */
  readonly screenViews: string[] = [];
  chatOpenCount = 0;
  /** `shown:<source>` / `closed` / `play`, in order. */
  readonly upgradeEvents: string[] = [];

  constructor(options: MockStoreOptions = {}) {
    this.now = options.now ?? (() => DEFAULT_MOCK_NOW);
    this.scenario = options.scenario ?? 'default';
    this.latencyMs = options.latencyMs ?? 0;
    this.signInFailure = options.signInFailure;
    this.redirectSignIn = options.redirectSignIn;
    this.chatFailure = options.chatFailure;
    this.state = applyScenario(seedState(this.now()), this.scenario, this.now());
    if (options.chatState) {
      const seed = chatSeed(options.chatState, this.state.chat, this.now());
      this.state = { ...this.state, chat: seed.messages };
      this.planWaiting = seed.planWaiting;
      this.chatProcessing = seed.processing;
      this.executingOptionId = seed.executingOptionId;
    }
  }

  // ── plumbing ──────────────────────────────────────────────────────────────────────────────

  /** Emits `project(state)` now and after every change; honours the loading / error scenarios. */
  private stream<T>(project: (state: MockState) => T, onValue: (value: T) => void, onError: OnError): Unsubscribe {
    if (this.scenario === 'loading') return () => {};
    if (this.scenario === 'error') {
      queueMicrotask(() => onError({ kind: 'storage_unavailable', detail: 'mock scenario' }));
      return () => {};
    }
    const emit = () => {
      try {
        onValue(project(this.state));
      } catch (error) {
        if (isStoreError(error)) onError(error);
        else onError({ kind: 'unknown', detail: String(error) });
      }
    };
    const listener: Listener = emit;
    this.listeners.add(listener);
    emit();
    return () => {
      this.listeners.delete(listener);
    };
  }

  private commit(next: MockState): void {
    this.state = next;
    for (const listener of [...this.listeners]) listener();
  }

  private settle<T>(value: T): Promise<T> {
    if (this.latencyMs <= 0) return Promise.resolve(value);
    return new Promise((resolve) => setTimeout(() => resolve(value), this.latencyMs));
  }

  private id(prefix: string): string {
    this.nextId += 1;
    return `${prefix}-${this.nextId}`;
  }

  private numericId(): number {
    this.nextId += 1;
    return this.nextId;
  }

  private undoToken(before: MockState): UndoToken {
    const token = { id: this.id('undo') };
    this.undoStack.set(token.id, before);
    return token;
  }

  private checklist(id: ChecklistId, state = this.state): MockChecklist {
    const found = state.checklists.find((c) => c.id === id);
    if (!found) throw notFound();
    return found;
  }

  private fillOf(checklist: MockChecklist, fillId: FillId | null): MockFill {
    const fill = fillId === null ? checklist.fills.find((f) => f.isDefault) : checklist.fills.find((f) => f.id === fillId);
    if (!fill) throw notFound();
    return fill;
  }

  /** Copy-on-write update of one fill item. */
  private withItem(ref: TaskRef, change: (item: MockFillItem) => MockFillItem | null): MockState {
    return {
      ...this.state,
      checklists: this.state.checklists.map((c) =>
        c.id !== ref.checklistId
          ? c
          : {
              ...c,
              updatedAt: this.now(),
              fills: c.fills.map((f) =>
                f.id !== ref.fillId
                  ? f
                  : {
                      ...f,
                      items: f.items.flatMap((i) => {
                        if (i.id !== ref.itemId) return [i];
                        const next = change(i);
                        return next ? [next] : [];
                      }),
                    },
              ),
            },
      ),
    };
  }

  private findItem(ref: TaskRef): MockFillItem {
    const item = this.fillOf(this.checklist(ref.checklistId), ref.fillId).items.find((i) => i.id === ref.itemId);
    if (!item) throw notFound();
    return item;
  }

  // ── projections ───────────────────────────────────────────────────────────────────────────

  private toTask(c: MockChecklist, f: MockFill, i: MockFillItem): TaskDto {
    return {
      id: i.id,
      checklistId: c.id,
      checklistName: c.name,
      fillId: f.id,
      text: i.text,
      checked: i.checked,
      note: i.note,
      priority: i.priority,
      weekday: i.weekday,
      reminderAt: i.reminderAt,
      repeatRule: i.repeatRule,
      repeatNextAt: i.repeatNextAt,
      attachments: i.attachments,
      templateItemId: i.templateItemId,
      folderId: i.folderId,
    };
  }

  private summaryOf(c: MockChecklist): ChecklistSummaryDto {
    const items = this.fillOf(c, null).items;
    return {
      id: c.id,
      name: c.name,
      isInbox: c.isInbox,
      position: c.position,
      viewMode: c.viewMode,
      foldersEnabled: c.foldersEnabled,
      separateCompleted: c.separateCompleted,
      autoDeleteCompleted: c.autoDeleteCompleted,
      reminderAt: c.reminderAt,
      repeatRule: c.repeatRule,
      repeatNextAt: c.repeatNextAt,
      updatedAt: c.updatedAt,
      openCount: items.filter((i) => !i.checked).length,
      totalCount: items.length,
      paletteIndex: paletteIndex(c.id),
    };
  }

  private fillSummary(c: MockChecklist, f: MockFill): FillSummaryDto {
    return {
      id: f.id,
      checklistId: c.id,
      name: f.name,
      isDefault: f.isDefault,
      createdAt: f.createdAt,
      checkedCount: f.items.filter((i) => i.checked).length,
      totalCount: f.items.length,
    };
  }

  private allOpenTasks(state: MockState): TaskDto[] {
    return state.checklists.flatMap((c) => {
      const f = this.fillOf(c, null);
      return f.items.filter((i) => !i.checked).map((i) => this.toTask(c, f, i));
    });
  }

  /** Mirror of `ChecklistFillItem.isReminderActive`: not done, and it can still ring. */
  private isReminderActive(item: MockFillItem): boolean {
    if (item.checked) return false;
    return (item.reminderAt !== null && item.reminderAt > this.now()) || (item.repeatRule !== null && item.repeatNextAt !== null);
  }

  /** Mirror of `countActiveReminders`: default-fill tasks plus one-shot reminders of whole lists. */
  private activeReminders(state: MockState): number {
    const tasks = state.checklists.flatMap((c) => this.fillOf(c, null).items).filter((i) => this.isReminderActive(i));
    const lists = state.checklists.filter((c) => c.reminderAt !== null && c.reminderAt > this.now());
    return tasks.length + lists.length;
  }

  private reminderLimit(): LimitReason | null {
    const limit = this.state.limits.maxRemindersFree;
    if (this.state.session.isPremium || this.activeReminders(this.state) < limit) return null;
    return { ok: false, reason: 'free_reminder_limit', limit };
  }

  private usage(state: MockState): UsageDto {
    const lists = state.checklists.filter((c) => !c.isInbox);
    return {
      checklistCount: lists.length,
      activeReminderCount: this.activeReminders(state),
      weeklyChecklistCount: lists.filter((c) => c.viewMode === 'Weekly').length,
    };
  }

  private limitReached(kind: LimitReason['reason']): LimitReason | null {
    if (this.state.session.isPremium) return null;
    const limits = this.state.limits;
    const usage = this.usage(this.state);
    if (kind === 'free_checklist_limit' && usage.checklistCount >= limits.maxChecklistsFree) {
      return { ok: false, reason: kind, limit: limits.maxChecklistsFree };
    }
    return null;
  }

  // ── session and plan ──────────────────────────────────────────────────────────────────────

  subscribeSession(onValue: (session: SessionDto) => void, onError: OnError): Unsubscribe {
    return this.stream((s) => s.session, onValue, onError);
  }

  subscribeLimits(onValue: (limits: LimitsDto) => void, onError: OnError): Unsubscribe {
    return this.stream((s) => s.limits, onValue, onError);
  }

  subscribeUsage(onValue: (usage: UsageDto) => void, onError: OnError): Unsubscribe {
    return this.stream((s) => this.usage(s), onValue, onError);
  }

  subscribeConnectivity(onValue: (state: ConnectivityDto) => void, onError: OnError): Unsubscribe {
    return this.stream((s) => ({ online: s.online, pendingWrites: s.pendingWrites }), onValue, onError);
  }

  takeRedirectSignInResult(): Promise<Result<undefined, SignInFailure> | null> {
    const reason = this.redirectSignIn;
    this.redirectSignIn = undefined;
    if (!reason) return this.settle(null);
    if (reason !== 'ok') return this.settle({ ok: false as const, reason });
    this.commitGoogleSession();
    return this.settle(ok);
  }

  signInWithGoogle(): Promise<Result<undefined, SignInFailure>> {
    if (this.signInFailure) return this.settle({ ok: false as const, reason: this.signInFailure });
    this.commitGoogleSession();
    return this.settle(ok);
  }

  private commitGoogleSession(): void {
    this.commit({
      ...this.state,
      session: {
        ...this.state.session,
        kind: 'google',
        googleEmail: 'alex@example.com',
        googleDisplayName: 'Alex Morgan',
      },
    });
  }

  signOut(): Promise<Result> {
    this.commit({
      ...this.state,
      session: {
        ...this.state.session,
        kind: 'anonymous',
        googleEmail: null,
        googleDisplayName: null,
        googlePhotoUrl: null,
        isPremium: false,
      },
      telegram: { linked: false, username: null },
    });
    return this.settle(ok);
  }

  refreshPlan(): Promise<Result> {
    this.refreshPlanCalls += 1;
    if (!this.state.online) return this.settle(fail({ kind: 'offline' }));
    return this.settle(ok);
  }

  /** Mock-only: the server flipped the plan (a payment landed). Drives the Upgrade "Paid" state. */
  setPremium(isPremium: boolean): void {
    this.commit({ ...this.state, session: { ...this.state.session, isPremium } });
  }

  subscribeTelegramLink(onValue: (link: TelegramLinkDto) => void, onError: OnError): Unsubscribe {
    return this.stream((s) => (s.session.kind === 'google' ? s.telegram : { linked: false, username: null }), onValue, onError);
  }

  createTelegramLinkToken(purpose: TelegramLinkPurpose): Promise<Result<TelegramLinkTokenDto, TelegramFailure>> {
    if (this.state.session.kind !== 'google') return this.settle({ ok: false as const, reason: 'sign_in_required' as const });
    const token = this.id('tg');
    const start = purpose === 'premium' ? `premium_${token}` : token;
    return this.settle(okValue({ token, deepLink: `${MOCK_BOT_URL}?start=${start}`, expiresInSec: 600 }));
  }

  claimTelegramLink(token: string): Promise<Result<TelegramLinkDto, TelegramFailure>> {
    if (this.state.session.kind !== 'google') return this.settle({ ok: false as const, reason: 'sign_in_required' as const });
    if (token.startsWith('expired')) return this.settle({ ok: false as const, reason: 'token_expired' as const });
    if (token.startsWith('unknown')) return this.settle({ ok: false as const, reason: 'token_unknown' as const });
    const telegram = { linked: true, username: 'alex_morgan' };
    this.commit({ ...this.state, telegram });
    return this.settle(okValue(telegram));
  }

  // ── projects and fills ────────────────────────────────────────────────────────────────────

  subscribeChecklists(onValue: (lists: ChecklistSummaryDto[]) => void, onError: OnError): Unsubscribe {
    return this.stream(
      (s) =>
        [...s.checklists]
          .sort((a, b) => Number(b.isInbox) - Number(a.isInbox) || a.position - b.position)
          .map((c) => this.summaryOf(c)),
      onValue,
      onError,
    );
  }

  subscribeProject(
    checklistId: ChecklistId,
    fillId: FillId | null,
    onValue: (view: ProjectViewDto) => void,
    onError: OnError,
  ): Unsubscribe {
    return this.stream(
      (s) => {
        const c = this.checklist(checklistId, s);
        const f = this.fillOf(c, fillId);
        return {
          checklist: this.summaryOf(c),
          fill: this.fillSummary(c, f),
          fills: c.fills.map((x) => this.fillSummary(c, x)),
          folders: c.folders.map((folder) => {
            const inFolder = f.items.filter((i) => i.folderId === folder.id);
            return { id: folder.id, text: folder.text, checked: inFolder.filter((i) => i.checked).length, total: inFolder.length };
          }),
          tasks: f.items.map((i) => this.toTask(c, f, i)),
        };
      },
      onValue,
      onError,
    );
  }

  createChecklist(name: string): Promise<Result<ChecklistId, LimitReason>> {
    return this.guard(() => {
      const limit = this.limitReached('free_checklist_limit');
      if (limit) return limit;
      const id = this.numericId();
      const position = Math.max(0, ...this.state.checklists.map((c) => c.position)) + 1;
      const fresh: MockChecklist = {
        id,
        name,
        isInbox: false,
        position,
        viewMode: 'Standard',
        foldersEnabled: false,
        separateCompleted: true,
        autoDeleteCompleted: false,
        reminderAt: null,
        repeatRule: null,
        repeatNextAt: null,
        updatedAt: this.now(),
        folders: [],
        fills: [{ id: this.numericId(), name, isDefault: true, createdAt: this.now(), items: [] }],
      };
      this.commit({ ...this.state, checklists: [...this.state.checklists, fresh] });
      return okValue(id);
    });
  }

  renameChecklist(checklistId: ChecklistId, name: string): Promise<Result> {
    return this.guard(() => {
      this.checklist(checklistId);
      this.commit({
        ...this.state,
        checklists: this.state.checklists.map((c) => (c.id === checklistId ? { ...c, name, updatedAt: this.now() } : c)),
      });
      return ok;
    });
  }

  setSeparateCompleted(checklistId: ChecklistId, value: boolean): Promise<Result> {
    return this.guard(() => {
      this.checklist(checklistId);
      this.commit({
        ...this.state,
        checklists: this.state.checklists.map((c) => (c.id === checklistId ? { ...c, separateCompleted: value } : c)),
      });
      return ok;
    });
  }

  deleteChecklist(checklistId: ChecklistId): Promise<Result<UndoToken>> {
    return this.guard(() => {
      if (this.checklist(checklistId).isInbox) throw notFound();
      const token = this.undoToken(this.state);
      this.commit({ ...this.state, checklists: this.state.checklists.filter((c) => c.id !== checklistId) });
      return okValue(token);
    });
  }

  createFill(checklistId: ChecklistId, name: string): Promise<Result<FillId, LimitReason>> {
    return this.guard(() => {
      const c = this.checklist(checklistId);
      const limits = this.state.limits;
      if (!this.state.session.isPremium && c.fills.length >= limits.maxFillsPerChecklistFree) {
        return { ok: false as const, reason: 'free_fill_limit' as const, limit: limits.maxFillsPerChecklistFree };
      }
      const template = this.fillOf(c, null);
      const fill: MockFill = {
        id: this.numericId(),
        name,
        isDefault: false,
        createdAt: this.now(),
        items: template.items.map((i) => ({ ...i, id: this.id('it'), checked: false, templateItemId: i.id })),
      };
      this.commit({
        ...this.state,
        checklists: this.state.checklists.map((x) => (x.id === checklistId ? { ...x, fills: [...x.fills, fill] } : x)),
      });
      return okValue(fill.id);
    });
  }

  // ── task views ────────────────────────────────────────────────────────────────────────────

  subscribeInbox(onValue: (view: InboxViewDto) => void, onError: OnError): Unsubscribe {
    return this.stream(
      (s) => {
        const inbox = s.checklists.find((c) => c.isInbox);
        if (!inbox) throw notFound();
        const fill = this.fillOf(inbox, null);
        const now = this.now();
        const open = fill.items.filter((i) => !i.checked).map((i) => this.toTask(inbox, fill, i));
        const sections = INBOX_SECTION_ORDER.map((kind) => ({
          kind,
          tasks: open
            .filter((t) => inboxSectionOf(t, now) === kind)
            .sort((a, b) => (dueAt(a) ?? 0) - (dueAt(b) ?? 0)),
        }));
        return {
          inboxChecklistId: inbox.id,
          sections,
          openCount: open.length,
          tasks: fill.items.map((i) => this.toTask(inbox, fill, i)),
        };
      },
      onValue,
      onError,
    );
  }

  subscribeToday(onValue: (view: TodayViewDto) => void, onError: OnError): Unsubscribe {
    return this.stream(
      (s) => {
        const now = this.now();
        const dated = this.allOpenTasks(s)
          .filter((t) => dueAt(t) !== null)
          .sort((a, b) => dueAt(a)! - dueAt(b)!);
        return {
          overdue: dated.filter((t) => dueAt(t)! < now),
          today: dated.filter((t) => dueAt(t)! >= now && dueAt(t)! < endOfLocalDay(now)),
        };
      },
      onValue,
      onError,
    );
  }

  subscribeCalendar(
    range: { from: EpochMs; to: EpochMs },
    onValue: (entries: CalendarEntryDto[]) => void,
    onError: OnError,
  ): Unsubscribe {
    return this.stream(
      (s) =>
        this.allOpenTasks(s)
          .flatMap((task): CalendarEntryDto[] => {
            const at = dueAt(task);
            if (at === null || at < startOfLocalDay(range.from) || at >= range.to) return [];
            return [{ task, at, isRecurringOccurrence: task.repeatRule !== null }];
          })
          .sort((a, b) => a.at - b.at),
      onValue,
      onError,
    );
  }

  searchTasks(query: string, limit: number): Promise<Result<TaskDto[]>> {
    if (this.scenario === 'error') return this.settle(fail({ kind: 'storage_unavailable' }));
    const needle = query.trim().toLocaleLowerCase();
    if (!needle) return this.settle(okValue([]));
    const found = this.state.checklists.flatMap((c) => {
      const f = this.fillOf(c, null);
      return f.items
        .filter((i) => i.text.toLocaleLowerCase().includes(needle))
        .map((i) => ({ task: this.toTask(c, f, i), starts: i.text.toLocaleLowerCase().startsWith(needle) }));
    });
    // Prefix matches first, then open before checked; stable otherwise.
    found.sort((a, b) => Number(b.starts) - Number(a.starts) || Number(a.task.checked) - Number(b.task.checked));
    return this.settle(okValue(found.slice(0, limit).map((x) => x.task)));
  }

  subscribeTask(ref: TaskRef, onValue: (task: TaskDto) => void, onError: OnError): Unsubscribe {
    return this.stream(
      (s) => {
        const c = this.checklist(ref.checklistId, s);
        const f = this.fillOf(c, ref.fillId);
        const i = f.items.find((x) => x.id === ref.itemId);
        if (!i) throw notFound();
        return this.toTask(c, f, i);
      },
      onValue,
      onError,
    );
  }

  // ── task commands ─────────────────────────────────────────────────────────────────────────

  addTask(task: NewTask): Promise<Result<ItemId, LimitReason>> {
    return this.guard(() => {
      const c = this.checklist(task.checklistId);
      const fill = this.fillOf(c, task.fillId);
      if (fill.items.length >= this.state.limits.maxItemsPerChecklist) {
        return { ok: false as const, reason: 'item_limit' as const, limit: this.state.limits.maxItemsPerChecklist };
      }
      const id = this.id('it');
      const fresh: MockFillItem = {
        id,
        text: task.text,
        checked: false,
        note: null,
        priority: 0,
        weekday: null,
        reminderAt: task.reminderAt ?? null,
        repeatRule: null,
        repeatNextAt: null,
        attachments: [],
        templateItemId: null,
        folderId: task.folderId ?? null,
      };
      // Before any write, as in Kotlin: a refused reminder leaves no task behind.
      const refused = this.isReminderActive(fresh) ? this.reminderLimit() : null;
      if (refused) return refused;
      this.commit({
        ...this.state,
        checklists: this.state.checklists.map((x) =>
          x.id !== c.id ? x : { ...x, fills: x.fills.map((f) => (f.id === fill.id ? { ...f, items: [...f.items, fresh] } : f)) },
        ),
      });
      return okValue(id);
    });
  }

  setTaskChecked(ref: TaskRef, checked: boolean): Promise<Result<UndoToken>> {
    return this.guard(() => {
      this.findItem(ref);
      const token = this.undoToken(this.state);
      this.commit(this.withItem(ref, (i) => ({ ...i, checked })));
      return okValue(token);
    });
  }

  updateTask(ref: TaskRef, patch: TaskPatch): Promise<Result<undefined, LimitReason>> {
    return this.guard(() => {
      const current = this.findItem(ref);
      // Only a new time or rule sets a reminder; a patch that takes away is never refused.
      const setsReminder = (patch.repeatRule ?? null) !== null || (patch.reminderAt ?? null) !== null;
      // A new time for an active reminder takes no extra place.
      const refused = setsReminder && !this.isReminderActive(current) ? this.reminderLimit() : null;
      if (refused) return refused;
      this.commit(
        this.withItem(ref, (i) => {
          const next = { ...i, ...patch };
          // The Kotlin scheduler derives the next occurrence; the mock anchors it on the reminder.
          if (setsReminder) next.repeatNextAt = next.repeatRule ? next.reminderAt : null;
          else if (patch.repeatRule === null) next.repeatNextAt = null;
          // Setting a reminder reopens a done task; removing one does not.
          if (setsReminder) next.checked = false;
          return next;
        }),
      );
      return ok;
    });
  }

  setTaskFolder(ref: TaskRef, folderId: ItemId | null): Promise<Result> {
    return this.guard(() => {
      this.findItem(ref);
      if (folderId !== null && !this.checklist(ref.checklistId).folders.some((f) => f.id === folderId)) throw notFound();
      this.commit(this.withItem(ref, (i) => ({ ...i, folderId })));
      return ok;
    });
  }

  moveTask(ref: TaskRef, toChecklistId: ChecklistId): Promise<Result<TaskRef>> {
    return this.guard(() => {
      const item = this.findItem(ref);
      const target = this.checklist(toChecklistId);
      const targetFill = this.fillOf(target, null);
      const removed = this.withItem(ref, () => null);
      this.commit({
        ...removed,
        checklists: removed.checklists.map((c) =>
          c.id !== target.id
            ? c
            : {
                ...c,
                fills: c.fills.map((f) =>
                  f.id === targetFill.id ? { ...f, items: [...f.items, { ...item, folderId: null }] } : f,
                ),
              },
        ),
      });
      return okValue({ checklistId: target.id, fillId: targetFill.id, itemId: item.id });
    });
  }

  deleteTask(ref: TaskRef): Promise<Result<UndoToken>> {
    return this.guard(() => {
      this.findItem(ref);
      const token = this.undoToken(this.state);
      this.commit(this.withItem(ref, () => null));
      return okValue(token);
    });
  }

  addAttachment(
    ref: TaskRef,
    file: File,
  ): Promise<Result<AttachmentDto, LimitReason | { ok: false; reason: 'unsupported_file' }>> {
    return this.guard(() => {
      const item = this.findItem(ref);
      const limit = this.state.limits.maxAttachmentsPerItemFree;
      if (!this.state.session.isPremium && item.attachments.length >= limit) {
        return { ok: false as const, reason: 'free_attachment_limit' as const, limit };
      }
      const attachment: AttachmentDto = {
        id: this.id('att'),
        fileName: file.name,
        mimeType: file.type || null,
        sizeBytes: file.size,
        createdAt: this.now(),
        width: null,
        height: null,
        previewUrl: null,
        isImage: file.type.startsWith('image/'),
      };
      this.commit(this.withItem(ref, (i) => ({ ...i, attachments: [...i.attachments, attachment] })));
      return okValue(attachment);
    });
  }

  removeAttachment(ref: TaskRef, attachmentId: string): Promise<Result> {
    return this.guard(() => {
      this.findItem(ref);
      this.commit(this.withItem(ref, (i) => ({ ...i, attachments: i.attachments.filter((a) => a.id !== attachmentId) })));
      return ok;
    });
  }

  undo(token: UndoToken): Promise<Result> {
    const before = this.undoStack.get(token.id);
    if (!before) return this.settle(fail({ kind: 'not_found' }));
    this.undoStack.delete(token.id);
    this.commit(before);
    return this.settle(ok);
  }

  // ── templates and Create with AI ──────────────────────────────────────────────────────────

  getTemplates(): Promise<Result<{ categories: TemplateCategoryDto[]; templates: TemplateDto[] }>> {
    if (this.scenario === 'error') return this.settle(fail({ kind: 'storage_unavailable' }));
    return this.settle(okValue({ categories: this.state.categories, templates: this.state.templates }));
  }

  async useTemplate(
    templateId: string,
  ): Promise<Result<ChecklistId, LimitReason | { ok: false; reason: 'template_not_found' }>> {
    const template = this.state.templates.find((t) => t.id === templateId);
    if (!template) return this.settle({ ok: false as const, reason: 'template_not_found' as const });
    const created = await this.createChecklist(template.name);
    if (!created.ok) return created;
    const fill = this.fillOf(this.checklist(created.value), null);
    for (const text of template.items) {
      await this.addTask({ checklistId: created.value, fillId: fill.id, text });
    }
    return created;
  }

  openGalleryTemplate(
    slug: string,
  ): Promise<Result<ChecklistId, LimitReason | { ok: false; reason: 'template_not_found' }>> {
    return this.useTemplate(slug);
  }

  screenView(name: string): void {
    this.screenViews.push(name);
  }

  upgradeShown(source: string): void {
    this.upgradeEvents.push(`shown:${source}`);
  }

  upgradeClosed(): void {
    this.upgradeEvents.push('closed');
  }

  upgradePlayClicked(): void {
    this.upgradeEvents.push('play');
  }

  chatOpened(): void {
    this.chatOpenCount += 1;
  }

  async createWithAi(
    input: CreateInput,
    destination: CreateDestination,
    onProgress: (step: CreateProgress) => void,
    signal: AbortSignal,
  ): Promise<Result<ChecklistId, CreateFailure>> {
    const session = this.state.session;
    const cost = this.state.limits.creditCost.createFromSource;
    if (session.kind === 'anonymous') return this.settle({ ok: false as const, reason: 'sign_in_required' as const });
    if (session.aiCredits < cost) {
      return this.settle({ ok: false as const, reason: 'insufficient_credits' as const, required: cost, available: session.aiCredits });
    }
    if (input.source === 'link' && !/^https?:\/\/\S+\.\S+/.test(input.url)) {
      return this.settle({ ok: false as const, reason: 'invalid_url' as const });
    }
    for (const step of ['uploading', 'reading', 'building'] as const) {
      if (signal.aborted) return fail({ kind: 'unknown', detail: 'aborted' });
      onProgress(step);
      await this.settle(undefined);
    }
    this.commit({ ...this.state, session: { ...session, aiCredits: session.aiCredits - cost } });
    if (destination.kind === 'inbox') {
      const inbox = this.state.checklists.find((c) => c.isInbox)!;
      await this.addTask({ checklistId: inbox.id, fillId: null, text: 'Checklist from your source' });
      return okValue(inbox.id);
    }
    return this.createChecklist('Checklist from your source');
  }

  // ── AI chat ───────────────────────────────────────────────────────────────────────────────
  // Mirrors ChatSessionController: `send` takes the turn and returns; the reply (or an AI-side
  // error carrying `retryText`) lands in the thread later. Copy is English — the real facade hands
  // over text the shared copy already localized.

  subscribeChat(onValue: (thread: ChatThreadDto) => void, onError: OnError): Unsubscribe {
    return this.stream(
      (s) => ({
        messages: s.chat,
        isProcessing: this.chatProcessing,
        executingOptionId: this.executingOptionId,
        outOfCredits: this.outOfCredits(s),
      }),
      onValue,
      onError,
    );
  }

  /**
   * OutOfCreditsBannerState: Guest before Google sign-in; otherwise shown when the wallet is empty
   * or the refusal latch (balance at the last refusal) still holds.
   */
  private outOfCredits(s: MockState): OutOfCreditsDto | null {
    const session = s.session;
    if (session.kind === 'anonymous') return { kind: 'Guest' };
    const latched = this.refusalLatch !== null && session.aiCredits <= this.refusalLatch;
    if (session.aiCredits > 0 && !latched) return null;
    const lowBalance = session.aiCredits > 0;
    return session.isPremium ? { kind: 'Premium', lowBalance } : { kind: 'Free', cap: s.limits.premiumDailyCreditsCap, lowBalance };
  }

  /** Test hook: resolves when the running turn has answered. */
  whenChatIdle(): Promise<void> {
    return this.turn ?? Promise.resolve();
  }

  private message(role: ChatMessageDto['role'], content: string, extra: Partial<ChatMessageDto> = {}): ChatMessageDto {
    return {
      id: this.id('m'),
      role,
      content,
      timestamp: this.now(),
      costCredits: 0,
      linkedChecklistId: null,
      attachments: [],
      choice: null,
      retryText: null,
      paywallCtaCredits: null,
      feedback: null,
      ...extra,
    };
  }

  private patchChoice(update: (choice: ChatChoiceDto) => ChatChoiceDto): boolean {
    const index = this.state.chat.findLastIndex((m) => m.choice !== null);
    if (index === -1) return false;
    const chat = [...this.state.chat];
    chat[index] = { ...chat[index]!, choice: update(chat[index]!.choice!) };
    this.commit({ ...this.state, chat });
    return true;
  }

  async sendChatMessage(
    text: string,
    attachments: File[],
    context?: ChatContext | null,
  ): Promise<Result<ChatSendOutcome, ChatFailure | ChatSendRefusal>> {
    const value = text.trim();
    if (!value && attachments.length === 0) return this.settle({ ok: false as const, reason: 'blank' as const });
    // admitNewTurn: one turn at a time.
    if (this.chatProcessing) return this.settle({ ok: false as const, reason: 'refused' as const });
    const cost = this.state.limits.creditCost.chatClassify;
    // The server refusal (402) as the mock sees it: the latch is set, nothing enters the thread.
    if (this.state.session.kind === 'anonymous' || this.state.session.aiCredits < cost) {
      this.refusalLatch = this.state.session.aiCredits;
      this.commit({ ...this.state });
      return this.settle({ ok: false as const, reason: 'refused' as const });
    }
    const userAttachments = attachments.map((file) => ({
      id: this.id('ca'),
      fileName: file.name,
      mimeType: file.type || null,
      previewUrl: null,
    }));
    const userTurn = this.message('USER', value, { attachments: userAttachments });
    // Typing past a plan waiting for consent abandons it (abandonPendingPlan).
    const chat = this.state.chat.map((m) => (m.choice?.kind === 'Batch' ? { ...m, choice: null } : m));
    this.planWaiting = false;
    if (!value) {
      // Files only → the "create from this file" question, no classifier round.
      this.commit({
        ...this.state,
        chat: [
          ...chat,
          userTurn,
          this.message('ASSISTANT', '', {
            choice: {
              prompt: 'Create a checklist from this file?',
              kind: 'CreateChecklist',
              objectRows: userAttachments.map((a) => ({ kind: 'File' as const, emphasis: 'Primary' as const, value: a.fileName })),
              options: [{ id: 'create', label: 'Create', meta: null, role: 'Primary', seedId: null }],
              escape: { id: 'cancel', label: 'Cancel', meta: null, role: 'Escape', seedId: null },
              showMemoryToggle: false,
              rememberChoice: false,
            },
          }),
        ],
      });
      return this.settle(okValue('sent_attachments_only' as const));
    }
    this.chatProcessing = true;
    this.commit({ ...this.state, chat: [...chat, userTurn] });
    this.turn = this.answer(value, context ?? null, cost);
    return this.settle(okValue('sent' as const));
  }

  private async answer(text: string, context: ChatContext | null, cost: number): Promise<void> {
    // The network round: a macrotask at least, so the taken turn shows its typing bubble first.
    await new Promise((resolve) => setTimeout(resolve, this.latencyMs));
    this.chatProcessing = false;
    this.turn = null;
    if (this.chatFailure) {
      const copy = { ai_unavailable: "The AI service didn't respond. Try again.", timeout: 'The request timed out. Please try again.', message_too_long: 'That message is too long. Shorten it and try again.' };
      this.commit({ ...this.state, chat: [...this.state.chat, this.message('ASSISTANT', copy[this.chatFailure], { retryText: text })] });
      return;
    }
    this.refusalLatch = null; // an answered turn releases the latch
    const about = context ? ` (${context.text})` : '';
    this.commit({
      ...this.state,
      session: { ...this.state.session, aiCredits: this.state.session.aiCredits - cost },
      chat: [...this.state.chat, this.message('ASSISTANT', `Noted: ${text}${about}`, { costCredits: cost })],
    });
  }

  async chooseChatOption(messageId: string, optionId: string): Promise<Result<undefined, ChatFailure>> {
    const target = this.state.chat.find((m) => m.id === messageId);
    if (!target?.choice) return fail({ kind: 'not_found' });
    if (this.executingOptionId !== null) return ok; // one tap only while a chip executes
    const choice = target.choice;
    const chosen = [...choice.options, ...(choice.escape ? [choice.escape] : [])].find((o) => o.id === optionId);
    if (!chosen) return fail({ kind: 'not_found' });
    const closeWith = (reply: string) =>
      this.commit({
        ...this.state,
        chat: [...this.state.chat.map((m) => (m.id === messageId ? { ...m, choice: null } : m)), this.message('ASSISTANT', reply)],
      });
    if (chosen.role === 'Escape') {
      this.planWaiting = false;
      closeWith('Okay, cancelled.');
      return this.settle(ok);
    }
    if (chosen.id === 'edit') {
      // ChoiceAction.Edit: open the inline field seeded with the editable text.
      const seed = choice.objectRows.find((r) => r.kind === 'Name' || r.kind === 'Item')?.value ?? '';
      this.patchChoice((c) => ({ ...c, editText: seed }));
      return this.settle(ok);
    }
    await this.execute(messageId, chosen.id, chosen.label, choice);
    return ok;
  }

  private async execute(messageId: string, optionId: string, label: string, choice: ChatChoiceDto): Promise<void> {
    this.executingOptionId = optionId;
    const executingLabel = choice.kind === 'Batch' ? 'Working…' : choice.kind === 'CreateChecklist' ? 'Creating…' : 'Adding…';
    this.patchChoice((c) => ({ ...c, executingLabel }));
    await this.settle(undefined);
    this.executingOptionId = null;
    this.planWaiting = false;
    const remembered = choice.showMemoryToggle && choice.rememberChoice ? ` I'll add there by default from now on.` : '';
    this.commit({
      ...this.state,
      chat: [
        ...this.state.chat.map((m) => (m.id === messageId ? { ...m, choice: null } : m)),
        this.message('ASSISTANT', `Done — ${label}.${remembered}`),
      ],
    });
  }

  editChatChoice(text: string): Promise<Result> {
    const done = this.patchChoice((c) => (c.editText === undefined ? c : { ...c, editText: text }));
    return this.settle(done ? ok : fail({ kind: 'not_found' }));
  }

  async confirmChatChoiceEdit(): Promise<Result<undefined, { ok: false; reason: 'blank' }>> {
    const target = this.state.chat.findLast((m) => m.choice?.editText !== undefined);
    if (!target?.choice) return fail({ kind: 'not_found' });
    const edited = target.choice.editText!.trim();
    if (!edited) return this.settle({ ok: false as const, reason: 'blank' as const });
    const primary = target.choice.options.find((o) => o.role === 'Primary') ?? target.choice.options[0];
    if (!primary) return fail({ kind: 'not_found' });
    const { editText: _closed, ...rest } = target.choice;
    const closedChoice: ChatChoiceDto = rest;
    this.patchChoice(() => closedChoice);
    await this.execute(target.id, primary.id, `${primary.label}: ${edited}`, closedChoice);
    return ok;
  }

  setRememberChoice(value: boolean): Promise<Result> {
    const done = this.patchChoice((c) => (c.showMemoryToggle ? { ...c, rememberChoice: value } : c));
    return this.settle(done ? ok : fail({ kind: 'not_found' }));
  }

  cancelChat(): Promise<boolean> {
    // A plan waiting for consent is dropped (no reply); a turn on the network is not aborted.
    if (!this.planWaiting) return this.settle(false);
    this.planWaiting = false;
    this.commit({ ...this.state, chat: this.state.chat.map((m) => (m.choice?.kind === 'Batch' ? { ...m, choice: null } : m)) });
    return this.settle(true);
  }

  rateChatMessage(messageId: string, rating: 'up' | 'down'): Promise<Result> {
    this.commit({ ...this.state, chat: this.state.chat.map((m) => (m.id === messageId ? { ...m, feedback: rating } : m)) });
    return this.settle(ok);
  }

  clearChat(): Promise<Result> {
    this.planWaiting = false;
    this.commit({ ...this.state, chat: [] });
    return this.settle(ok);
  }

  // ── updates and settings ──────────────────────────────────────────────────────────────────

  subscribeUpdates(onValue: (groups: UpdateGroupDto[]) => void, onError: OnError): Unsubscribe {
    return this.stream((s) => s.updates, onValue, onError);
  }

  markUpdatesSeen(): Promise<Result> {
    this.commit({ ...this.state, updates: this.state.updates.map((g) => ({ ...g, unread: false })) });
    return this.settle(ok);
  }

  subscribeSettings(onValue: (settings: SettingsDto) => void, onError: OnError): Unsubscribe {
    return this.stream((s) => s.settings, onValue, onError);
  }

  updateSettings(patch: Partial<SettingsDto>): Promise<Result> {
    this.commit({ ...this.state, settings: { ...this.state.settings, ...patch } });
    return this.settle(ok);
  }

  // ── helpers ───────────────────────────────────────────────────────────────────────────────

  /** Runs a command body; a thrown StoreError becomes `{ ok: false, reason: 'error' }`. */
  private guard<R>(body: () => R): Promise<R | ReturnType<typeof fail>> {
    if (this.scenario === 'error') return this.settle(fail({ kind: 'storage_unavailable' }));
    try {
      return this.settle(body());
    } catch (error) {
      return this.settle(fail(isStoreError(error) ? error : { kind: 'unknown', detail: String(error) }));
    }
  }
}

function notFound(): StoreError {
  return { kind: 'not_found' };
}

function isStoreError(value: unknown): value is StoreError {
  return typeof value === 'object' && value !== null && 'kind' in value && typeof (value as { kind: unknown }).kind === 'string';
}
