package com.antonchuraev.homesearchchecklist

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.consent.ConsentDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.isAppLocaleOverrideStale
import com.antonchuraev.homesearchchecklist.desingsystem.theme.reapplyAppLocaleNow
import com.antonchuraev.homesearchchecklist.desingsystem.theme.reassertAppLocale
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntrySource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsUtm
import com.antonchuraev.homesearchchecklist.core.common.api.AppContextHolder
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.onboardingCompletedBySharedText
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.CompleteOnboardingUseCase
import com.antonchuraev.homesearchchecklist.core.common.api.PushTokenRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppThemeMode
import com.antonchuraev.homesearchchecklist.core.datastore.api.ThemeRepository
import com.antonchuraev.homesearchchecklist.core.navigation.api.AddToChecklistPurpose
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.deeplink.GalleryDeepLink
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisReadySignal
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.DeliveryClaimant
import com.antonchuraev.homesearchchecklist.feature.analyze.platform.AnalysisNotificationIntents
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.navigateToReadyDestination
import com.antonchuraev.homesearchchecklist.deeplink.PendingGalleryDeepLink
import com.antonchuraev.homesearchchecklist.telegram.PendingTelegramLink
import com.antonchuraev.homesearchchecklist.telegram.TelegramConfig
import com.antonchuraev.homesearchchecklist.layoutdebug.LayoutDebugRoot
import com.antonchuraev.homesearchchecklist.notification.ReminderReceiver
import com.antonchuraev.homesearchchecklist.push.PushAnalytics
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeLaunchSession
import com.antonchuraev.homesearchchecklist.retention.MorningSummary
import com.antonchuraev.homesearchchecklist.retention.RetentionPrefs
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import com.antonchuraev.homesearchchecklist.widget.data.WidgetStateManager
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetIntents
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetSync
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetTap
import com.antonchuraev.homesearchchecklist.widget.desk.PendingWidgetTickFlusher
import com.antonchuraev.homesearchchecklist.widget.postWidgetToast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Calendar
import org.koin.android.ext.android.inject
import org.koin.core.context.GlobalContext
import org.koin.compose.koinInject

class MainActivity : ComponentActivity() {

    private val appNavigator: AppNavigator by inject()
    private val analyticsTracker: AnalyticsTracker by inject()
    private val retentionPrefs: RetentionPrefs by inject()
    private val logger: AppLogger by inject()
    private val pendingGalleryDeepLink: PendingGalleryDeepLink by inject()
    private val pendingTelegramLink: PendingTelegramLink by inject()
    private val homeLaunchSession: HomeLaunchSession by inject()
    private val completeOnboarding: CompleteOnboardingUseCase by inject()
    private val debugMenuDetector = if (AppBuildConfig.isDebug) {
        DebugMenuDetector { appNavigator.navigateToDebugMenu() }
    } else {
        null
    }

    var pendingChecklistId: Long? = null
        private set

    fun consumePendingChecklistId(): Long? {
        val id = pendingChecklistId
        pendingChecklistId = null
        return id
    }

    /**
     * Pending ACTION_PROCESS_TEXT request captured on cold start (before the NavController is
     * ready). Consumed in the setContent LaunchedEffect once navigation can run.
     */
    private var pendingProcessText: ProcessTextRequest? = null

    private data class ProcessTextRequest(val text: String, val mode: ProcessTextMode)

    /** A launcher widget tap that opens a screen or a list: cold and warm starts both go through it. */
    private val widgetTap = DeskWidgetTap()

    /**
     * Job id from a "your checklist is ready" notification tap on cold start, consumed once navigation
     * can run (same as [pendingChecklistId]).
     */
    private var pendingAnalysisJobId: String? = null

    /**
     * Notification tap → claim the delivery, navigate only on a win. A null from `onOpen` means the
     * outcome was already delivered in-app (row 26): the app simply opens where it was. Idempotent, so
     * a config-change recreate re-delivering the launch intent cannot navigate twice.
     */
    private suspend fun openAnalysisResult(jobId: String) {
        val signal: AnalysisReadySignal? = GlobalContext.getOrNull()?.getOrNull()
        if (signal == null) {
            logger.error(ANALYSIS_TAG, "no AnalysisReadySignal bound — notification tap for $jobId ignored", IllegalStateException("missing binding"))
            return
        }
        val destination = runCatching { signal.onOpen(jobId, DeliveryClaimant.NOTIFICATION) }
            .getOrElse { e ->
                if (e is CancellationException) throw e
                logger.error(ANALYSIS_TAG, "onOpen($jobId) from notification failed: ${e.message}", e)
                return
            }
        if (destination == null) {
            logger.info(ANALYSIS_TAG, "notification tap for $jobId: already delivered — no navigation")
            return
        }
        appNavigator.navigateToReadyDestination(destination)
    }

    private fun extractProcessTextRequest(intent: Intent?): ProcessTextRequest? {
        if (intent?.action != ProcessTextContract.ACTION_PROCESS_TEXT) return null
        val text = intent.getStringExtra(ProcessTextContract.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
            ?: return null
        val mode = intent.getStringExtra(ProcessTextContract.EXTRA_MODE)
            ?.let { name -> ProcessTextMode.entries.firstOrNull { it.name == name } }
            ?: ProcessTextMode.CREATE_AI
        return ProcessTextRequest(text, mode)
    }

    /**
     * The splash and onboarding end by replacing the stack, so the screen for the text opens after them:
     * the splash is waited for, and onboarding gives way to what the person came with.
     */
    private suspend fun openProcessText(request: ProcessTextRequest) {
        appNavigator.awaitShellOrOnboarding()
        appNavigator.leaveOnboarding(
            report = analyticsTracker::onboardingCompletedBySharedText,
            complete = { completeOnboarding() },
            logger = logger,
        )
        routeProcessText(request)
    }

    private fun routeProcessText(request: ProcessTextRequest) {
        analyticsTracker.event(
            "process_text_entry",
            mapOf("mode" to request.mode.name.lowercase())
        )
        when (request.mode) {
            ProcessTextMode.CREATE_AI ->
                appNavigator.navigateToAnalyzeScreen(initialText = request.text, fillDefault = false)
            ProcessTextMode.FILL_AI ->
                appNavigator.navigateToAddToChecklistPicker(
                    text = request.text,
                    purpose = AddToChecklistPurpose.FILL_AI,
                )
            ProcessTextMode.NEW_CHECKLIST ->
                appNavigator.navigateToCreateChecklistScreen(initialText = request.text)
            ProcessTextMode.ADD_TO_EXISTING ->
                appNavigator.navigateToAddToChecklistPicker(request.text)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppContextHolder.init(applicationContext)
        // Initial edge-to-edge, emitted before the stored theme is readable (it lives in
        // DataStore and arrives asynchronously). `auto` resolves light/dark from the SYSTEM night
        // setting — the same input @style/Theme.Gisti's window background resolves from — so the
        // pre-composition frame has bar icons and a backdrop that agree with each other.
        // This used to hardcode `light` (= dark icons), which was fine only while the window
        // background was always white; now that it can be dark, dark-on-dark icons would be
        // invisible for the first frames. Re-asserted from the real app theme in setContent.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        // Desk launcher widgets follow in-app edits. Started from the
        // first foreground only (idempotent per process), never from a background wake.
        startDeskWidgetSync()

        // Launch from a launcher widget: a screen (Today / Calendar / Quick capture) or a list.
        widgetTap.onCreate(
            tapped = DeskWidgetIntents.destinationOf(intent),
            restored = savedInstanceState != null,
            saved = savedInstanceState?.getString(STATE_WIDGET_TAP),
            fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0,
            checklistId = DeskWidgetIntents.checklistIdOf(intent),
            fillId = DeskWidgetIntents.fillIdOf(intent),
        )

        // Check for deep link in launch intent (cold start from notification)
        extractDeepLinkChecklistId(intent)?.let { id ->
            pendingChecklistId = id
        }
        // Cold start from an analysis-ready notification. No savedInstanceState guard needed: onOpen
        // claims the delivery once, a re-delivered intent gets null and does nothing.
        pendingAnalysisJobId = AnalysisNotificationIntents.jobIdFrom(intent)
        // Cold-start push tap: emit push_opened once. Guarded on savedInstanceState == null so a
        // config-change recreate (which re-delivers the same launch intent) never double-counts.
        if (savedInstanceState == null) {
            noteLaunchSource(intent)
            emitPushOpenedIfPresent(intent)
        }

        // Check for an ACTION_PROCESS_TEXT request (cold start from the selection toolbar).
        // Navigation can't run until the NavController is ready, so stash and consume below.
        // A recreated activity gets the same intent again, and that text already has its screen.
        if (savedInstanceState == null) pendingProcessText = extractProcessTextRequest(intent)

        // Cold start from a gallery App Link (app.gisti-ai.com/?g=create&template={slug}). The slug
        // is stashed in the retained StateFlow; App.kt's LaunchedEffect consumes it once mounted.
        //
        // Guarded on savedInstanceState == null for the same reason as emitPushOpenedIfPresent
        // above: a config-change recreate (rotation / theme / locale) re-delivers the SAME launch
        // intent, so an unguarded call re-submits an already-handled arrival. Worse than
        // double-counting `gallery_deeplink_opened` — once the first arrival was consumed the
        // holder is empty, so the re-submit emits again and creates a DUPLICATE checklist.
        // PendingGalleryDeepLink's own guards cannot cover this: they scope to one arrival, and a
        // re-submit is indistinguishable from a genuinely new tap at that layer.
        if (savedInstanceState == null) {
            submitGalleryDeepLinkIfPresent(intent)
            // Same guard, same reason: a recreate re-delivers the launch intent, and re-submitting a
            // spent tg_link token would answer a successful link with "expired".
            submitTelegramLinkIfPresent(intent)
        }

        watchAccessibilityTouches()
        setContent {
            // Reactive edge-to-edge: switch status bar icon style when app theme changes
            val themeRepository: ThemeRepository = koinInject()
            val themeMode by themeRepository.themeMode.collectAsStateWithLifecycle(initialValue = AppThemeMode.Light)
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                AppThemeMode.Light -> false
                AppThemeMode.Dark -> true
                AppThemeMode.System -> systemDark
            }
            DisposableEffect(darkTheme) {
                // The window background paints the cold-start frame and, under edge-to-edge,
                // every pixel Compose does not cover — most visibly the strip behind the
                // navigation bar. @style/Theme.Gisti seeds it from the SYSTEM night setting,
                // but the app's own theme is a DataStore preference (AppThemeMode, default
                // Light) that the system configuration knows nothing about: a user can run the
                // dark app on a light phone or vice versa. Re-assert it here from the theme the
                // app actually renders, so the backdrop can never disagree with the content.
                window.setBackgroundDrawableResource(
                    if (darkTheme) {
                        R.color.gisti_window_background_dark
                    } else {
                        R.color.gisti_window_background_light
                    }
                )
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
                onDispose {}
            }

            // No-op wrapper unless the debug-only layout agent enabled the bridge.
            // Debug builds expose Compose testTags as resource-ids, so device flows
            // (tests/device-flows/) can select by tag instead of by tree position.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { testTagsAsResourceId = AppBuildConfig.isDebug },
            ) {
                LayoutDebugRoot {
                    App()
                }
            }

            // Provide Activity reference to GoogleAuthRepository so Credential Manager
            // can display its bottom sheet. Must be called after Koin is initialized.
            val googleAuthRepository: GoogleAuthRepository = koinInject()
            val activity = this@MainActivity
            LaunchedEffect(activity) {
                googleAuthRepository.setActivityContext(activity)
            }

            // Show consent dialog for EEA/UK users on first launch. The region check is a
            // telephony binder call, so it runs off the main thread (inside isConsentRequired)
            // and the dialog appears as soon as it resolves.
            val consentManager = GistiApplication.consentManager
            var showConsentDialog by remember { mutableStateOf(false) }
            LaunchedEffect(consentManager) {
                if (consentManager.isConsentRequired()) showConsentDialog = true
            }
            if (showConsentDialog) {
                ConsentDialog(
                    onAccept = {
                        consentManager.setConsent(granted = true)
                        showConsentDialog = false
                    },
                    onDecline = {
                        consentManager.setConsent(granted = false)
                        showConsentDialog = false
                    }
                )
            }

            // On its own: it may wait for the end of onboarding, and nothing else should wait with it.
            LaunchedEffect(Unit) {
                widgetTap.openEach(
                    awaitAppShell = appNavigator::awaitAppShell,
                    open = ::openWidgetDestination,
                    checklistExists = ::widgetChecklistExists,
                    // `widget_opened` for a list is already reported by OpenChecklistAction.
                    openChecklist = { appNavigator.navigateToChecklistDetail(it) },
                    onChecklistGone = ::onWidgetChecklistGone,
                    fillExists = ::widgetFillExists,
                    openFill = { appNavigator.navigateToFillDetail(it) },
                )
            }

            // Consume pending ACTION_PROCESS_TEXT request (cold start from selection toolbar). On its own:
            // it waits for the splash.
            LaunchedEffect(Unit) {
                pendingProcessText?.let { request ->
                    pendingProcessText = null
                    openProcessText(request)
                }
            }

            // Consume pending deep link after NavController is ready (cold start from notification)
            LaunchedEffect(Unit) {
                consumePendingChecklistId()?.let { id ->
                    appNavigator.navigateToChecklistDetail(id)
                    analyticsTracker.event(AnalyticsEvents.Reminder.NOTIFICATION_TAPPED, mapOf(
                        "checklist_id" to id.toString()
                    ))
                }

                // Consume a pending analysis-ready notification tap (cold start).
                pendingAnalysisJobId?.let { jobId ->
                    pendingAnalysisJobId = null
                    openAnalysisResult(jobId)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Fallback path for Android < 33 (no system per-app-locale API). External Activities
        // (the Google Play Billing sheet, system pickers, OAuth) reset the process-global
        // Locale.getDefault() back to the device language WITHOUT recreating us (onResume, not
        // onCreate). Re-apply the chosen language so Compose string resources — which on Android
        // follow the global Locale, not LocalConfiguration (Google issue 240191036) — don't stay
        // reverted. The staleness gate keeps a normal resume (no drift) from recomposing the tree.
        //
        // On Android 33+ the language is persisted via LocaleManager (see persistAppLocale in
        // App.kt): the OS keeps our process locale correct across the billing round-trip, so by
        // the time we resume the locale is already restored, isAppLocaleOverrideStale() returns
        // false, and this block is a harmless no-op (the visible flash is gone there entirely).
        if (isAppLocaleOverrideStale()) {
            reapplyAppLocaleNow()
            reassertAppLocale()
        }

        // Behavioral-timing signal: record a foreground as an activity sample (debounced inside
        // RetentionPrefs to at most once per 15 min) + the come-back "last seen". Best-effort —
        // never blocks resume.
        recordActiveForRetentionTiming()

        // Ticks made on the launcher since the last foreground → item_checked / item_unchecked
        // (surface = widget). Reported here, in a real session, not from the widget's tap.
        flushPendingWidgetTicks()
    }

    /** Desk widget tap that opens a screen; `widget_opened` carries the destination instead of a list id. */
    private fun openWidgetDestination(destination: DeskWidgetIntents.Destination) {
        when (destination) {
            DeskWidgetIntents.Destination.Today -> appNavigator.navigateToToday()
            DeskWidgetIntents.Destination.Calendar -> appNavigator.navigateToCalendar()
            DeskWidgetIntents.Destination.CapturePhoto -> openCapture(AnalyzeInputKind.PHOTO)
            DeskWidgetIntents.Destination.CapturePdf -> openCapture(AnalyzeInputKind.PDF)
            DeskWidgetIntents.Destination.CaptureLink -> openCapture(AnalyzeInputKind.WEB_LINK)
            // Not a widget tap: no widget_opened. A button of a notification does not dismiss it by itself.
            DeskWidgetIntents.Destination.MorningSummary -> {
                androidx.core.app.NotificationManagerCompat.from(this).cancel(MorningSummary.NOTIFICATION_ID)
                appNavigator.navigateToToday()
                return
            }
        }
        runCatching {
            analyticsTracker.event(AnalyticsEvents.Widget.OPENED, mapOf(WIDGET_PARAM_DESTINATION to destination.name))
        }.onFailure { logger.warning(WIDGET_TAG, "widget_opened report failed: ${it.message}") }
    }

    /** When this cannot be found out, the list's own screen tells what is wrong. */
    private suspend fun widgetChecklistExists(checklistId: Long): Boolean {
        val lists: WidgetRepository = GlobalContext.getOrNull()?.getOrNull() ?: return true
        return runCatching { lists.checklistExists(checklistId) }.getOrElse {
            if (it is CancellationException) throw it
            logger.error(WIDGET_TAG, "looking up list $checklistId of a widget failed: ${it.message}", it)
            true
        }
    }

    /** When this cannot be found out, the list opens: it is there. */
    private suspend fun widgetFillExists(fillId: Long, checklistId: Long): Boolean {
        val lists: WidgetRepository = GlobalContext.getOrNull()?.getOrNull() ?: return false
        return runCatching { lists.fillBelongsTo(fillId, checklistId) }.getOrElse {
            if (it is CancellationException) throw it
            logger.error(WIDGET_TAG, "looking up fill $fillId of a widget failed: ${it.message}", it)
            false
        }
    }

    private fun onWidgetChecklistGone(checklistId: Long) {
        logger.warning(WIDGET_TAG, "a widget still showed list $checklistId, which is deleted")
        postWidgetToast(this, R.string.desk_widget_list_gone)
    }

    private fun openCapture(kind: AnalyzeInputKind) = appNavigator.navigateToAnalyzeWithInput(kind, AiEntrySource.DESK_CAPTURE)

    /** getOrNull: the widget bindings live in androidAppModule; a test Application may not load it. */
    private fun startDeskWidgetSync() {
        val koin = GlobalContext.getOrNull() ?: return
        val repository: WidgetRepository = koin.getOrNull() ?: return
        val tiles = koin.getOrNull<DeskRepository>()?.observeLayout()?.map { it.placements } ?: emptyFlow()
        DeskWidgetSync.start(applicationContext, repository, koin.get<LanguageRepository>().language, logger, tiles)
    }

    private fun flushPendingWidgetTicks() {
        val queue: WidgetStateManager = GlobalContext.getOrNull()?.getOrNull() ?: return
        retentionWriteScope.launch {
            runCatching { PendingWidgetTickFlusher(queue, analyticsTracker, logger).flush() }
                .onFailure {
                    if (it is CancellationException) throw it
                    logger.error(WIDGET_TAG, "pending widget tick flush failed: ${it.message}", it)
                }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        widgetTap.toSave()?.let { outState.putString(STATE_WIDGET_TAP, it) }
    }

    override fun onStop() {
        super.onStop()
        // "Last seen" = when the user LEFT, not when they arrived: a long first session must push
        // the come-back quiet period past its end, not past its start.
        recordForegroundForComeback(System.currentTimeMillis())
    }

    /**
     * Feed a foreground activity sample into the behavioral-timing histogram and the come-back gate's
     * foreground "last seen", and the server-side `lastActiveAt` ([markServerActive]). This Activity
     * is the ONLY writer of all three — process start is not user activity (see
     * GistiApplication.scheduleRetentionPushes). User-set reminders are unaffected.
     */
    private fun recordActiveForRetentionTiming() {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val now = System.currentTimeMillis()
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { retentionPrefs.recordActiveHour(hour, now) }
                .onFailure { logger.error(RETENTION_TAG, "recordActiveHour failed: ${it.message}", it) }
        }
        recordForegroundForComeback(now)
        markServerActive()
    }

    /**
     * Server-side `lastActiveAt` for the promo sender (dormancy window, "pushes without a
     * reaction" stop). Written only here, from a visible foreground — process start is a background
     * wake as often as not (the promo's own FCM delivery). Throttled inside the repository, so a
     * resume storm sends one request. getOrNull: the binding is Android-app-only, and a test
     * Application without it must not crash on resume.
     */
    private fun markServerActive() {
        val repository: PushTokenRepository = GlobalContext.getOrNull()?.getOrNull() ?: return
        retentionWriteScope.launch {
            runCatching { repository.touchLastActive() }
                .onFailure {
                    if (it is CancellationException) throw it
                    logger.error(PUSH_TAG, "touchLastActive failed: ${it.message}", it)
                }
        }
    }

    /**
     * Process-scoped, NOT [lifecycleScope]: on a back-exit ON_DESTROY follows onStop immediately and
     * would cancel the write before it lands, leaving "last seen" at the resume time. The DataStore
     * write stays off the main thread.
     */
    private fun recordForegroundForComeback(nowMs: Long) {
        retentionWriteScope.launch {
            runCatching { retentionPrefs.recordForeground(nowMs) }
                .onFailure {
                    if (it is CancellationException) throw it
                    logger.error(RETENTION_TAG, "recordForeground failed: ${it.message}", it)
                }
        }
    }

    private companion object {
        const val RETENTION_TAG = "Retention"
        const val PUSH_TAG = "PushToken"
        const val ANALYSIS_TAG = "AnalysisJob"
        const val WIDGET_TAG = "Widget"
        const val STATE_WIDGET_TAP = "desk_widget_tap"
        const val WIDGET_PARAM_DESTINATION = "destination"
        const val TELEGRAM_LINK_HOST = "app.gisti-ai.com"

        /** Outlives any single Activity instance; the writes are tiny and fire-and-forget. */
        val retentionWriteScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        noteLaunchSource(intent)
        // A push deep-link reuses ACTION_OPEN_CHECKLIST for navigation, so distinguish it from a
        // LOCAL reminder tap — otherwise one push tap would inflate reminder_notification_tapped too.
        val isPush = PushAnalytics.isPushIntent(intent)
        // Warm start — NavController is already ready
        extractDeepLinkChecklistId(intent)?.let { id ->
            appNavigator.navigateToChecklistDetail(id)
            if (!isPush) {
                analyticsTracker.event(AnalyticsEvents.Reminder.NOTIFICATION_TAPPED, mapOf(
                    "checklist_id" to id.toString()
                ))
            }
        }
        // Warm start from an analysis-ready notification — its own action, never ACTION_OPEN_CHECKLIST,
        // so it is not counted as reminder_notification_tapped above.
        AnalysisNotificationIntents.jobIdFrom(intent)?.let { jobId ->
            lifecycleScope.launch { openAnalysisResult(jobId) }
        }
        // Warm start from a launcher widget: a screen or a list.
        widgetTap.onNewIntent(DeskWidgetIntents.destinationOf(intent), DeskWidgetIntents.checklistIdOf(intent), DeskWidgetIntents.fillIdOf(intent))
        // Warm start from the ACTION_PROCESS_TEXT selection toolbar.
        extractProcessTextRequest(intent)?.let { request ->
            lifecycleScope.launch { openProcessText(request) }
        }
        // Warm start from a gallery App Link — submit the slug; App.kt's collector re-fires on the
        // distinct value and invokes the create-from-template UseCase.
        submitGalleryDeepLinkIfPresent(intent)
        submitTelegramLinkIfPresent(intent)
        // Warm-start push tap: emit push_opened. Cold vs warm are mutually exclusive per tap
        // (onCreate handles cold, onNewIntent handles warm), so this fires exactly once.
        emitPushOpenedIfPresent(intent)
    }

    /**
     * Emit [AnalyticsEvents.Push.OPENED] when this intent came from an FCM push notification tap.
     * Sibling of the reminder [AnalyticsEvents.Reminder.NOTIFICATION_TAPPED] flow, but keyed off
     * the push metadata extras ([PushAnalytics]) rather than the deep-link action — so it fires for
     * BOTH deep-link (checklist_id) and plain re-engagement pushes.
     */
    private fun emitPushOpenedIfPresent(intent: Intent?) {
        if (intent == null || !PushAnalytics.isPushIntent(intent)) return
        analyticsTracker.event(AnalyticsEvents.Push.OPENED, PushAnalytics.paramsFromIntent(intent))
    }

    private fun extractDeepLinkChecklistId(intent: Intent?): Long? {
        if (intent?.action != ReminderReceiver.ACTION_OPEN_CHECKLIST) return null
        val id = intent.getLongExtra(ReminderReceiver.EXTRA_NAVIGATE_CHECKLIST_ID, -1L)
        return if (id != -1L) id else null
    }

    /**
     * App Links entry for the SEO-gallery deep-link
     * `https://app.gisti-ai.com/?g=create&template={slug}`. The manifest claims the whole
     * `app.gisti-ai.com` host (App Links can't match a query string), so we inspect the query
     * params here: only `g=create` with a non-blank `template` slug is a gallery link. The link is
     * stashed in [PendingGalleryDeepLink] (a StateFlow retained until App.kt's collector mounts), so
     * submitting on cold start in onCreate — before navigation is ready — is enough. Non-matching
     * VIEW intents (or a normal launcher launch) return null and do nothing.
     *
     * utm_* is captured alongside the slug (mirrors the React web app's legacy deep-link parser) so a gallery-sourced create
     * is attributable to its landing page on BOTH platforms. This is the CLICK campaign of an
     * already-installed app — distinct from the Play Install Referrer, which attributes the
     * install itself and is delivered by Play only via the encoded `referrer` param.
     * `getQueryParameter` percent-decodes and never throws on a malformed query.
     */
    private fun submitGalleryDeepLinkIfPresent(intent: Intent?) {
        // Reopened from Recents: the same link again would create a second copy of the list.
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val uri = intent.data ?: return
        if (uri.getQueryParameter("g") != "create") return
        val slug = uri.getQueryParameter("template")?.takeIf { it.isNotBlank() } ?: return
        pendingGalleryDeepLink.submit(
            GalleryDeepLink(
                slug = slug,
                utm = AnalyticsUtm.from { key -> uri.getQueryParameter(key) },
            )
        )
    }

    /**
     * App Link entry for the Telegram bot's sign-in link `https://app.gisti-ai.com/?tg_link=<token>`.
     * The manifest already claims the whole `app.gisti-ai.com` host (see the gallery link above), so
     * no manifest change is needed — the query is inspected here. The token goes to
     * [PendingTelegramLink]; App.kt claims it after Google sign-in.
     */
    private fun submitTelegramLinkIfPresent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.host != TELEGRAM_LINK_HOST) return
        val token = uri.getQueryParameter(TelegramConfig.TG_LINK_QUERY_PARAM)?.trim()
            ?.takeIf { it.isNotEmpty() } ?: return
        pendingTelegramLink.submit(token)
    }

    /**
     * Anything but the icon or recents: a notification, a widget, a share, a link. The Home hints stay away then.
     * A push drawn by the system itself opens the app with the launcher's own intent, hence the second check.
     */
    private fun noteLaunchSource(intent: Intent?) {
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val fromIcon = intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)
        if (!fromIcon || PushAnalytics.isPushIntent(intent)) homeLaunchSession.onExternalLaunch()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        homeLaunchSession.onUserTouch()
    }

    /** With a screen reader on, the finger never reaches [onUserInteraction]: its focus and clicks stand for touches. */
    private fun watchAccessibilityTouches() {
        val delegate = object : View.AccessibilityDelegate() {
            override fun onRequestSendAccessibilityEvent(host: ViewGroup, child: View, event: AccessibilityEvent): Boolean {
                when (event.eventType) {
                    AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED -> homeLaunchSession.onAccessibilityFocus()
                    AccessibilityEvent.TYPE_VIEW_CLICKED -> homeLaunchSession.onUserTouch()
                }
                return super.onRequestSendAccessibilityEvent(host, child, event)
            }
        }
        findViewById<View>(android.R.id.content).setAccessibilityDelegate(delegate)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (debugMenuDetector?.onKeyDown(keyCode) == true) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

private class DebugMenuDetector(
    private val onDebugMenuTriggered: () -> Unit
) {
    private var lastVolumeUpTime: Long = 0
    private var lastVolumeDownTime: Long = 0
    private var sequenceCount: Int = 0
    private var expectingVolumeDown: Boolean = true

    companion object {
        private const val SEQUENCE_TIMEOUT_MS = 500L
        private const val REQUIRED_SEQUENCE_COUNT = 3 // Up-Down-Up or Down-Up-Down
    }

    fun onKeyDown(keyCode: Int): Boolean {
        val currentTime = System.currentTimeMillis()

        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (expectingVolumeDown) {
                    // Starting new sequence or continuing after down
                    if (sequenceCount == 0 || currentTime - lastVolumeDownTime < SEQUENCE_TIMEOUT_MS) {
                        sequenceCount++
                        lastVolumeUpTime = currentTime
                        expectingVolumeDown = true

                        if (sequenceCount >= REQUIRED_SEQUENCE_COUNT) {
                            resetSequence()
                            onDebugMenuTriggered()
                            return true
                        }
                    } else {
                        resetSequence()
                        sequenceCount = 1
                        lastVolumeUpTime = currentTime
                    }
                } else {
                    if (currentTime - lastVolumeDownTime < SEQUENCE_TIMEOUT_MS) {
                        sequenceCount++
                        lastVolumeUpTime = currentTime
                        expectingVolumeDown = true

                        if (sequenceCount >= REQUIRED_SEQUENCE_COUNT) {
                            resetSequence()
                            onDebugMenuTriggered()
                            return true
                        }
                    } else {
                        resetSequence()
                        sequenceCount = 1
                        lastVolumeUpTime = currentTime
                        expectingVolumeDown = true
                    }
                }
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (currentTime - lastVolumeUpTime < SEQUENCE_TIMEOUT_MS && sequenceCount > 0) {
                    sequenceCount++
                    lastVolumeDownTime = currentTime
                    expectingVolumeDown = false

                    if (sequenceCount >= REQUIRED_SEQUENCE_COUNT) {
                        resetSequence()
                        onDebugMenuTriggered()
                        return true
                    }
                } else {
                    resetSequence()
                }
            }
        }
        return false
    }

    private fun resetSequence() {
        sequenceCount = 0
        lastVolumeUpTime = 0
        lastVolumeDownTime = 0
        expectingVolumeDown = true
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    val context = LocalContext.current
    AppContextHolder.init(context)
    App()
}