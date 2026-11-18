// In-memory GistiStore for development, tests and screenshots (VITE_DATA_SOURCE=mock).
// Deterministic: the clock is injected and ids come from counters. Scenarios reproduce every
// screen state of DESIGN_SPEC §7 (empty, loading, error, offline, free limit).

import type {
  CalendarEntryDto,
  ChatFailure,
  ChatMessageDto,
  ChatThreadDto,
  ChecklistId,
  ChecklistSummaryDto,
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

export const MOCK_SCENARIOS = [
  'default',
  'empty',
  'loading',
  'error',
  'offline',
  'free_limit',
  'premium',
  'anonymous',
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
}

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
      return { ...state, session: { ...state.session, isPremium: true, aiCredits: 1250 } };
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
  private chatPending = false;
  private executingOptionId: string | null = null;

  constructor(options: MockStoreOptions = {}) {
    this.now = options.now ?? (() => DEFAULT_MOCK_NOW);
    this.scenario = options.scenario ?? 'default';
    this.latencyMs = options.latencyMs ?? 0;
    this.state = applyScenario(seedState(this.now()), this.scenario, this.now());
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

  private usage(state: MockState): UsageDto {
    const lists = state.checklists.filter((c) => !c.isInbox);
    const items = state.checklists.flatMap((c) => c.fills.flatMap((f) => f.items));
    return {
      checklistCount: lists.length,
      recurringReminderCount: items.filter((i) => i.repeatRule !== null).length + lists.filter((c) => c.repeatRule).length,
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

  signInWithGoogle(): Promise<Result<undefined, SignInFailure>> {
    this.commit({
      ...this.state,
      session: {
        ...this.state.session,
        kind: 'google',
        googleEmail: 'alex@example.com',
        googleDisplayName: 'Alex Morgan',
      },
    });
    return this.settle(ok);
  }

  signOut(): Promise<Result> {
    this.commit({
      ...this.state,
      session: { ...this.state.session, kind: 'anonymous', googleEmail: null, googleDisplayName: null, googlePhotoUrl: null },
    });
    return this.settle(ok);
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
        return { inboxChecklistId: inbox.id, sections, openCount: open.length };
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
      const limits = this.state.limits;
      if (
        patch.repeatRule &&
        !current.repeatRule &&
        !this.state.session.isPremium &&
        this.usage(this.state).recurringReminderCount >= limits.maxRecurringRemindersFree
      ) {
        return { ok: false as const, reason: 'free_recurring_reminder_limit' as const, limit: limits.maxRecurringRemindersFree };
      }
      this.commit(this.withItem(ref, (i) => ({ ...i, ...patch })));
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

  subscribeChat(onValue: (thread: ChatThreadDto) => void, onError: OnError): Unsubscribe {
    return this.stream(
      (s) => ({ messages: s.chat, pending: this.chatPending, executingOptionId: this.executingOptionId }),
      onValue,
      onError,
    );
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

  async sendChatMessage(text: string, _attachments: File[]): Promise<Result<undefined, ChatFailure>> {
    const session = this.state.session;
    const cost = this.state.limits.creditCost.chatClassify;
    this.chatPending = true;
    this.commit({ ...this.state, chat: [...this.state.chat, this.message('USER', text)] });
    await this.settle(undefined);
    if (!this.chatPending) return { ok: false as const, reason: 'cancelled' as const };
    this.chatPending = false;
    if (session.aiCredits < cost) {
      const premiumDailyCredits = this.state.limits.aiDailyLimitPremium;
      this.commit({
        ...this.state,
        chat: [...this.state.chat, this.message('ASSISTANT', 'You are out of AI credits.', { paywallCtaCredits: premiumDailyCredits })],
      });
      return { ok: false as const, reason: 'insufficient_credits' as const, premiumDailyCredits };
    }
    this.commit({
      ...this.state,
      session: { ...session, aiCredits: session.aiCredits - cost },
      chat: [...this.state.chat, this.message('ASSISTANT', `Noted: ${text}`, { costCredits: cost })],
    });
    return ok;
  }

  async chooseChatOption(messageId: string, optionId: string): Promise<Result<undefined, ChatFailure>> {
    const target = this.state.chat.find((m) => m.id === messageId);
    if (!target?.choice) return fail({ kind: 'not_found' });
    this.executingOptionId = optionId;
    this.commit({ ...this.state });
    await this.settle(undefined);
    this.executingOptionId = null;
    const chosen = [...target.choice.options, ...(target.choice.escape ? [target.choice.escape] : [])].find((o) => o.id === optionId);
    this.commit({
      ...this.state,
      chat: [
        ...this.state.chat.map((m) => (m.id === messageId ? { ...m, choice: null } : m)),
        this.message('ASSISTANT', chosen?.role === 'Escape' ? 'Cancelled.' : `Done — ${chosen?.label ?? ''}.`),
      ],
    });
    return ok;
  }

  cancelChat(): void {
    if (!this.chatPending) return;
    this.chatPending = false;
    this.commit({ ...this.state });
  }

  rateChatMessage(messageId: string, rating: 'up' | 'down'): Promise<Result> {
    this.commit({ ...this.state, chat: this.state.chat.map((m) => (m.id === messageId ? { ...m, feedback: rating } : m)) });
    return this.settle(ok);
  }

  clearChat(): Promise<Result> {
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
