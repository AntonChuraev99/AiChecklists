@file:OptIn(ExperimentalJsExport::class, ExperimentalCoroutinesApi::class)

package com.antonchuraev.homesearchchecklist.shared

import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.auth.api.SignInRedirectStartedException
import com.antonchuraev.homesearchchecklist.core.common.api.AiModelExperimentTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsScreens
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.ChecklistSource
import com.antonchuraev.homesearchchecklist.core.common.api.CreateFormVariant
import com.antonchuraev.homesearchchecklist.core.common.api.CreatedListKind
import com.antonchuraev.homesearchchecklist.core.common.api.WebStagedBytes
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppThemeMode
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxDisplayPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxSort
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.ThemeRepository
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigDefaults
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.freeChecklistLimit
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.freeFillLimit
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.freeReminderLimit
import com.antonchuraev.homesearchchecklist.deeplink.PendingGalleryDeepLink
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatAttachment
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatRole
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatSurface
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatCreditCost
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatSessionController
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatSessionEvent
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiAnalyzeError
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiFailureReason
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeResult
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.InputDataType
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.PreparedAnalyzeInput
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.normalizeAnalyzeUrl
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.repository.AiActionCostProvider
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.repository.AnalyzeRepository
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.AnalyzeEventParams
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.applyItemCheck
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterChecklistCreator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isReminderActive
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.NEW_CHECKLIST_SEPARATE_COMPLETED
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.countRemindersUnderFreeLimit
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncRepository
import com.antonchuraev.homesearchchecklist.feature.create.domain.repository.TemplatesRepository
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateChecklistFromGalleryTemplateUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.ChecklistLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.FillLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.ReminderLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.freeAttachmentLimitPerItem
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.freeWeeklyChecklistLimit
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.BootUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionCoordinator
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionKind
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SignInFailureReason
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SignInOutcome
import com.antonchuraev.homesearchchecklist.feature.updatefeed.domain.repository.UpdateFeedRepository
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.TelegramAccountApiServiceImpl
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.TelegramAccountError
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.TelegramAccountResult
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.TelegramLinkStatus
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.CreditsConfigProvider
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import com.antonchuraev.homesearchchecklist.shared.facade.reminderPatchOf
import com.antonchuraev.homesearchchecklist.shared.facade.ReminderPatch
import com.antonchuraev.homesearchchecklist.shared.facade.ChatRating
import com.antonchuraev.homesearchchecklist.shared.facade.NotFoundException
import com.antonchuraev.homesearchchecklist.shared.facade.chatThreadJson
import com.antonchuraev.homesearchchecklist.shared.facade.errorResultJson
import com.antonchuraev.homesearchchecklist.shared.facade.failJson
import com.antonchuraev.homesearchchecklist.shared.facade.limitJson
import com.antonchuraev.homesearchchecklist.shared.facade.okJson
import com.antonchuraev.homesearchchecklist.shared.facade.openGalleryArrival
import com.antonchuraev.homesearchchecklist.shared.facade.AnalysisStep
import com.antonchuraev.homesearchchecklist.shared.facade.repeatStartOf
import com.antonchuraev.homesearchchecklist.shared.facade.runTrackedAnalysis
import com.antonchuraev.homesearchchecklist.shared.facade.parseRepeatRule
import com.antonchuraev.homesearchchecklist.shared.facade.storeErrorJson
import com.antonchuraev.homesearchchecklist.shared.facade.telegramDeepLink
import com.antonchuraev.homesearchchecklist.shared.facade.workspaceJson
import com.antonchuraev.homesearchchecklist.shared.ports.AnalyticsPort
import com.antonchuraev.homesearchchecklist.shared.ports.AuthPort
import com.antonchuraev.homesearchchecklist.shared.ports.FirestorePort
import com.antonchuraev.homesearchchecklist.shared.ports.RemoteConfigPort
import com.antonchuraev.homesearchchecklist.shared.ports.StringsPort
import com.antonchuraev.homesearchchecklist.shared.ports.TemplatesPort
import com.antonchuraev.homesearchchecklist.shared.ports.WebPorts
import com.antonchuraev.homesearchchecklist.shared.web.WebRedirectSignIn
import kotlin.js.Promise
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.promise
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.koin.core.Koin
import org.koin.core.KoinApplication
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication
import org.w3c.dom.Worker
import kotlin.time.Instant

/**
 * A picked file / recording handed to Kotlin: its bytes are read in TypeScript (a browser `File`
 * only gives them asynchronously) and staged in [WebStagedBytes] for the path-based data layer.
 */
@JsExport
class WebUpload(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray,
)

/**
 * The React web app's facade over the shared Kotlin data graph (ADR 2026-11-18 §4–§5, step 3.3b).
 *
 * One instance per page. It starts its own Koin application over [sharedJsDataModule] with the
 * TypeScript ports, and exposes the web contract (`web/src/data/contract.ts`) as:
 *  - streams: `subscribeX(onNext(json), onError(storeErrorJson)) → unsubscribe`, every stream emits
 *    its current value first and reports an upstream failure through `onError`;
 *  - commands: `Promise<String>` of a contract `Result` in JSON; the Promise never rejects for a
 *    user-level outcome.
 *
 * List views (sidebar, project, Inbox, Today, Calendar, search, task) are projections of ONE stream,
 * [subscribeWorkspace]; the TypeScript adapter regroups it (`web/src/data/kotlin/project.ts`).
 */
@JsExport
class GistiWebStore(
    worker: Worker,
    auth: AuthPort,
    firestore: FirestorePort,
    remoteConfig: RemoteConfigPort,
    analytics: AnalyticsPort,
    strings: StringsPort,
    templates: TemplatesPort,
) {
    private val ports = WebPorts(worker, auth, firestore, remoteConfig, analytics, strings, templates)
    private val app: KoinApplication = koinApplication { modules(sharedJsDataModule(ports)) }
    private val koin: Koin = app.koin
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val logger: AppLogger = koin.get()
    private val tracker: AnalyticsTracker = koin.get()
    private val experimentTracker: AiModelExperimentTracker? = koin.getOrNull()
    private val repository: ChecklistRepository = koin.get()
    private val reminders: ReminderCoordinator = koin.get()
    private val session: SessionCoordinator = koin.get()
    private val boot: BootUseCase = koin.get()
    private val checklistGate: ChecklistLimitGate = koin.get()
    private val fillGate: FillLimitGate = koin.get()
    private val reminderGate: ReminderLimitGate = koin.get()
    private val reminderScheduler: ChecklistReminderScheduler = koin.get()
    private val remoteConfigProvider: RemoteConfigProvider = koin.get()
    private val userData: UserDataRepository = koin.get()
    private val creditsConfig: CreditsConfigProvider = koin.get()
    private val actionCost: AiActionCostProvider = koin.get()
    private val authRepository: GoogleAuthRepository = koin.get()
    private val templatesRepository: TemplatesRepository = koin.get()
    private val templateCreator: StarterChecklistCreator = koin.get()
    private val createFromGallery: CreateChecklistFromGalleryTemplateUseCase = koin.get()
    private val pendingGalleryDeepLink: PendingGalleryDeepLink = koin.get()
    private val analyze: AnalyzeRepository = koin.get()
    private val updates: UpdateFeedRepository = koin.get()
    private val themeRepository: ThemeRepository = koin.get()
    private val languageRepository: LanguageRepository = koin.get()
    private val inboxDisplay: InboxDisplayPrefsRepository = koin.get()
    private val datastore: AppDatastore = koin.get()
    private val telegram = TelegramAccountApiServiceImpl(logger)
    private val redirectSignIn = WebRedirectSignIn(session, datastore) { authRepository.isAuthenticated }

    // The sync pipeline starts itself on the auth state (SyncRepositoryImpl.init) — it only has to exist.
    private val sync: SyncRepository = koin.get()

    private val chat: ChatSessionController = koin.get { parametersOf(scope) }
    private val chatRatings = MutableStateFlow<Map<String, ChatRating>>(emptyMap())
    private var pendingRefusal: CompletableDeferred<Unit>? = null

    private val writeLock = Mutex()
    private val undoActions = HashMap<String, suspend () -> Unit>()
    private var undoCounter = 0
    private var createJob: Job? = null
    private var started = false

    /** Bumped after Remote Config activates, so the limits stream re-reads the values. */
    private val remoteConfigVersion = MutableStateFlow(0)

    /** The local day; a tab may stay open over midnight, and asleep. */
    private val today: Flow<LocalDate> = flow {
        while (true) {
            emit(Instant.fromEpochMilliseconds(currentTimeMillis()).toLocalDateTime(TimeZone.currentSystemDefault()).date)
            delay(DAY_CHECK_MS)
        }
    }.distinctUntilChanged()

    private val workspace: Flow<JsonObject> = repository.checklists
        .flatMapLatest { lists ->
            if (lists.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(lists.map { checklist -> repository.getFillsByChecklistId(checklist.id).map { checklist to it } }) { it.toList() }
            }
        }
        // A repeating task done on an earlier day is open again. Here and not once at the start: a sync may bring an old
        // tick at any time. What it writes comes back as the next value.
        .combine(today) { lists, _ -> lists.also { runLogged("reopenDoneRepeats") { repository.reopenDoneRepeats(currentTimeMillis()) } } }
        // The reminder count is the gate's own, refreshed by writes only: when a one-time reminder's
        // moment merely arrives the number here lags, while the gate counts again on every call.
        .map { workspaceJson(it, repository.countRemindersUnderFreeLimit()) }
        .shareIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), replay = 1)

    init {
        scope.launch {
            chat.events.collect { event ->
                when (event) {
                    is ChatSessionEvent.ShowAssistantMessage -> chat.appendAssistantMessage(
                        text = ports.strings.text(event.messageKey, event.args.toTypedArray()),
                        linkedChecklistId = event.linkedChecklistId,
                        askAiForText = event.askAiForText,
                        retryText = event.retryText,
                        routedLayer = event.routedLayer,
                    )
                    ChatSessionEvent.OutOfCreditsRefused -> pendingRefusal?.complete(Unit)
                    // The web contract has no snackbar channel: a blank send already resolves as
                    // `blank` (the composer shows the hint); the rest are logged.
                    is ChatSessionEvent.ShowSnackbar -> logger.warning(TAG, "chat snackbar not shown on web: ${event.messageKey}")
                }
            }
        }
    }

    // ─── Lifecycle ────────────────────────────────────────────────────────────────────────────

    /**
     * App boot: device registration + Remote Config (BootUseCase), the session listeners, the
     * persisted Firebase session, the local-edit → cloud push and the system Inbox. Idempotent.
     */
    fun start(): Promise<String> = command {
        if (started) return@command okJson()
        started = true
        val result = try {
            boot()
        } catch (e: Throwable) {
            redirectSignIn.abandonRestore()
            throw e
        }
        logger.info(TAG, "boot: userId=${result.userData.userId.take(8)} new=${result.isNewUser}")
        session.start()
        scope.launch { runLogged("restoreSession") { redirectSignIn.restore() } }
        scope.launch { runLogged("pushPendingChangesOnLocalEdits") { session.pushPendingChangesOnLocalEdits() } }
        scope.launch {
            runLogged("remote config") { remoteConfigProvider.fetchAndActivate() }
            remoteConfigVersion.value += 1
        }
        scope.launch { runLogged("credits config") { creditsConfig.refresh().getOrThrow() } }
        repository.ensureInbox(ports.strings.text("inbox_checklist_name", emptyArray()))
        okJson()
    }

    /** Stops every coroutine and closes the Koin graph; the store is unusable afterwards. */
    fun close() {
        scope.cancel()
        app.close()
    }

    // ─── Session, plan, limits ────────────────────────────────────────────────────────────────

    fun subscribeSession(onNext: (String) -> Unit, onError: (String) -> Unit): () -> Unit =
        stream(session.session.map { s ->
            buildJsonObject {
                put("userId", s.userId)
                put("kind", if (s.kind == SessionKind.GOOGLE) "google" else "anonymous")
                put("googleEmail", s.googleEmail)
                put("googleDisplayName", s.googleDisplayName)
                put("googlePhotoUrl", s.googlePhotoUrl)
                put("isPremium", s.isPremium)
                put("aiCredits", s.aiCredits)
                put("isOnboardingPassed", s.isOnboardingPassed)
            }
        }, onNext, onError)

    fun subscribeLimits(onNext: (String) -> Unit, onError: (String) -> Unit): () -> Unit =
        stream(combine(creditsConfig.config, actionCost.actionCost, remoteConfigVersion) { config, cost, _ ->
            buildJsonObject {
                put("maxChecklistsFree", remoteConfigProvider.freeChecklistLimit())
                put("maxFillsPerChecklistFree", remoteConfigProvider.freeFillLimit())
                put("maxRemindersFree", remoteConfigProvider.freeReminderLimit())
                put("maxWeeklyChecklistsFree", remoteConfigProvider.freeWeeklyChecklistLimit())
                put("maxAttachmentsPerItemFree", remoteConfigProvider.freeAttachmentLimitPerItem())
                put("maxItemsPerChecklist", maxItemsPerChecklist())
                // No daily request limit exists any more (credits are the only gate, 2026-11-26).
                put("aiDailyLimitFree", 0)
                put(
                    "creditCost",
                    buildJsonObject {
                        // Server credits config; 0 only until it has loaded (the UI reads it per action).
                        put("createFromSource", cost ?: config?.actionCost ?: 0)
                        put("chatClassify", ChatCreditCost.CLASSIFY)
                        put("chatAgentTurn", ChatCreditCost.AGENT_TURN)
                    },
                )
                // `initial_credits` is not exposed by CreditsConfig yet.
                put("freeStartCredits", JsonNull)
                put("premiumDailyCreditsCap", config?.premiumDailyCreditsCap)
                put("telegramPremiumPriceStars", config?.telegramPremiumPriceStars)
            }
        }, onNext, onError)

    fun signInWithGoogle(): Promise<String> = command { signInResultJson(redirectSignIn.signIn()) }

    /**
     * How a sign-in that left the page (mobile web redirect) ended, for the page load it returned to.
     * Resolves once the session restore is done, with the JSON of [signInWithGoogle] — handed out
     * ONCE — or with `null` when there is nothing to tell: no redirect behind this load, the account
     * was already linked, or the result was taken before. A silent repair of an unlinked session
     * reports nothing.
     */
    fun takeRedirectSignInResult(): Promise<String> = command {
        redirectSignIn.takeRedirectResult()?.let(::signInResultJson) ?: JsonNull
    }

    private fun signInResultJson(outcome: SignInOutcome): JsonObject = when (outcome) {
        is SignInOutcome.Success -> okJson()
        is SignInOutcome.Failure -> failJson(
            when {
                outcome.cause is SignInRedirectStartedException -> "cancelled" // the page is leaving for Google
                "blocked" in outcome.cause?.message.orEmpty() -> "popup_blocked"
                outcome.reason == SignInFailureReason.CANCELLED -> "cancelled"
                outcome.reason == SignInFailureReason.NETWORK -> "network"
                outcome.reason == SignInFailureReason.UNAVAILABLE && authRepository.isAuthenticated -> "link_failed"
                else -> "unavailable"
            },
        )
    }

    fun signOut(): Promise<String> = command {
        session.signOut().fold(onSuccess = { okJson() }, onFailure = { errorResultJson(it) })
    }

    fun refreshPlan(): Promise<String> = command {
        userData.syncWithServer().fold(onSuccess = { okJson() }, onFailure = { errorResultJson(it) })
    }

    // ─── Telegram ─────────────────────────────────────────────────────────────────────────────

    fun subscribeTelegramLink(onNext: (String) -> Unit, onError: (String) -> Unit): () -> Unit =
        stream(session.session.map { it.kind to it.userId }.distinctUntilChanged().map { (kind, _) ->
            if (kind != SessionKind.GOOGLE) return@map telegramLinkJson(null)
            val token = authRepository.getIdToken() ?: return@map telegramLinkJson(null)
            when (val result = telegram.status(token)) {
                is TelegramAccountResult.Success -> telegramLinkJson(result.value as? TelegramLinkStatus.Linked)
                is TelegramAccountResult.Failure -> {
                    logger.warning(TAG, "telegram status failed: ${result.error}")
                    telegramLinkJson(null)
                }
            }
        }, onNext, onError)

    /** [purpose] picks what the bot opens after linking (`telegramDeepLink`); the server token is the same. */
    fun createTelegramLinkToken(purpose: String): Promise<String> = command {
        val token = authRepository.getIdToken() ?: return@command failJson("sign_in_required")
        when (val result = telegram.createToken(token, userData.getUserData().userId.ifBlank { null })) {
            is TelegramAccountResult.Success -> okJson(buildJsonObject {
                put("token", result.value.token)
                put("deepLink", telegramDeepLink(result.value, purpose))
                put("expiresInSec", result.value.expiresInSec)
            })
            is TelegramAccountResult.Failure -> telegramFailureJson(result.error)
        }
    }

    fun claimTelegramLink(linkToken: String): Promise<String> = command {
        val token = authRepository.getIdToken() ?: return@command failJson("sign_in_required")
        when (val result = telegram.claim(token, linkToken, userData.getUserData().userId.ifBlank { null })) {
            is TelegramAccountResult.Success -> okJson(telegramLinkJson(result.value))
            is TelegramAccountResult.Failure -> telegramFailureJson(result.error)
        }
    }

    // ─── Workspace (every list view) ──────────────────────────────────────────────────────────

    /** Every checklist with all its fills (`WorkspaceJson.kt`): Inbox first, then `position`. */
    fun subscribeWorkspace(onNext: (String) -> Unit, onError: (String) -> Unit): () -> Unit =
        stream(workspace, onNext, onError)

    fun createChecklist(name: String): Promise<String> = mutation {
        if (checklistGate.isFreeCeilingReached(isPremium())) {
            return@mutation limitJson("free_checklist_limit", checklistGate.freeLimit())
        }
        val id = repository.addChecklist(
            Checklist(name = name.trim(), items = emptyList(), separateCompleted = NEW_CHECKLIST_SEPARATE_COMPLETED),
        )
        // The same event as the app's "New project" form (CreateChecklistViewModel.createProject).
        trackChecklistCreated(
            source = ChecklistSource.MANUAL,
            itemCount = 0,
            extra = mapOf(
                AnalyticsParams.FORM_VARIANT to CreateFormVariant.V2.wire,
                AnalyticsParams.LIST_KIND to CreatedListKind.STANDARD.wire,
            ),
        )
        okJson(JsonPrimitive(id))
    }

    fun renameChecklist(checklistId: Double, name: String): Promise<String> = mutation {
        val checklist = checklistOrThrow(checklistId.toLong())
        repository.updateChecklistTemplate(checklist.copy(name = name.trim()))
        okJson()
    }

    fun setSeparateCompleted(checklistId: Double, value: Boolean): Promise<String> = mutation {
        repository.setSeparateCompleted(checklistOrThrow(checklistId.toLong()).id, value)
        okJson()
    }

    fun deleteChecklist(checklistId: Double): Promise<String> = mutation {
        val checklist = checklistOrThrow(checklistId.toLong())
        if (checklist.isInbox) throw NotFoundException("the Inbox cannot be deleted")
        val fills = repository.getFillsByChecklistId(checklist.id).first()
        reminders.disarmChecklist(checklist.id)
        repository.deleteChecklist(checklist)
        okJson(undoToken {
            // Re-created under a new id: the soft-deleted row is never resurrected (sync owns it).
            val newId = repository.addChecklist(checklist.copy(id = 0, cloudId = null, isDeleted = false, updatedAt = 0))
            val restoredDefault = repository.getDefaultFillByChecklistId(newId).first()
            val oldDefault = fills.firstOrNull { it.isDefault }
            if (restoredDefault != null && oldDefault != null) {
                repository.updateFill(restoredDefault.copy(items = oldDefault.items))
            }
            fills.filterNot { it.isDefault }.forEach { fill ->
                repository.addFill(fill.copy(id = 0, checklistId = newId, cloudId = null, isDeleted = false))
            }
        })
    }

    fun createFill(checklistId: Double, name: String): Promise<String> = mutation {
        val checklist = checklistOrThrow(checklistId.toLong())
        val count = repository.getFillCountByChecklistId(checklist.id)
        if (!fillGate.canCreate(isPremium(), count)) return@mutation limitJson("free_fill_limit", fillGate.freeLimit())
        val fill = ChecklistFill(
            checklistId = checklist.id,
            name = name.trim(),
            items = checklist.items.map { ChecklistFillItem(text = it.text, checked = false, weekday = it.weekday, priority = it.priority, templateItemId = it.id) },
            createdAt = currentTimeMillis(),
        )
        okJson(JsonPrimitive(repository.addFill(fill)))
    }

    // ─── Tasks ────────────────────────────────────────────────────────────────────────────────

    /** [taskJson]: `NewTask` of the contract. Updates the fill AND the template (checklist-domain rule). */
    fun addTask(taskJson: String): Promise<String> = mutation {
        val task = json.parseToJsonElement(taskJson).jsonObject
        val checklist = checklistOrThrow(task.long("checklistId"))
        val fill = fillOf(checklist.id, task["fillId"]?.jsonPrimitive?.longOrNull)
        val text = task.string("text").trim()
        if (text.isEmpty()) throw IllegalArgumentException("addTask: blank text")
        val maxItems = maxItemsPerChecklist()
        if (checklist.items.count { it.type == ChecklistNodeType.ITEM } >= maxItems) return@mutation limitJson("item_limit", maxItems)
        val folderId = task["folderId"]?.jsonPrimitive?.contentOrNull?.takeIf { id -> checklist.items.any { it.id == id && it.isFolder } }
        val templateItem = ChecklistItem(text = text, checked = false, parentId = folderId)
        var fillItem = ChecklistFillItem(text = text, checked = false, templateItemId = templateItem.id)
        task["reminderAt"]?.jsonPrimitive?.longOrNull?.let { fillItem = fillItem.withReminderAt(it) }
        // Before any write: a refused reminder must not leave a task without one behind.
        if (fillItem.isReminderActive(currentTimeMillis()) && reminderGate.isAtLimit(isPremium(), targetAlreadyHasReminder = false)) {
            return@mutation limitJson("free_reminder_limit", reminderGate.freeLimit())
        }
        repository.updateFill(fill.copy(items = fill.items + fillItem))
        repository.updateChecklistTemplate(checklist.copy(items = checklist.items + templateItem))
        okJson(JsonPrimitive(fillItem.id))
    }

    fun setTaskChecked(refJson: String, checked: Boolean): Promise<String> = mutation {
        val ref = parseRef(refJson)
        val fill = fillOf(ref.checklistId, ref.fillId)
        val item = itemOf(fill, ref.itemId)
        updateItem(ref) { reminderScheduler.applyItemCheck(ref.checklistId, fill.id, it, checked, currentTimeMillis()) }
        okJson(undoToken {
            // Undoing an untick is not a new tick: the task gets its old completion time back.
            updateItem(ref) {
                if (item.checked) it.withChecked(true, item.completedAt)
                else reminderScheduler.applyItemCheck(ref.checklistId, fill.id, it, checked = false, currentTimeMillis())
            }
        })
    }

    /** [patchJson]: `TaskPatch`; only the keys present change. */
    fun updateTask(refJson: String, patchJson: String): Promise<String> = mutation {
        val ref = parseRef(refJson)
        val patch = json.parseToJsonElement(patchJson).jsonObject
        val checklist = checklistOrThrow(ref.checklistId)
        var fill = fillOf(ref.checklistId, ref.fillId)
        var item = itemOf(fill, ref.itemId)

        val reminder = reminderPatchOf(patch, item.repeatRule, item.reminderAt)
        if (reminder != null) {
            // Its own path: setting a reminder reopens a done task and counts against the limit,
            // taking one away (even half of it) does neither.
            if (reminder is ReminderPatch.Remove) {
                reminders.removeItemReminderParts(checklist.id, fill, item.id, reminder.oneShot, reminder.repeat)
            } else if (reminder is ReminderPatch.Set) {
                val rule = reminder.rule
                val reminderAt = reminder.reminderAt
                // One ceiling for one-off and repeating reminders; a new time for an active one is free.
                if (reminderGate.isAtLimit(isPremium(), targetAlreadyHasReminder = item.isReminderActive(currentTimeMillis()))) {
                    return@mutation limitJson("free_reminder_limit", reminderGate.freeLimit())
                }
                val timeOfDay = rule?.let { item.repeatTimeOfDayMinutes ?: minutesOfDay(reminderAt ?: item.repeatNextAt ?: item.reminderAt ?: currentTimeMillis()) }
                val written = reminders.setItemReminder(checklist.id, fill, item, reminderAt, rule, timeOfDay, fullScreen = false)
                val startAt = repeatStartOf(item, written)
                if (rule != null && timeOfDay != null && startAt != null) {
                    val stored = fillOf(ref.checklistId, ref.fillId)
                    repository.updateFill(
                        stored.copy(items = stored.items.map { if (it.id == item.id) it.withRepeatRule(rule, timeOfDay, startAt) else it }),
                    )
                    reminders.armItem(checklist.id, fill.id, item.id, reminderAt = null, repeatAt = startAt)
                }
            }
            fill = fillOf(ref.checklistId, ref.fillId)
            item = itemOf(fill, ref.itemId)
        }
        var changed = item
        patch["text"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let { changed = changed.withText(it) }
        if ("note" in patch) changed = changed.withNote(patch["note"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() })
        patch["priority"]?.jsonPrimitive?.intOrNull?.let { changed = changed.withPriority(it) }
        if (changed != item) {
            repository.updateFill(fill.copy(items = fill.items.map { if (it.id == item.id) changed else it }))
            // The template carries text and priority too; the folder link lives there.
            val node = checklist.items.firstOrNull { it.id == item.templateItemId }
            if (node != null && (node.text != changed.text || node.priority != changed.priority)) {
                val fresh = checklistOrThrow(checklist.id)
                repository.updateChecklistTemplate(
                    fresh.copy(items = fresh.items.map { if (it.id == node.id) it.withText(changed.text).withPriority(changed.priority) else it }),
                )
            }
        }
        okJson()
    }

    /** Add-then-remove (ToolCallDispatcherImpl.handleMoveItem); returns the new `TaskRef`. */
    fun moveTask(refJson: String, toChecklistId: Double): Promise<String> = mutation {
        val ref = parseRef(refJson)
        val source = checklistOrThrow(ref.checklistId)
        val sourceFill = fillOf(ref.checklistId, ref.fillId)
        val item = itemOf(sourceFill, ref.itemId)
        val target = checklistOrThrow(toChecklistId.toLong())
        if (target.id == source.id) return@mutation okJson(refJsonOf(source.id, sourceFill.id, item.id))
        val targetFill = fillOf(target.id, null)
        reminders.disarmItemIfActive(source.id, sourceFill.id, item)

        val templateItem = ChecklistItem(text = item.text, checked = item.checked, priority = item.priority)
        val moved = ChecklistFillItem(
            text = item.text,
            checked = item.checked,
            note = item.note,
            weekday = item.weekday,
            priority = item.priority,
            templateItemId = templateItem.id,
            // A move is not a new tick: a done task keeps the time it was completed.
            completedAt = item.completedAt,
        ).withReminderFrom(item).withAttachments(item.attachments)
        repository.updateFill(targetFill.copy(items = targetFill.items + moved))
        repository.updateChecklistTemplate(target.copy(items = target.items + templateItem))

        repository.updateFill(sourceFill.copy(items = sourceFill.items.filter { it.id != item.id }))
        val sourceTemplate = checklistOrThrow(source.id)
        if (sourceTemplate.items.any { it.id == item.templateItemId }) {
            repository.updateChecklistTemplate(sourceTemplate.copy(items = sourceTemplate.items.filter { it.id != item.templateItemId }))
        }
        reminders.armItem(target.id, targetFill.id, moved.id, moved.reminderAt, moved.repeatNextAt)
        okJson(refJsonOf(target.id, targetFill.id, moved.id))
    }

    /** Moves the task's template node under [folderId] (null = top level) — the folder link is template-side. */
    fun setTaskFolder(refJson: String, folderId: String?): Promise<String> = mutation {
        val ref = parseRef(refJson)
        val checklist = checklistOrThrow(ref.checklistId)
        val item = itemOf(fillOf(ref.checklistId, ref.fillId), ref.itemId)
        if (folderId != null && checklist.items.none { it.id == folderId && it.isFolder }) throw NotFoundException("folder $folderId")
        val nodeId = item.templateItemId ?: throw NotFoundException("task ${item.id} has no template link")
        if (checklist.items.none { it.id == nodeId }) throw NotFoundException("template node $nodeId")
        repository.updateChecklistTemplate(checklist.copy(items = checklist.items.map { if (it.id == nodeId) it.withParentId(folderId) else it }))
        okJson()
    }

    fun deleteTask(refJson: String): Promise<String> = mutation {
        val ref = parseRef(refJson)
        val checklist = checklistOrThrow(ref.checklistId)
        val fill = fillOf(ref.checklistId, ref.fillId)
        val item = itemOf(fill, ref.itemId)
        reminders.disarmItemIfActive(checklist.id, fill.id, item)
        repository.updateFill(fill.copy(items = fill.items.filter { it.id != item.id }))
        val node = checklist.items.firstOrNull { it.id == item.templateItemId }
        // Only the default fill owns the template row; an extra fill's row is its own copy.
        if (node != null && fill.isDefault) repository.updateChecklistTemplate(checklist.copy(items = checklist.items.filter { it.id != node.id }))
        val index = fill.items.indexOfFirst { it.id == item.id }
        okJson(undoToken {
            val currentFill = fillOf(ref.checklistId, ref.fillId)
            val items = currentFill.items.toMutableList().apply { add(index.coerceIn(0, size), item) }
            repository.updateFill(currentFill.copy(items = items))
            if (node != null && fill.isDefault) {
                val current = checklistOrThrow(ref.checklistId)
                if (current.items.none { it.id == node.id }) repository.updateChecklistTemplate(current.copy(items = current.items + node))
            }
            reminders.armItem(checklist.id, fill.id, item.id, item.reminderAt, item.repeatNextAt)
        })
    }

    fun removeAttachment(refJson: String, attachmentId: String): Promise<String> = mutation {
        val ref = parseRef(refJson)
        repository.removeAttachment(ref.fillId, ref.itemId, attachmentId)
        okJson()
    }

    fun undo(token: String): Promise<String> = mutation {
        val action = undoActions.remove(token) ?: throw NotFoundException("undo token $token")
        action()
        okJson()
    }

    // ─── Templates and Create with AI ─────────────────────────────────────────────────────────

    fun getTemplates(): Promise<String> = command {
        val categories = templatesRepository.getTemplatesByCategory()
        okJson(buildJsonObject {
            put("categories", buildJsonArray {
                categories.forEach { category ->
                    add(buildJsonObject {
                        put("id", category.id)
                        put("name", category.name)
                        put("templateIds", JsonArray(category.templates.map { JsonPrimitive(it.id) }))
                    })
                }
            })
            put("templates", buildJsonArray {
                categories.flatMap { it.templates }.distinctBy { it.id }.forEach { template ->
                    add(buildJsonObject {
                        put("id", template.id)
                        put("name", template.name)
                        put("description", template.description)
                        put("icon", template.icon)
                        put("category", template.category)
                        put("items", JsonArray(template.items.map(::JsonPrimitive)))
                    })
                }
            })
        })
    }

    fun useTemplate(templateId: String): Promise<String> = mutation {
        val template = templatesRepository.getTemplateById(templateId) ?: return@mutation failJson("template_not_found")
        if (checklistGate.isFreeCeilingReached(isPremium())) return@mutation limitJson("free_checklist_limit", checklistGate.freeLimit())
        // The app's "Use": the same list, `checklist_created` and `template_used`.
        val id = templateCreator.createFromTemplate(template.id) ?: return@mutation failJson("template_not_found")
        okJson(JsonPrimitive(id))
    }

    /**
     * Arrival from the SEO gallery link: the shared funnel and create-as-is from
     * `gallery_templates/{slug}` (item notes included). [utmJson]: a JSON object of `utm_*`.
     * Not under [writeLock]: it waits on the network and only writes a list of its own.
     */
    fun openGalleryTemplate(slug: String, utmJson: String): Promise<String> = command {
        openGalleryArrival(
            slug = slug,
            utmJson = utmJson,
            pending = pendingGalleryDeepLink,
            analytics = tracker,
            logger = logger,
            isCeilingReached = { checklistGate.isFreeCeilingReached(isPremium()) },
            freeLimit = { checklistGate.freeLimit() },
            create = { createFromGallery(it) },
        )
    }

    // ─── Analytics of the web UI ──────────────────────────────────────────────────────────────

    /** The UI moved to another screen; [name] as in the app's `AnalyticsScreens`. */
    fun screenView(name: String) {
        tracker.screenView(name)
    }

    /** The Upgrade offer became visible: the events of the app's web "install the app" paywall. */
    fun upgradeShown(source: String) {
        tracker.screenView(AnalyticsScreens.PAYWALL_WEB_INSTALL)
        tracker.event(
            AnalyticsEvents.Paywall.SHOWN,
            mapOf(AnalyticsParams.SOURCE to source, AnalyticsParams.SURFACE to AnalyticsEvents.Paywall.SURFACE_WEB_INSTALL),
        )
    }

    fun upgradeClosed() {
        tracker.event("paywall_web_install_closed", emptyMap())
    }

    /** The user left for Google Play from the offer. */
    fun upgradePlayClicked() {
        tracker.event("paywall_web_install_android_clicked", mapOf("destination" to "google_play"))
    }

    /** The chat became visible (`screen_view: chat` + `ai_chat_opened`); call once per opening. */
    fun chatOpened() {
        chat.chatOpened(source = "web")
    }

    /**
     * Create with AI. [kind]: `text` | `link` | `photo` | `pdf` | `file` | `voice`; [text] carries
     * the text or the URL; [upload] the picked file / recording. [destination]: `new_checklist` |
     * `inbox`. [onProgress] gets `reading` / `building`. A second call cancels the first;
     * [cancelCreateWithAi] cancels the running one.
     */
    fun createWithAi(kind: String, text: String?, upload: WebUpload?, destination: String, onProgress: (String) -> Unit): Promise<String> {
        createJob?.cancel()
        val deferred = scope.async { runCreateWithAi(kind, text, upload, destination, onProgress) }
        createJob = deferred
        return scope.promise {
            try {
                deferred.await().toString()
            } catch (e: CancellationException) {
                failJson("ai_unavailable").toString()
            }
        }
    }

    fun cancelCreateWithAi() {
        createJob?.cancel()
    }

    private suspend fun runCreateWithAi(
        kind: String,
        text: String?,
        upload: WebUpload?,
        destination: String,
        onProgress: (String) -> Unit,
    ): JsonObject {
        val toInbox = destination == "inbox"
        if (!toInbox && checklistGate.isFreeCeilingReached(isPremium())) {
            return limitJson("free_checklist_limit", checklistGate.freeLimit())
        }
        // An empty file is refused here, before the funnel starts, as the app refuses it unsent.
        val bytes = upload?.bytes?.takeIf { it.isNotEmpty() }
        val inputType: InputDataType
        val input: PreparedAnalyzeInput
        when (kind) {
            "text" -> {
                inputType = InputDataType.RAW_TEXT
                input = PreparedAnalyzeInput.Text(text.orEmpty().trim().ifEmpty { return failJson("nothing_found") })
            }
            "link" -> {
                inputType = InputDataType.WEB_LINK
                input = PreparedAnalyzeInput.Url(normalizeAnalyzeUrl(text.orEmpty()) ?: return failJson("invalid_url"))
            }
            "photo" -> {
                inputType = InputDataType.PHOTO
                input = PreparedAnalyzeInput.Image(bytes ?: return failJson("unsupported_file"))
            }
            "pdf" -> {
                inputType = InputDataType.PDF
                input = PreparedAnalyzeInput.Pdf(bytes ?: return failJson("unsupported_file"), upload?.fileName.orEmpty())
            }
            "file" -> {
                inputType = InputDataType.TEXT_FILE
                input = PreparedAnalyzeInput.Text(bytes?.decodeToString()?.trim()?.ifEmpty { null } ?: return failJson("unsupported_file"))
            }
            "voice" -> {
                inputType = InputDataType.VOICE
                input = PreparedAnalyzeInput.Audio(bytes ?: return failJson("unsupported_file"))
            }
            else -> return failJson("unsupported_file")
        }
        return runTrackedAnalysis(inputType.name.lowercase(), tracker, logger, ::appState) {
            onProgress("reading")
            analyzeForCreate(input, kind, toInbox, onProgress)
        }
    }

    private suspend fun analyzeForCreate(
        input: PreparedAnalyzeInput,
        kind: String,
        toInbox: Boolean,
        onProgress: (String) -> Unit,
    ): AnalysisStep {
        val analyzed = catchingCancellable { analyze.analyzePrepared(input, null, null).getOrThrow() }
        val result: AnalyzeResult = analyzed.getOrElse { error ->
            logger.error(TAG, "createWithAi($kind) failed: ${error.message}", error)
            val reason = AiFailureReason.classify(error)
            return AnalysisStep.Failed(reason, error, createFailureJson(reason, kind))
        }
        experimentTracker?.report(result.modelVariant, result.modelId, result.aiFlow)
        if (result.suggestedItems.none { it.type == ChecklistNodeType.ITEM }) {
            return AnalysisStep.Failed(AiFailureReason.NOTHING_FOUND, AiAnalyzeError.NothingFound, failJson("nothing_found"))
        }
        onProgress("building")
        return AnalysisStep.Analyzed(result) {
            if (toInbox) {
                okJson(JsonPrimitive(writeLock.withLock { appendToInbox(result) }))
            } else {
                val name = result.suggestedName?.takeIf { it.isNotBlank() }
                    ?: ports.strings.text("default_checklist_name", emptyArray())
                val created = analyze.createChecklistFromResult(name, result).getOrThrow()
                trackChecklistCreated(
                    source = ChecklistSource.AI,
                    itemCount = result.suggestedItems.size,
                    extra = mapOf("has_folders" to result.hasFolders),
                )
                okJson(JsonPrimitive(created.id))
            }
        }
    }

    /** `app_state` of the analyze events, by the tab's visibility (the former Compose/wasm web app's foreground rule). */
    private fun appState(): String =
        if (js("typeof document === 'undefined' || document.visibilityState === 'visible'") as Boolean) {
            AnalyzeEventParams.APP_STATE_FOREGROUND
        } else {
            AnalyzeEventParams.APP_STATE_BACKGROUND
        }

    private suspend fun createFailureJson(reason: AiFailureReason, kind: String): JsonObject = when (reason) {
        AiFailureReason.CREDIT_GATE ->
            if (session.session.value.kind != SessionKind.GOOGLE) {
                failJson("sign_in_required")
            } else {
                val available = userData.getUserData().aiCredits
                failJson("insufficient_credits") {
                    put("required", actionCost.actionCost.value ?: 0)
                    put("available", available)
                }
            }
        AiFailureReason.USER_NOT_READY, AiFailureReason.AUTH_403 -> failJson("sign_in_required")
        AiFailureReason.NOTHING_FOUND -> failJson("nothing_found")
        AiFailureReason.INPUT_TOO_LARGE, AiFailureReason.INPUT_TOO_LONG -> failJson("file_too_large") { put("maxBytes", MAX_UPLOAD_BYTES) }
        AiFailureReason.INVALID_INPUT, AiFailureReason.INPUT_UNREADABLE ->
            failJson(if (kind == "link") "invalid_url" else "unsupported_file")
        else -> failJson("ai_unavailable")
    }

    /** Appends the AI's leaf items to the Inbox (template + default fill), flat — the Inbox has no folders. */
    private suspend fun appendToInbox(result: AnalyzeResult): Long {
        val inboxId = repository.ensureInbox(ports.strings.text("inbox_checklist_name", emptyArray()))
        val inbox = checklistOrThrow(inboxId)
        val fill = fillOf(inboxId, null)
        val nodes = result.suggestedItems.filter { it.type == ChecklistNodeType.ITEM }.map { ChecklistItem(text = it.text, checked = false) }
        repository.updateFill(fill.copy(items = fill.items + nodes.map { ChecklistFillItem(text = it.text, checked = false, templateItemId = it.id) }))
        repository.updateChecklistTemplate(inbox.copy(items = inbox.items + nodes))
        return inboxId
    }

    // ─── AI chat ──────────────────────────────────────────────────────────────────────────────

    fun subscribeChat(onNext: (String) -> Unit, onError: (String) -> Unit): () -> Unit =
        stream(combine(chat.state, chatRatings) { state, ratings -> chatThreadJson(state, ratings) }, onNext, onError)

    /**
     * Sends a turn. Resolves once the turn is TAKEN: `sent` / `sent_attachments_only`, or `refused`
     * when a turn is already running or the server refused it for credits (402 → the controller's
     * `OutOfCreditsRefused`; the composer then keeps the text). [contextJson]: `ChatContext` or null.
     */
    fun sendChatMessage(text: String, uploads: Array<WebUpload>, contextJson: String?): Promise<String> = command {
        val context = contextJson?.let { json.parseToJsonElement(it) as? JsonObject }
        val contextRef = (context?.get("ref") as? JsonObject)
        if (contextRef != null) {
            chat.setScreenContext(contextRef.long("checklistId"), ChatSurface.ChecklistDetail)
        }
        val attachments = uploads.map { upload ->
            ChatAttachment(
                sourcePath = WebStagedBytes.stage(upload.bytes, if (upload.mimeType.startsWith("audio/")) WebStagedBytes.AUDIO_SCHEME else WebStagedBytes.FILE_SCHEME),
                mimeType = upload.mimeType,
                fileName = upload.fileName,
                sizeBytes = upload.bytes.size.toLong(),
            )
        }
        val refusal = CompletableDeferred<Unit>()
        pendingRefusal = refusal
        try {
            when (chat.send(text, attachments, forceAgent = false)) {
                ChatSessionController.SendResult.Refused -> failJson("refused")
                ChatSessionController.SendResult.Blank -> failJson("blank")
                ChatSessionController.SendResult.SentAttachmentsOnly -> okJson(JsonPrimitive("sent_attachments_only"))
                ChatSessionController.SendResult.Sent -> if (awaitTurnTaken(refusal)) okJson(JsonPrimitive("sent")) else failJson("refused")
            }
        } finally {
            if (pendingRefusal === refusal) pendingRefusal = null
        }
    }

    /**
     * True when the turn was taken, false when the server refused it for credits. The user message
     * is tagged after the classifier answers: cost ≥ 1 = billed = taken. A 402 sets
     * `isProcessing = false` and THEN emits `OutOfCreditsRefused`, so a stop with an unbilled tag
     * waits briefly for that event before calling the turn taken.
     */
    private suspend fun awaitTurnTaken(refusal: CompletableDeferred<Unit>): Boolean {
        val userMessageId = chat.state.value.messages.lastOrNull { it.role == ChatRole.User }?.id
        val stopped = scope.async {
            chat.state.first { state ->
                val tagged = state.messages.firstOrNull { it.id == userMessageId }
                (tagged?.routedLayer != null && tagged.costCredits >= 1) || !state.isProcessing
            }
            true
        }
        val settled = try {
            withTimeoutOrNull(SEND_SETTLE_TIMEOUT_MS) {
                select<Boolean> {
                    refusal.onAwait { false }
                    stopped.onAwait { it }
                }
            }
        } finally {
            stopped.cancel()
        } ?: return true // still classifying after the timeout: the turn is in flight, so it was taken
        if (!settled) return false
        if (refusal.isCompleted) return false
        return withTimeoutOrNull(REFUSAL_GRACE_MS) { refusal.await() } == null
    }

    fun chooseChatOption(@Suppress("UNUSED_PARAMETER") messageId: String, optionId: String): Promise<String> = command {
        chat.selectChoice(optionId)
        okJson()
    }

    fun editChatChoice(text: String): Promise<String> = command {
        chat.editChoiceText(text)
        okJson()
    }

    fun confirmChatChoiceEdit(): Promise<String> = command {
        if (chat.state.value.pendingChoice?.editText.isNullOrBlank()) return@command failJson("blank")
        chat.confirmChoiceEdit()
        okJson()
    }

    fun setRememberChoice(value: Boolean): Promise<String> = command {
        chat.setRememberChoice(value)
        okJson()
    }

    fun cancelChat(): Promise<Boolean> = scope.promise { chat.cancel() }

    fun rateChatMessage(messageId: String, rating: String): Promise<String> = command {
        val message = chat.state.value.messages.firstOrNull { it.id == messageId } ?: throw NotFoundException("message $messageId")
        val value = if (rating == "up") ChatRating.Up else ChatRating.Down
        if (value == ChatRating.Up) chat.rateUp(message) else chat.rateDown(message)
        chatRatings.value = chatRatings.value + (messageId to value)
        okJson()
    }

    fun clearChat(): Promise<String> = command {
        val done = CompletableDeferred<Unit>()
        chat.clearChat { done.complete(Unit) }
        withTimeoutOrNull(CLEAR_CHAT_TIMEOUT_MS) { done.await() }
        chatRatings.value = emptyMap()
        okJson()
    }

    // ─── Updates and settings ─────────────────────────────────────────────────────────────────

    fun subscribeUpdates(onNext: (String) -> Unit, onError: (String) -> Unit): () -> Unit =
        stream(datastore.observeLong(KEY_UPDATES_SEEN_AT, 0L).map { seenAt ->
            val releases = updates.getReleases()
            buildJsonArray {
                releases.forEach { group ->
                    add(buildJsonObject {
                        put("version", group.version)
                        put("unread", group.posts.any { it.publishedAtMillis > seenAt })
                        put("posts", buildJsonArray {
                            group.posts.forEach { post ->
                                add(buildJsonObject {
                                    put("id", post.id)
                                    put("version", post.version)
                                    put("title", post.title)
                                    put("description", post.description)
                                    put("publishedAtMillis", post.publishedAtMillis)
                                    put("iconName", post.iconName)
                                    put("actions", buildJsonArray {
                                        post.actions.forEach { action ->
                                            add(buildJsonObject { put("label", action.label); put("deepLink", action.deepLink) })
                                        }
                                    })
                                })
                            }
                        })
                    })
                }
            }
        }, onNext, onError)

    fun markUpdatesSeen(): Promise<String> = command {
        val newest = updates.getReleases().flatMap { it.posts }.maxOfOrNull { it.publishedAtMillis } ?: 0L
        datastore.saveLong(KEY_UPDATES_SEEN_AT, maxOf(newest, currentTimeMillis()))
        okJson()
    }

    fun subscribeSettings(onNext: (String) -> Unit, onError: (String) -> Unit): () -> Unit =
        stream(
            combine(
                themeRepository.themeMode,
                languageRepository.language,
                datastore.observeBoolean(KEY_KEYBOARD_SHORTCUTS, true),
                inboxDisplay.observeDisplayOptions(),
            ) { theme, language, shortcuts, display ->
                buildJsonObject {
                    put("theme", theme.name)
                    put("language", language.tag ?: "system")
                    put("keyboardShortcuts", shortcuts)
                    put("inboxDisplay", buildJsonObject {
                        put("sort", display.sort.name)
                        put("showCompleted", display.showCompleted)
                        put("groupByDate", display.groupByDate)
                    })
                }
            },
            onNext,
            onError,
        )

    fun updateSettings(patchJson: String): Promise<String> = command {
        val patch = json.parseToJsonElement(patchJson).jsonObject
        patch["theme"]?.jsonPrimitive?.contentOrNull?.let { themeRepository.setThemeMode(AppThemeMode.valueOf(it)) }
        patch["language"]?.jsonPrimitive?.contentOrNull?.let { tag ->
            languageRepository.setLanguage(AppLanguage.entries.firstOrNull { it.tag == tag } ?: AppLanguage.System)
        }
        patch["keyboardShortcuts"]?.jsonPrimitive?.booleanOrNull?.let { datastore.saveBoolean(KEY_KEYBOARD_SHORTCUTS, it) }
        (patch["inboxDisplay"] as? JsonObject)?.let { display ->
            display["sort"]?.jsonPrimitive?.contentOrNull?.let { inboxDisplay.setSort(InboxSort.valueOf(it)) }
            display["showCompleted"]?.jsonPrimitive?.booleanOrNull?.let { inboxDisplay.setShowCompleted(it) }
            display["groupByDate"]?.jsonPrimitive?.booleanOrNull?.let { inboxDisplay.setGroupByDate(it) }
        }
        okJson()
    }

    // ─── Internals ────────────────────────────────────────────────────────────────────────────

    private class Ref(val checklistId: Long, val fillId: Long, val itemId: String)

    private fun parseRef(refJson: String): Ref {
        val obj = json.parseToJsonElement(refJson).jsonObject
        return Ref(obj.long("checklistId"), obj.long("fillId"), obj.string("itemId"))
    }

    private fun refJsonOf(checklistId: Long, fillId: Long, itemId: String): JsonObject = buildJsonObject {
        put("checklistId", checklistId)
        put("fillId", fillId)
        put("itemId", itemId)
    }

    private suspend fun checklistOrThrow(id: Long): Checklist =
        repository.getChecklistById(id)?.takeIf { !it.isDeleted } ?: throw NotFoundException("checklist $id")

    /** [fillId] null = the default fill (created with the checklist). */
    private suspend fun fillOf(checklistId: Long, fillId: Long?): ChecklistFill =
        if (fillId != null) {
            repository.getFillById(fillId)?.takeIf { it.checklistId == checklistId && !it.isDeleted } ?: throw NotFoundException("fill $fillId")
        } else {
            repository.getDefaultFillByChecklistId(checklistId).first() ?: throw NotFoundException("default fill of $checklistId")
        }

    private fun itemOf(fill: ChecklistFill, itemId: String): ChecklistFillItem =
        fill.items.firstOrNull { it.id == itemId } ?: throw NotFoundException("item $itemId")

    private suspend fun updateItem(ref: Ref, change: (ChecklistFillItem) -> ChecklistFillItem) {
        val fill = fillOf(ref.checklistId, ref.fillId)
        itemOf(fill, ref.itemId)
        repository.updateFill(fill.copy(items = fill.items.map { if (it.id == ref.itemId) change(it) else it }))
    }


    /**
     * The stored user first: `session` is a cold-started share that still holds its initial Free value
     * right after boot, and a gallery link asks for the limit exactly then.
     */
    private suspend fun isPremium(): Boolean = userData.getUserData().isPremium || session.session.value.isPremium

    private fun trackChecklistCreated(source: ChecklistSource, itemCount: Int, extra: Map<String, Any>) {
        tracker.event(
            AnalyticsEvents.Checklist.CREATED,
            mapOf<String, Any>(AnalyticsParams.SOURCE to source.wire, AnalyticsParams.ITEM_COUNT to itemCount) + extra,
        )
    }

    private fun maxItemsPerChecklist(): Int =
        remoteConfigProvider.getLong(RemoteConfigKeys.MAX_CHECKLIST_ITEMS, RemoteConfigDefaults.MAX_CHECKLIST_ITEMS).toInt()

    private fun undoToken(action: suspend () -> Unit): JsonObject {
        undoCounter += 1
        val id = "undo-$undoCounter"
        undoActions[id] = action
        // Only the latest few are kept: an Undo toast lives seconds, not a session.
        while (undoActions.size > MAX_UNDO_TOKENS) undoActions.remove(undoActions.keys.first())
        return buildJsonObject { put("id", id) }
    }

    private fun telegramLinkJson(linked: TelegramLinkStatus.Linked?): JsonObject = buildJsonObject {
        put("linked", linked != null)
        put("username", linked?.username?.removePrefix("@"))
    }

    private fun telegramFailureJson(error: TelegramAccountError): JsonObject = when (error) {
        TelegramAccountError.NotSignedIn, is TelegramAccountError.Unauthorized -> failJson("sign_in_required")
        TelegramAccountError.NoAccount -> failJson("no_account")
        TelegramAccountError.TokenExpired -> failJson("token_expired")
        TelegramAccountError.TokenUnknown -> failJson("token_unknown")
        is TelegramAccountError.Network -> failJson("error") { put("error", buildJsonObject { put("kind", "offline") }) }
        is TelegramAccountError.Server -> errorResultJson(IllegalStateException("telegram_account ${error.httpStatus} ${error.code}"))
    }

    private fun stream(flow: Flow<JsonElement>, onNext: (String) -> Unit, onError: (String) -> Unit): () -> Unit {
        val job = scope.launch {
            flow
                .catch { e ->
                    if (e is CancellationException) throw e
                    logger.error(TAG, "stream failed: ${e.message}", e)
                    onError(storeErrorJson(e).toString())
                }
                .collect { onNext(it.toString()) }
        }
        return { job.cancel() }
    }

    /**
     * A read-modify-write command. Mutations run one at a time: each reads the fill / template,
     * changes it and writes it back whole, so two overlapping ones (the details panel saves the note
     * on blur while the next click saves the priority) would otherwise lose the first write.
     */
    private fun mutation(block: suspend () -> JsonObject): Promise<String> = command { writeLock.withLock { block() } }

    private fun command(block: suspend () -> JsonElement): Promise<String> = scope.promise {
        try {
            block().toString()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logger.error(TAG, "command failed: ${e.message}", e)
            errorResultJson(e).toString()
        }
    }

    private suspend fun runLogged(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logger.error(TAG, "$what failed: ${e.message}", e)
        }
    }

    private companion object {
        const val TAG = "GistiWebStore"
        const val STOP_TIMEOUT_MS = 5_000L
        const val DAY_CHECK_MS = 60_000L
        const val SEND_SETTLE_TIMEOUT_MS = 30_000L
        const val REFUSAL_GRACE_MS = 300L
        const val CLEAR_CHAT_TIMEOUT_MS = 5_000L
        const val MAX_UNDO_TOKENS = 20

        /** Upload ceiling shown on `file_too_large` (the analyze CF rejects bigger bodies with 413). */
        const val MAX_UPLOAD_BYTES = 10 * 1024 * 1024

        const val KEY_UPDATES_SEEN_AT = "web_updates_seen_at"
        const val KEY_KEYBOARD_SHORTCUTS = "web_keyboard_shortcuts"

        val json = Json { ignoreUnknownKeys = true }
    }
}

private fun JsonObject.long(key: String): Long =
    requireNotNull(this[key]?.jsonPrimitive?.longOrNull ?: this[key]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.toLong()) { "$key missing" }

private fun JsonObject.string(key: String): String = requireNotNull(this[key]?.jsonPrimitive?.contentOrNull) { "$key missing" }

private fun minutesOfDay(epochMs: Long): Int {
    val local = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
    return local.hour * 60 + local.minute
}

private suspend fun <T> catchingCancellable(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }

