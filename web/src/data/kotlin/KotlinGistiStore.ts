// The production GistiStore: the shared Kotlin data graph (`GistiWebStore`, shared/src/jsMain) over
// the TypeScript ports. Kotlin owns every rule (gates, sync, reminders, chat); this adapter only
// moves JSON across the boundary and derives the list views from ONE workspace stream
// (workspace.ts), so a single Room/Flow subscription serves the whole UI.
import { GistiWebStore, WebUpload } from 'gisti-shared';
import type {
  AttachmentDto,
  CalendarEntryDto,
  ChatContext,
  ChatFailure,
  ChatSendOutcome,
  ChatSendRefusal,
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
  TemplateCategoryDto,
  TemplateDto,
  TodayViewDto,
  UndoToken,
  Unsubscribe,
  UpdateGroupDto,
  UsageDto,
} from '../contract';
import { STORAGE_KEYS, readPref } from '../../app/storage';
import { parseLocalePref, resolveLocale } from '../../i18n/locale';
import { createFirebaseApp } from './firebaseApp';
import { FirebaseAmplitudeAnalyticsPort } from './ports/analyticsPort';
import { FirebaseAuthPort } from './ports/authPort';
import { FirebaseFirestorePort } from './ports/firestorePort';
import { FirebaseRemoteConfigPort } from './ports/remoteConfigPort';
import { WebStringsPort } from './ports/stringsPort';
import { StaticTemplatesPort } from './ports/templatesPort';
import {
  NotFoundError,
  calendarView,
  checklistsView,
  inboxView,
  projectView,
  searchTasks,
  taskView,
  todayView,
  usageView,
  type Workspace,
} from './workspace';

type KotlinStream = (onNext: (json: string) => void, onError: (json: string) => void) => () => void;

function parseError(json: string): StoreError {
  try {
    return JSON.parse(json) as StoreError;
  } catch {
    return { kind: 'unknown', detail: json };
  }
}

function toStoreError(error: unknown): StoreError {
  if (error instanceof NotFoundError) return { kind: 'not_found' };
  return { kind: 'unknown', detail: error instanceof Error ? error.message : String(error) };
}

const failure = (error: StoreError) => ({ ok: false as const, reason: 'error' as const, error });

async function bytesOf(blob: Blob): Promise<Int8Array> {
  return new Int8Array(await blob.arrayBuffer());
}

async function uploadOf(file: Blob, fallbackName: string): Promise<WebUpload> {
  const name = file instanceof File ? file.name : fallbackName;
  return new WebUpload(name, file.type || 'application/octet-stream', await bytesOf(file));
}

/**
 * One Kotlin stream shared by every subscriber: subscribed on first use, the latest value replayed
 * to late subscribers, errors fanned out. (The Kotlin side `shareIn`s too; this keeps the JSON
 * parsing to one pass per emission.)
 */
class SharedStream<T> {
  private latest: { value: T } | null = null;
  private error: StoreError | null = null;
  private readonly listeners = new Set<{ next: (v: T) => void; error: OnError }>();
  private unsubscribe: (() => void) | null = null;

  constructor(private readonly source: KotlinStream) {}

  subscribe(next: (value: T) => void, onError: OnError): Unsubscribe {
    const listener = { next, error: onError };
    this.listeners.add(listener);
    if (this.latest) next(this.latest.value);
    else if (this.error) onError(this.error);
    this.unsubscribe ??= this.source(
      (json) => {
        const value = JSON.parse(json) as T;
        this.latest = { value };
        this.error = null;
        for (const l of [...this.listeners]) l.next(value);
      },
      (json) => this.fail(parseError(json)),
    );
    return () => {
      this.listeners.delete(listener);
      // The source stays subscribed: the workspace is read by almost every screen, and
      // re-subscribing would replay a full Room read on each navigation.
    };
  }

  fail(error: StoreError): void {
    this.error = error;
    for (const l of [...this.listeners]) l.error(error);
  }

  current(): T | null {
    return this.latest?.value ?? null;
  }

  /** The next value (the current one when there is one). */
  first(): Promise<T> {
    const now = this.current();
    if (now !== null) return Promise.resolve(now);
    return new Promise<T>((resolve, reject) => {
      const off = this.subscribe(
        (v) => {
          queueMicrotask(() => off());
          resolve(v);
        },
        (e) => {
          queueMicrotask(() => off());
          reject(Object.assign(new Error(e.kind), { storeError: e }));
        },
      );
    });
  }
}

export class KotlinGistiStore implements GistiStore {
  private readonly kotlin: GistiWebStore;
  private readonly worker: Worker;
  private readonly strings: WebStringsPort;
  private readonly workspace: SharedStream<Workspace>;
  private readonly session: SharedStream<SessionDto>;
  private readonly now: () => EpochMs;
  /** Resolves when boot (registration, Remote Config, Inbox) is done; never rejects. */
  readonly ready: Promise<Result>;

  constructor(options: { now?: () => EpochMs } = {}) {
    this.now = options.now ?? Date.now;
    const app = createFirebaseApp();
    // Literal form so Vite detects and bundles the worker (dev + build). The worker file
    // inherited from the former Compose/wasm web app: same WebWorkerSQLiteDriver protocol, same
    // opfs-sahpool VFS, same OPFS database its users already have.
    this.worker = new Worker(new URL('../../../../sqlite-wasm-worker/worker.js', import.meta.url), { type: 'module' });
    // The SAH pool is exclusive per origin: release it as the page goes away so the next load (or
    // another tab) can open the database.
    addEventListener('pagehide', () => this.worker.terminate(), { once: true });

    this.strings = new WebStringsPort();
    this.kotlin = new GistiWebStore(
      this.worker,
      new FirebaseAuthPort(app),
      new FirebaseFirestorePort(app),
      new FirebaseRemoteConfigPort(app),
      new FirebaseAmplitudeAnalyticsPort(app, import.meta.env.VITE_AMPLITUDE_KEY),
      this.strings,
      new StaticTemplatesPort(),
    );
    this.workspace = new SharedStream((n, e) => this.kotlin.subscribeWorkspace(n, e));
    this.session = new SharedStream((n, e) => this.kotlin.subscribeSession(n, e));

    this.ready = this.boot();
  }

  private async boot(): Promise<Result> {
    try {
      // The first texts Kotlin writes (the Inbox name) must already be in the UI language — resolved
      // the way LocaleProvider will resolve it, which renders only after the store exists.
      const locale = resolveLocale(parseLocalePref(readPref(STORAGE_KEYS.locale)), navigator.languages ?? [navigator.language]);
      if (locale !== 'en') await this.strings.use(locale);
      const result = JSON.parse(await this.kotlin.start()) as Result;
      if (!result.ok) {
        console.error('[KotlinGistiStore] boot failed', result);
        this.workspace.fail(result.reason === 'error' ? result.error : { kind: 'unknown' });
      }
      return result;
    } catch (error) {
      console.error('[KotlinGistiStore] boot threw', error);
      const storeError = toStoreError(error);
      this.workspace.fail(storeError);
      return failure(storeError);
    }
  }

  // ── plumbing ───────────────────────────────────────────────────────────────────────────────

  private stream<T>(source: KotlinStream, onValue: (value: T) => void, onError: OnError): Unsubscribe {
    return source(
      (json) => onValue(JSON.parse(json) as T),
      (json) => onError(parseError(json)),
    );
  }

  /** A projection of the workspace; a projection error (entity gone) goes to `onError`. */
  private view<T>(project: (ws: Workspace) => T | null, onValue: (value: T) => void, onError: OnError): Unsubscribe {
    return this.workspace.subscribe((ws) => {
      let value: T | null;
      try {
        value = project(ws);
      } catch (error) {
        onError(toStoreError(error));
        return;
      }
      if (value !== null) onValue(value);
    }, onError);
  }

  private async call<T>(promise: Promise<string>): Promise<T> {
    try {
      return JSON.parse(await promise) as T;
    } catch (error) {
      console.error('[KotlinGistiStore] command failed', error);
      return failure(toStoreError(error)) as T;
    }
  }

  // ── session, plan, limits ──────────────────────────────────────────────────────────────────

  subscribeSession(onValue: (session: SessionDto) => void, onError: OnError): Unsubscribe {
    return this.session.subscribe(onValue, onError);
  }

  subscribeLimits(onValue: (limits: LimitsDto) => void, onError: OnError): Unsubscribe {
    return this.stream((n, e) => this.kotlin.subscribeLimits(n, e), onValue, onError);
  }

  subscribeUsage(onValue: (usage: UsageDto) => void, onError: OnError): Unsubscribe {
    return this.view(usageView, onValue, onError);
  }

  signInWithGoogle(): Promise<Result<undefined, SignInFailure>> {
    return this.call(this.kotlin.signInWithGoogle());
  }

  takeRedirectSignInResult(): Promise<Result<undefined, SignInFailure> | null> {
    return this.call(this.kotlin.takeRedirectSignInResult());
  }

  signOut(): Promise<Result> {
    return this.call(this.kotlin.signOut());
  }

  refreshPlan(): Promise<Result> {
    return this.call(this.kotlin.refreshPlan());
  }

  subscribeTelegramLink(onValue: (link: TelegramLinkDto) => void, onError: OnError): Unsubscribe {
    return this.stream((n, e) => this.kotlin.subscribeTelegramLink(n, e), onValue, onError);
  }

  createTelegramLinkToken(purpose: TelegramLinkPurpose): Promise<Result<TelegramLinkTokenDto, TelegramFailure>> {
    return this.call(this.kotlin.createTelegramLinkToken(purpose));
  }

  claimTelegramLink(token: string): Promise<Result<TelegramLinkDto, TelegramFailure>> {
    return this.call(this.kotlin.claimTelegramLink(token));
  }

  /** Browser connectivity; Firestore queues writes itself and exposes no pending count. */
  subscribeConnectivity(onValue: (state: ConnectivityDto) => void, _onError: OnError): Unsubscribe {
    const emit = () => onValue({ online: navigator.onLine, pendingWrites: 0 });
    emit();
    addEventListener('online', emit);
    addEventListener('offline', emit);
    return () => {
      removeEventListener('online', emit);
      removeEventListener('offline', emit);
    };
  }

  // ── projects and fills ─────────────────────────────────────────────────────────────────────

  subscribeChecklists(onValue: (lists: ChecklistSummaryDto[]) => void, onError: OnError): Unsubscribe {
    return this.view(checklistsView, onValue, onError);
  }

  subscribeProject(
    checklistId: ChecklistId,
    fillId: FillId | null,
    onValue: (view: ProjectViewDto) => void,
    onError: OnError,
  ): Unsubscribe {
    return this.view((ws) => projectView(ws, checklistId, fillId), onValue, onError);
  }

  createChecklist(name: string): Promise<Result<ChecklistId, LimitReason>> {
    return this.call(this.kotlin.createChecklist(name));
  }

  renameChecklist(checklistId: ChecklistId, name: string): Promise<Result> {
    return this.call(this.kotlin.renameChecklist(checklistId, name));
  }

  setSeparateCompleted(checklistId: ChecklistId, value: boolean): Promise<Result> {
    return this.call(this.kotlin.setSeparateCompleted(checklistId, value));
  }

  deleteChecklist(checklistId: ChecklistId): Promise<Result<UndoToken>> {
    return this.call(this.kotlin.deleteChecklist(checklistId));
  }

  createFill(checklistId: ChecklistId, name: string): Promise<Result<FillId, LimitReason>> {
    return this.call(this.kotlin.createFill(checklistId, name));
  }

  // ── task views ─────────────────────────────────────────────────────────────────────────────

  subscribeInbox(onValue: (view: InboxViewDto) => void, onError: OnError): Unsubscribe {
    return this.view((ws) => inboxView(ws, this.now()), onValue, onError);
  }

  subscribeToday(onValue: (view: TodayViewDto) => void, onError: OnError): Unsubscribe {
    return this.view((ws) => todayView(ws, this.now()), onValue, onError);
  }

  subscribeCalendar(
    range: { from: EpochMs; to: EpochMs },
    onValue: (entries: CalendarEntryDto[]) => void,
    onError: OnError,
  ): Unsubscribe {
    return this.view((ws) => calendarView(ws, range), onValue, onError);
  }

  async searchTasks(query: string, limit: number): Promise<Result<TaskDto[]>> {
    try {
      return { ok: true, value: searchTasks(await this.workspace.first(), query, limit) };
    } catch (error) {
      return failure((error as { storeError?: StoreError }).storeError ?? toStoreError(error));
    }
  }

  subscribeTask(ref: TaskRef, onValue: (task: TaskDto) => void, onError: OnError): Unsubscribe {
    return this.view((ws) => taskView(ws, ref), onValue, onError);
  }

  // ── task commands ──────────────────────────────────────────────────────────────────────────

  addTask(task: NewTask): Promise<Result<ItemId, LimitReason>> {
    return this.call(this.kotlin.addTask(JSON.stringify(task)));
  }

  setTaskChecked(ref: TaskRef, checked: boolean): Promise<Result<UndoToken>> {
    return this.call(this.kotlin.setTaskChecked(JSON.stringify(ref), checked));
  }

  updateTask(ref: TaskRef, patch: TaskPatch): Promise<Result<undefined, LimitReason>> {
    return this.call(this.kotlin.updateTask(JSON.stringify(ref), JSON.stringify(patch)));
  }

  moveTask(ref: TaskRef, toChecklistId: ChecklistId): Promise<Result<TaskRef>> {
    return this.call(this.kotlin.moveTask(JSON.stringify(ref), toChecklistId));
  }

  setTaskFolder(ref: TaskRef, folderId: ItemId | null): Promise<Result> {
    return this.call(this.kotlin.setTaskFolder(JSON.stringify(ref), folderId));
  }

  deleteTask(ref: TaskRef): Promise<Result<UndoToken>> {
    return this.call(this.kotlin.deleteTask(JSON.stringify(ref)));
  }

  /**
   * Not on the web yet: the js data layer has no attachment storage (AttachmentStorage is a stub —
   * no OPFS copy, no Storage upload). The UI shows the `unsupported_file` copy.
   */
  async addAttachment(
    _ref: TaskRef,
    _file: File,
  ): Promise<Result<AttachmentDto, LimitReason | { ok: false; reason: 'unsupported_file' }>> {
    return { ok: false, reason: 'unsupported_file' };
  }

  removeAttachment(ref: TaskRef, attachmentId: string): Promise<Result> {
    return this.call(this.kotlin.removeAttachment(JSON.stringify(ref), attachmentId));
  }

  undo(token: UndoToken): Promise<Result> {
    return this.call(this.kotlin.undo(token.id));
  }

  // ── templates and Create with AI ───────────────────────────────────────────────────────────

  getTemplates(): Promise<Result<{ categories: TemplateCategoryDto[]; templates: TemplateDto[] }>> {
    return this.call(this.kotlin.getTemplates());
  }

  useTemplate(templateId: string): Promise<Result<ChecklistId, LimitReason | { ok: false; reason: 'template_not_found' }>> {
    return this.call(this.kotlin.useTemplate(templateId));
  }

  openGalleryTemplate(
    slug: string,
    utm: Readonly<Partial<Record<string, string>>>,
  ): Promise<Result<ChecklistId, LimitReason | { ok: false; reason: 'template_not_found' }>> {
    // The link is a cold load: the user and the plan are known only after boot.
    return this.call(this.ready.then(() => this.kotlin.openGalleryTemplate(slug, JSON.stringify(utm))));
  }

  async createWithAi(
    input: CreateInput,
    destination: CreateDestination,
    onProgress: (step: CreateProgress) => void,
    signal: AbortSignal,
  ): Promise<Result<ChecklistId, CreateFailure>> {
    if (signal.aborted) return failure({ kind: 'unknown', detail: 'aborted' });
    onProgress('uploading');
    let text: string | null = null;
    let upload: WebUpload | null = null;
    switch (input.source) {
      case 'text':
        text = input.text;
        break;
      case 'link':
        // `focus` has no field in the analyze request yet (AnalyzeRepository takes the URL only).
        text = input.url;
        break;
      case 'photo': {
        // The analyze request carries one image; the dialog's first pick is sent.
        const first = input.files[0];
        if (!first) return { ok: false, reason: 'unsupported_file' };
        upload = await uploadOf(first, 'photo');
        break;
      }
      case 'pdf':
      case 'file':
        upload = await uploadOf(input.file, input.source === 'pdf' ? 'document.pdf' : 'file.txt');
        break;
      case 'voice':
        upload = await uploadOf(input.audio, 'recording.webm');
        break;
    }
    if (signal.aborted) return failure({ kind: 'unknown', detail: 'aborted' });
    const onAbort = () => this.kotlin.cancelCreateWithAi();
    signal.addEventListener('abort', onAbort, { once: true });
    try {
      const result = await this.call<Result<ChecklistId, CreateFailure>>(
        this.kotlin.createWithAi(input.source, text, upload, destination.kind, (step) => onProgress(step as CreateProgress)),
      );
      return signal.aborted ? failure({ kind: 'unknown', detail: 'aborted' }) : result;
    } finally {
      signal.removeEventListener('abort', onAbort);
    }
  }

  // ── AI chat ────────────────────────────────────────────────────────────────────────────────

  subscribeChat(onValue: (thread: ChatThreadDto) => void, onError: OnError): Unsubscribe {
    return this.stream((n, e) => this.kotlin.subscribeChat(n, e), onValue, onError);
  }

  async sendChatMessage(
    text: string,
    attachments: File[],
    context?: ChatContext | null,
  ): Promise<Result<ChatSendOutcome, ChatFailure | ChatSendRefusal>> {
    const uploads = await Promise.all(attachments.map((file) => uploadOf(file, 'attachment')));
    return this.call(this.kotlin.sendChatMessage(text, uploads, context ? JSON.stringify(context) : null));
  }

  chooseChatOption(messageId: string, optionId: string): Promise<Result<undefined, ChatFailure>> {
    return this.call(this.kotlin.chooseChatOption(messageId, optionId));
  }

  editChatChoice(text: string): Promise<Result> {
    return this.call(this.kotlin.editChatChoice(text));
  }

  confirmChatChoiceEdit(): Promise<Result<undefined, { ok: false; reason: 'blank' }>> {
    return this.call(this.kotlin.confirmChatChoiceEdit());
  }

  setRememberChoice(value: boolean): Promise<Result> {
    return this.call(this.kotlin.setRememberChoice(value));
  }

  cancelChat(): Promise<boolean> {
    return this.kotlin.cancelChat().catch((error: unknown) => {
      console.error('[KotlinGistiStore] cancelChat failed', error);
      return false;
    });
  }

  rateChatMessage(messageId: string, rating: 'up' | 'down'): Promise<Result> {
    return this.call(this.kotlin.rateChatMessage(messageId, rating));
  }

  clearChat(): Promise<Result> {
    return this.call(this.kotlin.clearChat());
  }

  // ── updates and settings ───────────────────────────────────────────────────────────────────

  subscribeUpdates(onValue: (groups: UpdateGroupDto[]) => void, onError: OnError): Unsubscribe {
    return this.stream((n, e) => this.kotlin.subscribeUpdates(n, e), onValue, onError);
  }

  markUpdatesSeen(): Promise<Result> {
    return this.call(this.kotlin.markUpdatesSeen());
  }

  subscribeSettings(onValue: (settings: SettingsDto) => void, onError: OnError): Unsubscribe {
    return this.stream((n, e) => this.kotlin.subscribeSettings(n, e), onValue, onError);
  }

  updateSettings(patch: Partial<SettingsDto>): Promise<Result> {
    return this.call(this.kotlin.updateSettings(JSON.stringify(patch)));
  }

  // ── analytics ──────────────────────────────────────────────────────────────────────────────

  screenView(name: string): void {
    this.kotlin.screenView(name);
  }

  upgradeShown(source: string): void {
    this.kotlin.upgradeShown(source);
  }

  upgradeClosed(): void {
    this.kotlin.upgradeClosed();
  }

  upgradePlayClicked(): void {
    this.kotlin.upgradePlayClicked();
  }

  chatOpened(): void {
    this.kotlin.chatOpened();
  }
}
