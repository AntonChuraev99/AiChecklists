// The ONE interface the web UI talks to (ADR 2026-11-18 §4–§5).
//
// Rules of the contract:
//  - Plain DTOs: arrays, `number` epoch milliseconds, `null` for absent — no Kotlin `Long`,
//    collections or classes cross this line. Checklist / fill ids are Room `Long` row ids, safe as
//    `number` (< 2^53); item ids are strings, as in Kotlin.
//  - Commands return `Promise<Result<…>>`. A failure is a typed union the UI maps to a message from
//    the generated i18n — never a display string. A rejected Promise means a bug, not a user error.
//  - Streams are `subscribeX(onValue, onError) → unsubscribe`. Every stream emits its current value
//    first, and an upstream failure MUST reach `onError` (spike 3.0: a flow error that only logs
//    leaves the screen on a spinner forever).
//  - Field names mirror the Kotlin domain models; each member names the Kotlin class expected to
//    back it in step 3.3-K (`backed by:`). Where the backing rule still lives in a ViewModel, the
//    note says so — 3.3-K extracts it into a shared use case first (ADR §3).

// ─── Shared primitives ────────────────────────────────────────────────────────────────────────

export type EpochMs = number;
export type ChecklistId = number;
export type FillId = number;
export type ItemId = string;
export type Unsubscribe = () => void;

/** Why a stream or command could not complete. `detail` is for logs only, never shown. */
export type StoreError =
  | { kind: 'offline' }
  | { kind: 'storage_unavailable'; detail?: string } // OPFS / SQLite worker failed to open
  | { kind: 'auth_expired' }
  | { kind: 'not_found' }
  | { kind: 'unknown'; detail?: string };

export type OnError = (error: StoreError) => void;

/** Free-plan ceilings a command can hit. Mirrors the Remote Config limit keys. */
export type LimitReason =
  | { ok: false; reason: 'free_checklist_limit'; limit: number }
  | { ok: false; reason: 'free_fill_limit'; limit: number }
  | { ok: false; reason: 'free_reminder_limit'; limit: number }
  | { ok: false; reason: 'free_weekly_limit'; limit: number }
  | { ok: false; reason: 'free_attachment_limit'; limit: number }
  | { ok: false; reason: 'item_limit'; limit: number };

export type Failure = { ok: false; reason: 'error'; error: StoreError };

export type Ok<T = undefined> = T extends undefined ? { ok: true } : { ok: true; value: T };

export type Result<T = undefined, F extends { ok: false } = never> = Ok<T> | F | Failure;

// ─── Session, plan, limits ────────────────────────────────────────────────────────────────────

/** backed by: UserData (feature/user) + AuthProvider; premium = revenueCat || firestore */
export interface SessionDto {
  userId: string;
  kind: 'anonymous' | 'google';
  googleEmail: string | null;
  googleDisplayName: string | null;
  googlePhotoUrl: string | null;
  isPremium: boolean;
  /** Lifetime AI credit wallet (Firestore `remote_config/current`); 0 on the web until sign-in. */
  aiCredits: number;
  isOnboardingPassed: boolean;
}

/** backed by: RemoteConfigKeys / RemoteConfigDefaults (core/remoteconfig) — never local constants */
export interface LimitsDto {
  maxChecklistsFree: number;
  maxFillsPerChecklistFree: number;
  maxRemindersFree: number;
  maxWeeklyChecklistsFree: number;
  maxAttachmentsPerItemFree: number;
  maxItemsPerChecklist: number;
  aiDailyLimitFree: number;
  /** Credits charged per action (Create with AI, chat classify, chat agent turn). */
  creditCost: { createFromSource: number; chatClassify: number; chatAgentTurn: number };
  // The three below come from the credits config (`get_credits_info` / Firestore
  // `remote_config/current`, backed by UserCreditsSync), null until it has loaded — the UI then
  // shows "Limited" / "Refilled daily" and never a made-up number.
  /** Lifetime credits a new Free account starts with (`initial_credits`). */
  freeStartCredits: number | null;
  /** Premium daily refill target (`premium_daily_credits_cap`). */
  premiumDailyCreditsCap: number | null;
  /** Telegram Stars price of 30 days of Premium (`telegram_premium_price_stars`). */
  telegramPremiumPriceStars: number | null;
}

/** What the plan card and limit notices count against LimitsDto. */
export interface UsageDto {
  checklistCount: number;
  activeReminderCount: number;
  weeklyChecklistCount: number;
}

/**
 * backed by: SignInFailureReason (feature/paywall SessionCoordinator) + the browser popup outcome.
 * `link_failed`: Google sign-in worked but the anonymous data could not be moved to the account
 * (SessionCoordinatorImpl maps that to UNAVAILABLE; the web names it so the copy can say so).
 */
export type SignInFailure =
  | { ok: false; reason: 'cancelled' }
  | { ok: false; reason: 'popup_blocked' }
  | { ok: false; reason: 'network' }
  | { ok: false; reason: 'unavailable' }
  | { ok: false; reason: 'link_failed' };

/**
 * Where the Upgrade dialog was opened from (`?upgrade=<source>`, DESIGN_SPEC §6.6.1). Drives the
 * context line and analytics. `direct` = a typed `/upgrade` URL; `calendar` = the Calendar upsell
 * (Calendar is a Premium feature; not in the §6.6.1 table, no context line).
 */
export const UPGRADE_SOURCES = [
  'plan_card',
  'limit_checklists',
  'limit_fills',
  'limit_reminders',
  'limit_weekly',
  'limit_attachments',
  'insufficient_credits',
  /** The same refusal inside Create with AI. */
  'create_credits',
  'settings',
  'calendar',
  'update_feed',
  'direct',
] as const;
export type UpgradeSource = (typeof UPGRADE_SOURCES)[number];

// ─── Telegram link (Upgrade → Telegram Stars route) ──────────────────────────────────────────

/** backed by: TelegramLinkStatus (feature/user TelegramAccountApiService `status`) */
export interface TelegramLinkDto {
  linked: boolean;
  /** Telegram @username without the `@`; null when not linked or the user has none. */
  username: string | null;
}

/** Why a token is asked for. `premium` lets the bot open the /premium offer after the link (§6.6.6 Q1). */
export type TelegramLinkPurpose = 'link' | 'premium';

/** backed by: TelegramLinkToken (`create_token`). `deepLink` = `https://t.me/<bot>?start=<token>`. */
export interface TelegramLinkTokenDto {
  token: string;
  deepLink: string;
  expiresInSec: number;
}

/** backed by: TelegramAccountError (typed, never text) */
export type TelegramFailure =
  | { ok: false; reason: 'sign_in_required' }
  /** 409 `no_account`: the Google link of this session failed server-side. */
  | { ok: false; reason: 'no_account' }
  | { ok: false; reason: 'token_expired' }
  | { ok: false; reason: 'token_unknown' };

// ─── Reminders ────────────────────────────────────────────────────────────────────────────────

/** backed by: RepeatType */
export type RepeatType = 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY';

/** backed by: RepeatEndCondition (sealed → tagged union) */
export type RepeatEndCondition =
  | { kind: 'never' }
  | { kind: 'until_date'; dateMillis: EpochMs }
  | { kind: 'after_count'; maxCount: number };

/** backed by: ReminderRepeatRule */
export interface ReminderRepeatRuleDto {
  type: RepeatType;
  interval: number;
  /** ISO weekday numbers (1 = Monday … 7 = Sunday), null = not a weekday rule. */
  weekDays: number[] | null;
  endCondition: RepeatEndCondition;
  resetChecks: boolean;
}

// ─── Projects (checklists), items, fills ──────────────────────────────────────────────────────

/** backed by: ChecklistViewMode */
export type ChecklistViewMode = 'Standard' | 'Weekly';

/** One row of the sidebar / Projects grid. backed by: Checklist (+ default-fill counts) */
export interface ChecklistSummaryDto {
  id: ChecklistId;
  name: string;
  isInbox: boolean;
  position: number;
  viewMode: ChecklistViewMode;
  foldersEnabled: boolean;
  separateCompleted: boolean;
  autoDeleteCompleted: boolean;
  reminderAt: EpochMs | null;
  repeatRule: ReminderRepeatRuleDto | null;
  repeatNextAt: EpochMs | null;
  updatedAt: EpochMs;
  /** Open (unchecked) leaf tasks in the default fill — the sidebar count. */
  openCount: number;
  totalCount: number;
  /** Avatar palette index 0..5, same mapping as GistiColors.paletteIndex(id, 6). */
  paletteIndex: number;
}

/** backed by: Attachment */
export interface AttachmentDto {
  id: string;
  fileName: string;
  mimeType: string | null;
  sizeBytes: number;
  createdAt: EpochMs;
  width: number | null;
  height: number | null;
  /** A URL the browser can render (blob:/https:), resolved by the facade from path / storagePath. */
  previewUrl: string | null;
  isImage: boolean;
}

/**
 * One task as every list surface renders it (Inbox, Today, Calendar, project, details panel).
 * backed by: ChecklistFillItem, joined with its template ChecklistItem for the folder link.
 */
export interface TaskDto {
  id: ItemId;
  checklistId: ChecklistId;
  checklistName: string;
  fillId: FillId;
  text: string;
  checked: boolean;
  note: string | null;
  /** 0 = normal, 1 = starred (ChecklistFillItem.priority). */
  priority: number;
  weekday: number | null;
  reminderAt: EpochMs | null;
  repeatRule: ReminderRepeatRuleDto | null;
  repeatNextAt: EpochMs | null;
  attachments: AttachmentDto[];
  templateItemId: string | null;
  /** Folder (template item of type FOLDER) this task sits in, null = top level. */
  folderId: ItemId | null;
}

/** backed by: ChecklistItem with type = FOLDER + FolderProgress */
export interface FolderDto {
  id: ItemId;
  text: string;
  checked: number;
  total: number;
}

/** backed by: ChecklistFill (without items) */
export interface FillSummaryDto {
  id: FillId;
  checklistId: ChecklistId;
  name: string;
  isDefault: boolean;
  createdAt: EpochMs;
  checkedCount: number;
  totalCount: number;
}

/** Everything the project view needs for one fill. backed by: Checklist + ChecklistFill + ChecklistTree */
export interface ProjectViewDto {
  checklist: ChecklistSummaryDto;
  fill: FillSummaryDto;
  fills: FillSummaryDto[];
  folders: FolderDto[];
  /** Leaf tasks in display order; group by `folderId`, split by `checked` when separateCompleted. */
  tasks: TaskDto[];
}

/** backed by: InboxSectionKind (feature/home InboxSections.kt — to extract into :shared) */
export type InboxSectionKind = 'OVERDUE' | 'TODAY' | 'UPCOMING' | 'ANYTIME';

export interface InboxSectionDto {
  kind: InboxSectionKind;
  tasks: TaskDto[];
}

/** backed by: InboxViewModel section split (sectionInboxTasks) over the Inbox checklist's default fill */
export interface InboxViewDto {
  inboxChecklistId: ChecklistId;
  /** Always the four kinds in render order; empty sections included so counts can show 0. */
  sections: InboxSectionDto[];
  openCount: number;
  /**
   * Every task of the Inbox's default fill, checked ones included, in the stored (manual) order.
   * The Display options (sort, group by date, show completed) are a client-side projection over
   * this list — InboxViewModel.applyDisplayOptions + sectionInboxTasks — so `sections` alone cannot
   * serve them: it drops checked tasks and the manual order.
   */
  tasks: TaskDto[];
}

/** backed by: TodayReminderInfo / today use case — tasks due today across all lists, overdue first */
export interface TodayViewDto {
  overdue: TaskDto[];
  today: TaskDto[];
}

/** backed by: ItemReminderInfo + ChecklistRepeatInfo — reminders expanded into a date range */
export interface CalendarEntryDto {
  task: TaskDto;
  at: EpochMs;
  isRecurringOccurrence: boolean;
}

/** Fields the details panel edits (v1 ItemDetailsSheet, field for field). */
export type TaskPatch = Partial<{
  text: string;
  note: string | null;
  priority: number;
  reminderAt: EpochMs | null;
  repeatRule: ReminderRepeatRuleDto | null;
}>;

export interface TaskRef {
  checklistId: ChecklistId;
  fillId: FillId;
  itemId: ItemId;
}

export interface NewTask {
  checklistId: ChecklistId;
  fillId: FillId | null; // null = default fill
  text: string;
  folderId?: ItemId | null;
  reminderAt?: EpochMs | null;
}

/** Opaque token that reverses one mutation (Undo toast). */
export interface UndoToken {
  id: string;
}

// ─── Templates and Create with AI ─────────────────────────────────────────────────────────────

/** backed by: ChecklistTemplate (bundled Compose Resource, TemplatesRepositoryImpl) */
export interface TemplateDto {
  id: string; // slug, also the gallery deep-link slug
  name: string;
  description: string;
  icon: string;
  category: string;
  items: string[];
}

/** backed by: TemplateCategory */
export interface TemplateCategoryDto {
  id: string;
  name: string;
  templateIds: string[];
}

/** backed by: InputDataType / AnalyzeInputData (the six Create with AI sources) */
export type CreateSource = 'photo' | 'pdf' | 'file' | 'link' | 'text' | 'voice';
export const CREATE_SOURCES: readonly CreateSource[] = ['photo', 'pdf', 'file', 'link', 'text', 'voice'];

export type CreateInput =
  | { source: 'photo'; files: File[] }
  | { source: 'pdf'; file: File }
  | { source: 'file'; file: File }
  | { source: 'link'; url: string; focus: string | null }
  | { source: 'text'; text: string }
  | { source: 'voice'; audio: Blob };

export type CreateDestination = { kind: 'new_checklist' } | { kind: 'inbox' };

/** backed by: AiFailureReason + AiAnalyzeError */
export type CreateFailure =
  | { ok: false; reason: 'insufficient_credits'; required: number; available: number }
  | { ok: false; reason: 'sign_in_required' }
  | { ok: false; reason: 'invalid_url' }
  | { ok: false; reason: 'unsupported_file' }
  | { ok: false; reason: 'file_too_large'; maxBytes: number }
  | { ok: false; reason: 'nothing_found' }
  | { ok: false; reason: 'ai_unavailable' }
  | LimitReason;

/** Progress of a running Create with AI request — the `aria-live` status line. */
export type CreateProgress = 'uploading' | 'reading' | 'building';

// ─── AI chat ──────────────────────────────────────────────────────────────────────────────────

/** backed by: ChatRole */
export type ChatRole = 'USER' | 'ASSISTANT';

/** backed by: ChoiceRole */
export type ChoiceRole = 'Primary' | 'Default' | 'Destructive' | 'Escape' | 'Add';
/** backed by: ChoiceKind */
export type ChoiceKind = 'CreateChecklist' | 'AddItems' | 'Reminder' | 'Batch' | 'PickList' | 'Move' | 'Delete';
/** backed by: RowKind */
export type RowKind = 'Item' | 'Destination' | 'Time' | 'File' | 'Name' | 'Preview' | 'Count' | 'DateRange' | 'Overflow';
/** backed by: RowEmphasis */
export type RowEmphasis = 'Primary' | 'Detail' | 'Accent' | 'Danger';

/**
 * backed by: ChoiceObjectRow. The Kotlin row carries a localized `value`; for the web the facade
 * must hand over the typed parts (ADR §8: typed results, not strings) — `value` stays for entity
 * names (list / item / file names are user data, not UI copy).
 */
export interface ChoiceObjectRowDto {
  kind: RowKind;
  emphasis: RowEmphasis;
  value: string;
  /** Machine values for kinds that the UI formats itself (Time / DateRange / Count / Overflow). */
  at?: EpochMs;
  until?: EpochMs;
  count?: number;
}

/** backed by: ChoiceOption (the action stays on the Kotlin side, addressed by id) */
export interface ChoiceOptionDto {
  id: string;
  label: string;
  meta: string | null;
  role: ChoiceRole;
  /** Destination checklist the option stands for (avatar colour), null otherwise. */
  seedId: ChecklistId | null;
}

/**
 * backed by: AgentPlanItem — one numbered step of an agent batch plan. `text` is the localized
 * description; `preview` the same action as typed rows (empty when the call could not be mapped).
 */
export interface ChatBatchItemDto {
  text: string;
  isDestructive: boolean;
  preview: ChoiceObjectRowDto[];
}

/**
 * backed by: PendingChoice (ChatChoice + the interaction state the session controller owns). Only
 * the pending choice of the latest assistant turn carries the interaction fields.
 */
export interface ChatChoiceDto {
  prompt: string;
  kind: ChoiceKind | null;
  objectRows: ChoiceObjectRowDto[];
  options: ChoiceOptionDto[];
  escape: ChoiceOptionDto | null;
  /** Localized label of the executing chip ("Creating…"); absent → the generic "Working…". */
  executingLabel?: string;
  /** Present while the inline edit field is open (it replaces the chips); absent = chips. */
  editText?: string;
  /** True only on the which-list picker for an ADD — the one pick that becomes a routing default. */
  showMemoryToggle: boolean;
  /** The "Remember my choice" checkbox. Starts false, never pre-checked. */
  rememberChoice: boolean;
  /** Agent batch plan: the numbered steps shown inside the prompt bubble. */
  batchItems?: ChatBatchItemDto[];
}

/** backed by: ChatAttachment */
export interface ChatAttachmentDto {
  id: string;
  fileName: string;
  mimeType: string | null;
  previewUrl: string | null;
}

/** backed by: ChatMessage (+ the pending ChatChoice of the latest assistant turn) */
export interface ChatMessageDto {
  id: string;
  role: ChatRole;
  content: string;
  timestamp: EpochMs;
  costCredits: number;
  linkedChecklistId: ChecklistId | null;
  attachments: ChatAttachmentDto[];
  choice: ChatChoiceDto | null;
  /** In-bubble recoveries (DESIGN_SPEC §7): retry text, or the "Become Pro" CTA with its allowance. */
  retryText: string | null;
  paywallCtaCredits: number | null;
  feedback: 'up' | 'down' | null;
}

/**
 * backed by: OutOfCreditsBannerState — the banner pinned above the composer, derived by the session
 * controller (empty wallet or the refusal latch of the last 402). It never blocks Send: the server
 * is the gate. `cap` = what Pro refills to a day (`premium_daily_credits_cap`), null = config not
 * loaded. `lowBalance` = refused while some credits remain ("Not enough AI credits").
 */
export type OutOfCreditsDto =
  | { kind: 'Guest' }
  | { kind: 'Free'; cap: number | null; lowBalance: boolean }
  | { kind: 'Premium'; lowBalance: boolean };

/** backed by: ChatSessionState */
export interface ChatThreadDto {
  messages: ChatMessageDto[];
  /** A turn is classifying / dispatching — the typing bubble; a new turn is refused meanwhile. */
  isProcessing: boolean;
  /** Option currently executing (the chip that spins, siblings dim to 38%). */
  executingOptionId: string | null;
  outOfCredits: OutOfCreditsDto | null;
}

/** backed by: ChatSessionController.SendResult (Sent / SentAttachmentsOnly). */
export type ChatSendOutcome = 'sent' | 'sent_attachments_only';

/**
 * backed by: SendResult.Blank / Refused. `blank`: nothing to send — the UI shows a hint, never a
 * silent no-op. `refused`: the turn was not taken (a turn is already running, or the
 * out-of-credits latch) — the composer keeps the text and says "Not sent.".
 */
export type ChatSendRefusal = { ok: false; reason: 'blank' } | { ok: false; reason: 'refused' };

/** backed by: ChatViewModel send pipeline (emitInsufficientCredits) — to extract into :shared */
export type ChatFailure =
  /** Not sent (the turn is not added to the thread). `premiumDailyCredits` null = config not loaded. */
  | { ok: false; reason: 'insufficient_credits'; premiumDailyCredits: number | null }
  | { ok: false; reason: 'sign_in_required' }
  | { ok: false; reason: 'cancelled' }
  /** The AI service answered with an error / did not answer (chat_error_service). */
  | { ok: false; reason: 'ai_unavailable' }
  | { ok: false; reason: 'timeout' }
  | { ok: false; reason: 'message_too_long' };

/**
 * What a turn is about, when the user started from a task ("Ask Gisti about this task", §6.8). The
 * facade hands it to the agent as context; the visible message stays the user's own words.
 */
export type ChatContext = { kind: 'task'; ref: TaskRef; text: string };

// ─── Updates, settings ────────────────────────────────────────────────────────────────────────

/** backed by: UpdatePost + UpdatePostAction (bundled UpdateFeedContent.kt) */
export interface UpdatePostDto {
  id: string;
  version: string;
  title: string;
  description: string;
  publishedAtMillis: EpochMs;
  iconName: string | null;
  actions: { label: string; deepLink: string }[];
}

/** backed by: VersionReleaseGroup */
export interface UpdateGroupDto {
  version: string;
  posts: UpdatePostDto[];
  unread: boolean;
}

/** backed by: AppThemeMode (ThemeRepository) */
export type ThemeMode = 'System' | 'Light' | 'Dark';
/** backed by: LanguageRepository */
export type LanguagePref = 'system' | 'en' | 'ru' | 'hi';

/** backed by: ThemeRepository + LanguageRepository + InboxDisplayPrefsRepository */
export interface SettingsDto {
  theme: ThemeMode;
  language: LanguagePref;
  /** WCAG 2.1.4: single-key shortcuts can be turned off (web-only preference). */
  keyboardShortcuts: boolean;
  inboxDisplay: { sort: 'MANUAL' | 'NAME' | 'PRIORITY'; showCompleted: boolean; groupByDate: boolean };
}

/** Network / sync state for the offline banner. backed by: SyncRepository.SyncState */
export interface ConnectivityDto {
  online: boolean;
  pendingWrites: number;
}

// ─── The store ────────────────────────────────────────────────────────────────────────────────

export interface GistiStore {
  // Session and plan
  /** Current session; emits on sign-in / sign-out / premium or credit change. backed by: UserDataRepository + AuthProvider */
  subscribeSession(onValue: (session: SessionDto) => void, onError: OnError): Unsubscribe;
  /** Free-plan limits and credit costs. backed by: RemoteConfigProvider (RemoteConfigKeys) */
  subscribeLimits(onValue: (limits: LimitsDto) => void, onError: OnError): Unsubscribe;
  /** Counts the plan card and limit notices compare against. backed by: ChecklistRepository counts */
  subscribeUsage(onValue: (usage: UsageDto) => void, onError: OnError): Unsubscribe;
  /** Google sign-in, then link the anonymous data. backed by: AuthProvider + UserDataRepository.linkGoogleAccount */
  signInWithGoogle(): Promise<Result<undefined, SignInFailure>>;
  /**
   * How a sign-in that left the page (mobile web redirect) ended, for the page it returned to.
   * Resolves after the session restore; the result is handed out ONCE. `null`: nothing to tell (no
   * redirect behind this load, already linked, or taken before).
   */
  takeRedirectSignInResult(): Promise<Result<undefined, SignInFailure> | null>;
  /** backed by: AuthProvider.signOut + session reset */
  signOut(): Promise<Result>;
  /**
   * Re-reads the plan now ("Already paid? → Check again", and on return to the tab). The answer
   * arrives through `subscribeSession` (`isPremium`). backed by: UserDataRepository.syncWithServer
   */
  refreshPlan(): Promise<Result>;
  /** Link state with the Telegram bot; `not linked` for an anonymous session. backed by: TelegramAccountApiService.status */
  subscribeTelegramLink(onValue: (link: TelegramLinkDto) => void, onError: OnError): Unsubscribe;
  /** One-time app→bot token (600 s). backed by: TelegramAccountApiService.createToken */
  createTelegramLinkToken(purpose: TelegramLinkPurpose): Promise<Result<TelegramLinkTokenDto, TelegramFailure>>;
  /** Claims a bot→web token (`?tg_link=<token>` after the bot's sign-in link). backed by: TelegramAccountApiService.claim */
  claimTelegramLink(token: string): Promise<Result<TelegramLinkDto, TelegramFailure>>;
  /** Online / offline + queued writes for the banner. backed by: SyncRepository */
  subscribeConnectivity(onValue: (state: ConnectivityDto) => void, onError: OnError): Unsubscribe;

  // Projects and fills
  /** Sidebar + Projects grid, in `position` order, Inbox first. backed by: ChecklistRepository.getAllChecklists */
  subscribeChecklists(onValue: (lists: ChecklistSummaryDto[]) => void, onError: OnError): Unsubscribe;
  /** One project for one fill (null = default fill). backed by: ChecklistRepository + FillRepository + ChecklistTree */
  subscribeProject(
    checklistId: ChecklistId,
    fillId: FillId | null,
    onValue: (view: ProjectViewDto) => void,
    onError: OnError,
  ): Unsubscribe;
  /** backed by: CreateChecklistUseCase (free_checklist_limit gate) */
  createChecklist(name: string): Promise<Result<ChecklistId, LimitReason>>;
  /** backed by: ChecklistRepository.updateChecklistTemplate */
  renameChecklist(checklistId: ChecklistId, name: string): Promise<Result>;
  /** backed by: ChecklistRepository (separateCompleted is a per-entity preference in Room) */
  setSeparateCompleted(checklistId: ChecklistId, value: boolean): Promise<Result>;
  /** backed by: ChecklistRepository.deleteChecklist (soft delete + sync) */
  deleteChecklist(checklistId: ChecklistId): Promise<Result<UndoToken>>;
  /** "Start a new fill". backed by: CreateFillUseCase (free_fill_limit gate) */
  createFill(checklistId: ChecklistId, name: string): Promise<Result<FillId, LimitReason>>;

  // Task views
  /** Inbox with Overdue / Today / Upcoming / Anytime. backed by: InboxViewModel sectioning (extract to :shared) */
  subscribeInbox(onValue: (view: InboxViewDto) => void, onError: OnError): Unsubscribe;
  /** Today across all lists. backed by: TodayReminderInfo / GetTodayRemindersUseCase */
  subscribeToday(onValue: (view: TodayViewDto) => void, onError: OnError): Unsubscribe;
  /** Reminders between two instants (week or month grid). backed by: ItemReminderInfo + repeat expansion */
  subscribeCalendar(
    range: { from: EpochMs; to: EpochMs },
    onValue: (entries: CalendarEntryDto[]) => void,
    onError: OnError,
  ): Unsubscribe;
  /**
   * ⌘K task search: open and checked tasks whose text contains `query` (case-insensitive), across
   * every list's default fill, best first, at most `limit`. backed by: ToolCallDispatcher find (extract)
   */
  searchTasks(query: string, limit: number): Promise<Result<TaskDto[]>>;
  /** One task for the details panel; `not_found` when deleted elsewhere. backed by: ChecklistFill item lookup */
  subscribeTask(ref: TaskRef, onValue: (task: TaskDto) => void, onError: OnError): Unsubscribe;

  // Task commands (rows + details panel)
  /** backed by: AddItemUseCase — updates fill AND template (checklist-domain rule) */
  addTask(task: NewTask): Promise<Result<ItemId, LimitReason>>;
  /** Checkbox + X shortcut. backed by: FillRepository.updateFill (withChecked) */
  setTaskChecked(ref: TaskRef, checked: boolean): Promise<Result<UndoToken>>;
  /** Details panel edits. backed by: ChecklistFillItem.with* + recurring-reminder limit gate */
  updateTask(ref: TaskRef, patch: TaskPatch): Promise<Result<undefined, LimitReason>>;
  /** "Move to project". backed by: MoveItemUseCase (add-then-remove) */
  moveTask(ref: TaskRef, toChecklistId: ChecklistId): Promise<Result<TaskRef>>;
  /**
   * "Move to…" between the folders of the SAME list (v1 ItemDetailsSheet, folder mode); null = top
   * level. backed by: the detail screen's move-to-folder action (template + fill, checklist-domain rule)
   */
  setTaskFolder(ref: TaskRef, folderId: ItemId | null): Promise<Result>;
  /** "Delete task" with Undo toast. backed by: DeleteItemUseCase */
  deleteTask(ref: TaskRef): Promise<Result<UndoToken>>;
  /** backed by: AttachmentRepository (free_attachment_limit gate; OPFS cache + Storage upload) */
  addAttachment(ref: TaskRef, file: File): Promise<Result<AttachmentDto, LimitReason | { ok: false; reason: 'unsupported_file' }>>;
  /** backed by: AttachmentRepository.remove */
  removeAttachment(ref: TaskRef, attachmentId: string): Promise<Result>;
  /** Reverses the mutation an UndoToken stands for. backed by: UndoHandle */
  undo(token: UndoToken): Promise<Result>;

  // Templates and Create with AI
  /** Bundled catalogue. backed by: TemplatesRepositoryImpl */
  getTemplates(): Promise<Result<{ categories: TemplateCategoryDto[]; templates: TemplateDto[] }>>;
  /** "Use Template" on the preview (the bundled catalogue). backed by: CreateChecklistFromTemplateUseCase */
  useTemplate(templateId: string): Promise<Result<ChecklistId, LimitReason | { ok: false; reason: 'template_not_found' }>>;
  /**
   * One arrival from the SEO gallery link (`?use=1`): the gallery funnel + the list with its item
   * notes from `gallery_templates/{slug}`. Call once per arrival. backed by: handleGalleryDeepLink
   */
  openGalleryTemplate(
    slug: string,
    utm: Readonly<Partial<Record<string, string>>>,
  ): Promise<Result<ChecklistId, LimitReason | { ok: false; reason: 'template_not_found' }>>;
  /** Six-source Create with AI; `onProgress` drives the aria-live status. backed by: AnalyzeRepository + GeminiAiAnalyzer CF */
  createWithAi(
    input: CreateInput,
    destination: CreateDestination,
    onProgress: (step: CreateProgress) => void,
    signal: AbortSignal,
  ): Promise<Result<ChecklistId, CreateFailure>>;

  // AI chat
  /** The conversation + session state. backed by: ChatSessionController.state */
  subscribeChat(onValue: (thread: ChatThreadDto) => void, onError: OnError): Unsubscribe;
  /**
   * Send a turn (Enter). Resolves once the turn is TAKEN, not answered: the reply (or an AI-side
   * error with `retryText`) arrives in the thread, already localized. backed by: ChatSessionController.send
   */
  sendChatMessage(
    text: string,
    attachments: File[],
    context?: ChatContext | null,
  ): Promise<Result<ChatSendOutcome, ChatFailure | ChatSendRefusal>>;
  /** Tap on an in-bubble action chip (incl. the ghost Cancel). backed by: ChatSessionController.selectChoice */
  chooseChatOption(messageId: string, optionId: string): Promise<Result<undefined, ChatFailure>>;
  /** Type into the open inline edit field. backed by: ChatSessionController.editChoiceText */
  editChatChoice(text: string): Promise<Result>;
  /** "Save" in the inline edit: executes the edited action; blank → hint. backed by: confirmChoiceEdit */
  confirmChatChoiceEdit(): Promise<Result<undefined, { ok: false; reason: 'blank' }>>;
  /** "Remember my choice" on the which-list picker. backed by: ChatSessionController.setRememberChoice */
  setRememberChoice(value: boolean): Promise<Result>;
  /**
   * Cancel what the user waits on. true = a plan waiting for consent was dropped; false = a turn is
   * already on the network (credits reserved) and its answer will still arrive.
   * backed by: ChatSessionController.cancel
   */
  cancelChat(): Promise<boolean>;
  /** Thumbs on the latest answer. backed by: ai_chat_feedback analytics */
  rateChatMessage(messageId: string, rating: 'up' | 'down'): Promise<Result>;
  /** "New chat". backed by: ChatHistoryRepository.clear */
  clearChat(): Promise<Result>;

  // Updates and settings
  /** backed by: UpdateFeedRepository (bundled posts, version-grouped) */
  subscribeUpdates(onValue: (groups: UpdateGroupDto[]) => void, onError: OnError): Unsubscribe;
  /** backed by: UpdateFeedRepository.markSeen */
  markUpdatesSeen(): Promise<Result>;
  /** backed by: ThemeRepository + LanguageRepository + InboxDisplayPrefsRepository */
  subscribeSettings(onValue: (settings: SettingsDto) => void, onError: OnError): Unsubscribe;
  /** backed by: the same repositories' setters (writes propagate failure, see InboxDisplayPrefsRepository) */
  updateSettings(patch: Partial<SettingsDto>): Promise<Result>;

  // Analytics of the UI (events of commands are sent by the store itself)
  /** The UI moved to another screen; `name` as in the app's AnalyticsScreens. backed by: AnalyticsTracker.screenView */
  screenView(name: string): void;
  /** The Upgrade offer became visible, once per opening. `source` as in the app's `paywall_shown`. */
  upgradeShown(source: string): void;
  /** The offer that was shown is closed. */
  upgradeClosed(): void;
  /** The user left for Google Play from the offer. */
  upgradePlayClicked(): void;
  /** The chat panel became visible, once per opening. backed by: ChatSessionController.chatOpened */
  chatOpened(): void;
}
