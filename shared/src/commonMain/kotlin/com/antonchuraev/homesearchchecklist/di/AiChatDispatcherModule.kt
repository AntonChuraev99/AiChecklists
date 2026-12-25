package com.antonchuraev.homesearchchecklist.di

import com.antonchuraev.homesearchchecklist.aichat.ActivationCoordinatorImpl
import com.antonchuraev.homesearchchecklist.aichat.AndroidChatLocaleProvider
import com.antonchuraev.homesearchchecklist.aichat.ReminderPermissionRequests
import com.antonchuraev.homesearchchecklist.aichat.ToolCallDispatcherImpl
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.feature.aichat.api.dispatcher.ToolCallDispatcher
import com.antonchuraev.homesearchchecklist.feature.aichat.api.locale.ChatLocaleProvider
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatSessionController
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.analyzer.AiAnalyzer
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatCopy
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatCopyKey
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.StoreEntitlementSource
import kotlinx.coroutines.CoroutineScope
import org.koin.dsl.module

/**
 * Koin module for app-level AI Chat bindings.
 *
 * [ToolCallDispatcherImpl] lives in :shared (not feature/aichat) because it
 * depends on [ChecklistRepository] and [UserDataRepository] — the full data-layer graph.
 * Feature modules must not create cross-feature dependencies.
 *
 * Registered as part of [sharedDataModule] via includes(). Its `ChatDateFormatter` is bound by the
 * Compose module `aiChatFeatureModule` (the formatter resolves `Res` strings).
 *
 * [ChatSessionController] — the Compose-free chat thread — is a factory over the owner's scope:
 * `get<ChatSessionController> { parametersOf(scope) }`. Its presentation ports (`ChatCopy`,
 * `ToolCallPreviewRenderer`, `ChatDateFormatter`) are bound by the host: `aiChatFeatureModule` on
 * Android, the web facade's own module on JS.
 */
val aiChatDispatcherModule = module {
    // Activation funnel coordinator — shared between the dispatcher (data) and App.kt (UI).
    // Singleton so its reminderOptInRequests SharedFlow is the same instance on both sides.
    single<ActivationCoordinator> {
        ActivationCoordinatorImpl(
            activationPrefs = get(),
            userDataRepository = get(),
            analytics = get(),
            logger = get(),
            // Read per call (cheap getter): the sheet is Android-only, see ActivationCoordinatorImpl.
            supportsSystemNotifications = {
                get<ChecklistReminderScheduler>().supportsSystemNotifications
            },
        )
    }
    // One instance for the dispatcher (asks) and App.kt (shows the system dialog).
    single { ReminderPermissionRequests() }
    single<ToolCallDispatcher> {
        ToolCallDispatcherImpl(
            checklistRepository = get(),
            userDataRepository = get(),
            aiAnalyzer = get<AiAnalyzer>(),
            attachmentStorage = get<AttachmentStoragePort>(),
            logger = get(),
            activationCoordinator = get(),
            remoteConfigProvider = get(),
            // Bound in aiChatFeatureModule — shared with ToolCallPreviewRenderer so the
            // "reminder set" reply and its preview render the same moment identically.
            dateFormatter = get(),
            analyticsTracker = get(),
            reminderScheduler = get(),
            reminderPermissionRequests = get(),
            // The same copy port the chat session uses: `Res` on Android, the i18n bundle on the web.
            reminderInPastText = { get<ChatCopy>().text(ChatCopyKey.ReminderTimeInPast) },
            checklistLimitGate = get(),
            attachmentLimitGate = get(),
            reminderLimitGate = get(),
            reminderCoordinator = get(),
            inboxName = { get<ChatCopy>().text(ChatCopyKey.InboxName) },
            ensureInbox = get(),
        )
    }
    factory { params ->
        ChatSessionController(
            scope = params.get<CoroutineScope>(),
            aiChatRepository = get(),
            toolCallDispatcher = get(),
            previewRenderer = get(),
            dateFormatter = get(),
            copy = get(),
            localeProvider = get(),
            chatHistoryRepository = get(),
            agentTranscriptRepository = get(),
            checklistRepository = get(),
            userDataRepository = get(),
            aiChatPreferencesRepository = get(),
            analytics = get(),
            aiModelExperimentTracker = get(),
            logger = get(),
            creditsConfigProvider = get(),
            // A graph without the paywall module degrades to Firestore-only premium.
            storeEntitlementSource = getOrNull<StoreEntitlementSource>(),
        )
    }
    single<ChatLocaleProvider> {
        AndroidChatLocaleProvider()
    }
}
