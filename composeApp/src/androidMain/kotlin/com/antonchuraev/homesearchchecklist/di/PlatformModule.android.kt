package com.antonchuraev.homesearchchecklist.di

import com.antonchuraev.homesearchchecklist.Analytics
import com.antonchuraev.homesearchchecklist.AppBuildConfig
import com.antonchuraev.homesearchchecklist.CrashlyticsAppLogger
import com.antonchuraev.homesearchchecklist.appupdate.AppUpdateController
import com.antonchuraev.homesearchchecklist.calendar.AndroidCalendarEventLauncher
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppContextHolder
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStorage
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStorage
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.PushTokenRepository
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.common.impl.AndroidAppLogger
import com.antonchuraev.homesearchchecklist.csat.ObservableAnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.AndroidSystemAppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryAlarm
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummarySample
import com.antonchuraev.homesearchchecklist.core.datastore.api.SystemAppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.UserAppDatastoreProvider
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.feature.analyze.platform.AnalysisNotificationStyle
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.FirestoreSyncDataSource
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.CalendarEventLauncher
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import com.antonchuraev.homesearchchecklist.feature.user.data.device.DeviceIdProvider
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import com.antonchuraev.homesearchchecklist.notification.ReminderActions
import com.antonchuraev.homesearchchecklist.notification.rescheduleAllReminders
import com.antonchuraev.homesearchchecklist.push.PushTokenRepositoryAndroid
import com.antonchuraev.homesearchchecklist.push.PushTokenRetryWorker
import com.antonchuraev.homesearchchecklist.retention.AndroidMorningSummarySample
import com.antonchuraev.homesearchchecklist.retention.MorningSummary
import com.antonchuraev.homesearchchecklist.retention.PushTimingResolver
import com.antonchuraev.homesearchchecklist.retention.RetentionPrefs
import com.antonchuraev.homesearchchecklist.retention.RetentionPushScheduler
import com.antonchuraev.homesearchchecklist.sync.AndroidFirestoreSyncDataSource
import com.antonchuraev.homesearchchecklist.widget.refreshLauncherWidgets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.core.scope.Scope
import org.koin.dsl.module

/**
 * Platform-level Koin bindings for composeApp KMP library.
 *
 * NOTE: the widget bindings (WidgetRepository, WidgetStateManager) and
 * ReminderScheduler are intentionally NOT included here — they live in :androidApp
 * to avoid a circular dependency. GistiAndroidApplication's startKoin{} loads an
 * additional androidAppModule providing those bindings.
 */
actual fun platformModule(): Module = module {
    single { AppContextHolder.context }
    single { DeviceIdProvider(UserAppDatastoreProvider.instance) }
    single<AnalyticsTracker> { ObservableAnalyticsTracker(Analytics) }

    // Override AppLogger with Crashlytics breadcrumbs and non-fatal recording
    single<AppLogger> { CrashlyticsAppLogger(AndroidAppLogger()) }

    // AttachmentStorage: Android-only real implementation (Phase 2).
    // Bound as AttachmentStoragePort so ViewModel stays platform-agnostic in commonMain.
    single<AttachmentStoragePort> { AttachmentStorage() }

    // AttachmentCloudStorage: Firebase Storage transfer for attachment bytes (cross-device sync).
    // Bound as AttachmentCloudStoragePort so commonMain callers stay platform-agnostic.
    single<AttachmentCloudStoragePort> { AttachmentCloudStorage() }

    // AttachmentOpener: Android implementation uses FileProvider + Intent.ACTION_VIEW.
    // iOS stubs return false (attachments unsupported until Phase 5/v2).
    single { AttachmentOpener() }

    // Exposes AppBuildConfig.isDebug to feature modules that live in commonMain
    // and cannot import AppBuildConfig directly (it is an expect object in :composeApp).
    // Used by WelcomeOnboardingViewModel (among others) to suppress
    // analytics events when launched from the debug menu.
    single(named("isDebugBuild")) { AppBuildConfig.isDebug }

    // Firestore sync data source — Android implementation using the Firebase Android SDK.
    // get() = the AppLogger single above (desk listener errors / malformed desk docs are logged here).
    single<FirestoreSyncDataSource> { AndroidFirestoreSyncDataSource(logger = get()) }

    // FCM token + activity tracking — registers users/{user_id}.fcmToken / lastActiveAt for the
    // re-engagement campaign via the register_push_token Cloud Function (Admin SDK; the credit doc
    // is server-write-only and anonymous users have no Firebase Auth). get() resolves AppLogger,
    // UserApiService, UserDataRepository, AnalyticsTracker. Resolved by GistiFirebaseMessagingService
    // (onNewToken), GistiApplication (process-start token sync, no activity) and MainActivity
    // (foreground activity write) via GlobalContext / inject.
    single<PushTokenRepository> {
        val logger: AppLogger = get()
        val datastore: AppDatastore = get()
        PushTokenRepositoryAndroid(
            logger = logger,
            userApiService = get(),
            userDataRepository = get(),
            analytics = get(),
            datastore = datastore,
            // Called only from the token-fetch FAILURE branch, so WorkManager is never built on a
            // healthy cold start (WorkManagerInitializer is removed from androidx.startup in the
            // androidApp manifest — see AppStartupWorkManagerTest). enqueueIfDue skips the enqueue
            // for 24h after a chain exhausted (cooldown record in AppDatastore).
            scheduleTokenRetry = {
                PushTokenRetryWorker.enqueueIfDue(AppContextHolder.context, datastore, logger)
            },
        )
    }

    // Google Play in-app update controller (Android-only). Observed by AppUpdateLauncher;
    // get() resolves Context (AppContextHolder.context), AppLogger and AnalyticsTracker above.
    single { AppUpdateController(get(), get(), get()) }

    // One-way calendar export (ACTION_INSERT into the system calendar). Lives here in
    // composeApp/androidMain (not :androidApp) — unlike ReminderScheduler it needs no
    // BroadcastReceiver/repository, so there is no circular dependency. get() resolves the
    // AppLogger override above.
    single<CalendarEventLauncher> { AndroidCalendarEventLauncher(AppContextHolder.context, get()) }

    // ─── Local retention pushes (streak-save / overdue / weekly digest) ───
    // Android-only, on-device (no server): scheduled on AlarmManager, resolved from Koin here (no
    // circular dep — they only need Context/DataStore/RemoteConfig/ChecklistRepository/Analytics, all
    // available in composeApp). RetentionPushReceiver pulls these via GlobalContext at fire time.
    single { RetentionPrefs(get()) }
    single { PushTimingResolver(remoteConfig = get(), prefs = get(), analytics = get(), logger = get()) }
    single {
        RetentionPushScheduler(
            context = AppContextHolder.context,
            timingResolver = get(),
            morningSummary = get(),
            morningPrefs = get(),
        )
    }
    // The language chosen for the app in the system settings (Android 13+): LanguageRepository reads it.
    single<SystemAppLanguage> { AndroidSystemAppLanguage(AppContextHolder.context) }
    // Makes the morning summary setting work: MorningSummaryRepository looks it up on use.
    single<MorningSummaryAlarm> { get<RetentionPushScheduler>() }
    // What the onboarding shows as a sample is written by the summary itself.
    single<MorningSummarySample> { AndroidMorningSummarySample(AppContextHolder.context, languages = get()) }
    // ChecklistReminderScheduler comes from :androidApp, so this resolves only in the running app.
    single {
        MorningSummary(
            context = AppContextHolder.context,
            repository = get(),
            reminderScheduler = get(),
            settings = get(),
            alarm = get(),
            prefs = get(),
            languages = get(),
            analytics = get(),
            logger = get(),
            limits = { limitsForBackground(logger = get()) },
        )
    }

    // The buttons of a reminder's notification. Resolves only in the running app, as MorningSummary does.
    single {
        val logger = get<AppLogger>()
        ReminderActions(
            context = AppContextHolder.context,
            repository = get(),
            scheduler = get(),
            languages = get(),
            analytics = get(),
            logger = logger,
            refreshWidgets = { refreshLauncherWidgets(AppContextHolder.context, logger) },
            sync = {
                // A process that a tap has started has not read the saved session yet; the app's own start does.
                val auth = get<GoogleAuthRepository>()
                if (auth.currentUser == null) auth.restoreSession()
                val result = get<SyncRepository>().pushPendingChanges()
                if (result is AppResult.Error) logger.error("ReminderActions", "push failed: ${result.exception.message}", result.exception)
            },
            rearm = { rescheduleAllReminders(getKoin()) },
        )
    }

    // Small icon of the background-analysis notifications (feature:analyze cannot reach this
    // module's drawables) — the same one every app notification uses.
    single { AnalysisNotificationStyle(smallIconRes = R.drawable.ic_checkbox_checked) }
}

/**
 * The limits read by a process that a notification may have just started: the stored premium flag is
 * not loaded yet and nobody has asked RevenueCat, so the first value would call a paying user free.
 *
 * @return null when RevenueCat did not answer in time: better one free move too many than a payer refused.
 */
private suspend fun Scope.limitsForBackground(logger: AppLogger): UserLimits? {
    val user = get<UserDataRepository>().getUserDataFlow()
    withTimeoutOrNull(PREMIUM_WAIT_MILLIS) { user.first { it.userId.isNotBlank() } }
    if (!user.value.isPremium) {
        withTimeoutOrNull(PREMIUM_WAIT_MILLIS) { get<PaywallRepository>().refreshSubscriptionStatus() } ?: run {
            logger.warning("MorningSummary", "subscription unknown in the background, no limit applied")
            return null
        }
    }
    return get<GetUserLimitsUseCase>().invoke().first()
}

/** Twice this still leaves time to answer within a broadcast receiver's ten seconds. */
private const val PREMIUM_WAIT_MILLIS = 2_000L
