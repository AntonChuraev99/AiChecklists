package com.antonchuraev.homesearchchecklist

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import com.antonchuraev.homesearchchecklist.attribution.InstallReferrerCapture
import com.antonchuraev.homesearchchecklist.consent.ConsentManager
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppContextHolder
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.PushTokenRepository
import com.antonchuraev.homesearchchecklist.di.appModule
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.paywall.data.PaywallConfig
import com.antonchuraev.homesearchchecklist.feature.paywall.data.RevenueCatInitializer
import com.antonchuraev.homesearchchecklist.notification.ReminderReceiver
import com.antonchuraev.homesearchchecklist.notification.followReminders
import com.antonchuraev.homesearchchecklist.notification.newDays
import com.antonchuraev.homesearchchecklist.notification.rescheduleAllReminders
import com.antonchuraev.homesearchchecklist.notification.takeDownGoneReminders
import com.antonchuraev.homesearchchecklist.push.PushNotificationChannels
import com.antonchuraev.homesearchchecklist.retention.RetentionPrefs
import com.antonchuraev.homesearchchecklist.retention.RetentionPushScheduler
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetAlarm
import com.antonchuraev.homesearchchecklist.widget.refreshLauncherWidgets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin

open class GistiApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        // Initialize AppContextHolder first (required for DI)
        AppContextHolder.init(this)

        // Apply consent defaults BEFORE Firebase Analytics lazy init.
        // Firebase auto-initializes via google-services ContentProvider,
        // but Analytics events are buffered until setConsent is called.
        initConsent()

        // Initialize Koin — subclasses (GistiAndroidApplication in :androidApp) can
        // override startKoinIfNeeded() to add androidApp-specific modules.
        startKoinIfNeeded()

        // Fresh EEA/UK detection for this process (telephony binder IPC, off the main thread) —
        // after Koin so a telephony failure reaches AppLogger/Crashlytics, not logcat only.
        consentManager.startRegionResolution()

        initRevenueCat()

        // Create notification channels (required on Android 8+).
        // Channels MUST exist before any notification is posted — creating them lazily in
        // onMessageReceived would silently drop the first push.
        ReminderReceiver.createNotificationChannel(this)
        PushNotificationChannels.createAll(this)

        // Re-schedule active reminders (survives app updates and process death)
        rescheduleReminders()

        // Take reminders out of the shade once their tasks are done or deleted
        watchGoneReminders()

        // Make sure the server has this install's FCM token. No lastActiveAt here: activity is
        // written from MainActivity's foreground only.
        syncPushTokenOnProcessStart()

        // Sample the notification opt-out state once per start (Android has no channel-disable
        // callback) so we can measure opt-out drift on the promotions channel over time.
        // Offloaded to applicationScope (Dispatchers.IO) — pure telemetry with no first-frame
        // dependency, so it must not run on the cold-start main thread. Channels are created
        // synchronously above, so getNotificationChannel() still resolves inside the coroutine.
        emitPushPermissionState()

        // Capture the Play install referrer (utm_* + gclid) once per install and forward it as
        // Amplitude/Firebase user-properties, so ad-install cohorts are distinguishable from
        // organic (the Amplitude Android SDK has no UTM/referrer autocapture). No-op after the
        // first successful capture.
        captureInstallReferrer()

        // Record this cold start as an activity sample (behavioral timing) and (re)schedule the
        // LOCAL retention auto-pushes (streak-save / overdue / weekly digest). Idempotent — user-set
        // reminders are handled entirely separately in rescheduleReminders() above and are untouched.
        scheduleRetentionPushes()

        // Arm the one-shot D0->D1 come-back nudge the first time the user creates a checklist.
        scheduleComebackOnFirstChecklist()
    }

    /**
     * Observe [ChecklistRepository.checklists] and arm the one-shot come-back nudge on the FIRST
     * genuine empty -> non-empty transition (the user's very first checklist). This is the day-1
     * lever the recurring/overdue/digest pushes structurally cannot reach.
     *
     * Guards:
     *  - Arms at most once per user lifetime ([RetentionPrefs.isComebackArmed]) — surviving process
     *    death: an armed-or-fired come-back is never re-armed, even if the user deletes everything
     *    and creates a new "first" checklist.
     *  - Requires observing the empty state FIRST, so an existing user whose first emission is
     *    already non-empty (had checklists before this shipped) is never nudged.
     *
     * All best-effort — a failure here never affects app start or user reminders.
     */
    private fun scheduleComebackOnFirstChecklist() {
        applicationScope.launch {
            val koin = GlobalContext.getOrNull() ?: return@launch
            val prefs: RetentionPrefs = koin.getOrNull() ?: return@launch
            val repository: ChecklistRepository = koin.getOrNull() ?: return@launch
            val scheduler: RetentionPushScheduler = koin.getOrNull() ?: return@launch
            val analytics: AnalyticsTracker? = koin.getOrNull()
            val logger: AppLogger? = koin.getOrNull()

            // Already armed once (in this or a previous process) — nothing to observe.
            if (prefs.isComebackArmed()) return@launch

            var sawEmpty = false
            // `projects`, NOT `checklists`: this arms the one-shot come-back nudge on the user's
            // FIRST checklist. The v2 arm auto-creates the system Inbox at first launch, which would
            // instantly satisfy "saw empty, then non-empty" and fire a retention push at a user who
            // has created nothing — a user-visible defect and a retention-metric confound between
            // the arms.
            repository.projects.collect { list ->
                when {
                    list.isEmpty() -> sawEmpty = true
                    // First checklist after we saw the empty day-0 state -> arm, then stop observing.
                    sawEmpty -> {
                        val first = list.minByOrNull { it.id } ?: list.first()
                        val armedAt = System.currentTimeMillis()
                        runCatching {
                            val fireAt = scheduler.scheduleComeback(first.id, first.name, armedAt)
                            prefs.markComebackScheduled(first.id, armedAt, fireAt)
                            // Out-of-session: this collector is started from onCreate and lives for
                            // the whole process, including a process woken with no Activity. The
                            // empty→non-empty transition is usually a user creating their first
                            // checklist — but a background FCM wake that pulls the first checklist
                            // down from Firestore reaches this same line with nobody looking at the
                            // screen, and that emit would mint an empty session.
                            analytics?.eventOutOfSession(
                                AnalyticsEvents.Retention.COMEBACK_SCHEDULED,
                                mapOf(
                                    AnalyticsParams.CHECKLIST_ID to first.id.toString(),
                                    AnalyticsParams.DELAY_HOURS to RetentionPushScheduler.COMEBACK_DELAY_HOURS,
                                ),
                            )
                        }.onFailure { logger?.error("Retention", "comeback arm failed: ${it.message}", it) }
                        throw CancellationException("comeback armed")
                    }
                    // Non-empty first emission = existing user -> never nudge; stop observing.
                    else -> throw CancellationException("existing user — no come-back nudge")
                }
            }
        }
    }

    /**
     * (Re)schedule the two retention alarms at the resolved delivery hour, and re-register a
     * still-pending come-back nudge (lost on force-stop; idempotent otherwise). All best-effort: a
     * failure here never affects app start (or user reminders).
     *
     * Deliberately records NO activity sample: onCreate runs on every background process wake
     * (FCM, widget, alarms — including the come-back alarm's own cold start, and the daily alarm,
     * which fires AT the preferred hour and so reinforced its own hour). Activity samples and the
     * come-back "last seen" come only from MainActivity.
     */
    private fun scheduleRetentionPushes() {
        applicationScope.launch {
            val koin = GlobalContext.getOrNull() ?: return@launch
            runCatching {
                koin.get<RetentionPushScheduler>().restoreAll(koin.get<RetentionPrefs>(), System.currentTimeMillis())
            }.onFailure { e ->
                if (e is CancellationException) throw e
                koin.getOrNull<AppLogger>()?.error("Retention", "schedule on start failed: ${e.message}", e)
            }
        }
    }

    /**
     * Mirror the current notification-permission state (app-level toggle + promotions-channel
     * importance, 0 = the user muted "Tips & Offers" alone) into user-properties on EVERY start —
     * segmentable ("how many users have push off") without spending an event — and emit
     * [AnalyticsEvents.Push.PERMISSION_STATE] ONLY when that state changed vs the last-seen
     * snapshot (or on first observation). The event measures opt-out DRIFT (Android has no
     * channel-disable callback, so state is polled on start); one row per change carries the full
     * signal, whereas a per-session emit was pure event-volume noise.
     *
     * Dispatched to [applicationScope] (Dispatchers.IO) so this pure-telemetry sampling never runs
     * on the cold-start main thread. It is called from onCreate() only AFTER the notification
     * channels are created synchronously, so [NotificationManager.getNotificationChannel] still
     * resolves inside the coroutine (the channel writes happen-before the launch). Null-safe
     * against the widget process where the tracker may not be bound.
     */
    private fun emitPushPermissionState() {
        applicationScope.launch {
            val tracker: AnalyticsTracker = GlobalContext.getOrNull()?.getOrNull() ?: return@launch
            val notificationsEnabled =
                NotificationManagerCompat.from(this@GistiApplication).areNotificationsEnabled()
            val promoImportance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                getSystemService(NotificationManager::class.java)
                    ?.getNotificationChannel(PushNotificationChannels.PROMOTIONS_CHANNEL_ID)
                    ?.importance ?: 0
            } else {
                0
            }

            // Current state as user-properties — cheap, segmentable, no per-session event.
            // Out-of-session: onCreate runs on every background process wake (FCM, alarm, widget
            // job), so a plain write here stamps a phantom session_start on each one.
            runCatching {
                tracker.setUserPropertiesOutOfSession(
                    mapOf(
                        AnalyticsParams.NOTIFICATIONS_ENABLED to notificationsEnabled,
                        AnalyticsParams.CHANNEL_IMPORTANCE to promoImportance,
                    ),
                )
            }

            // Emit the event only on a real change (or first observation) — drift, not volume.
            val prefs = getSharedPreferences("push_perm_state", Context.MODE_PRIVATE)
            val keyEnabled = "last_notifications_enabled"
            val keyImportance = "last_promo_importance"
            val changed = !prefs.contains(keyEnabled) ||
                prefs.getBoolean(keyEnabled, false) != notificationsEnabled ||
                prefs.getInt(keyImportance, -1) != promoImportance
            if (!changed) return@launch
            prefs.edit()
                .putBoolean(keyEnabled, notificationsEnabled)
                .putInt(keyImportance, promoImportance)
                .apply()

            runCatching {
                // Out-of-session — app-start telemetry, emitted with or without an Activity.
                tracker.eventOutOfSession(
                    AnalyticsEvents.Push.PERMISSION_STATE,
                    mapOf(
                        AnalyticsParams.NOTIFICATIONS_ENABLED to notificationsEnabled,
                        AnalyticsParams.CHANNEL to PushNotificationChannels.DATA_CHANNEL_PROMO,
                        AnalyticsParams.CHANNEL_IMPORTANCE to promoImportance,
                    ),
                )
            }.onFailure { e ->
                GlobalContext.getOrNull()?.getOrNull<AppLogger>()
                    ?.warning("PushFcm", "permission_state emit failed: ${e.message}")
            }
        }
    }

    /**
     * Read the Google Play install referrer once per install and forward the campaign params
     * (utm_source/medium/campaign/content/term + gclid) as analytics user-properties.
     *
     * Dispatched to [applicationScope] (Dispatchers.IO) so the SharedPreferences disk read that
     * gates the one-shot never runs on the cold-start main thread. Requires Koin started AND
     * Amplitude initialized — both happen inside startKoinIfNeeded() (called earlier in onCreate),
     * so the [AnalyticsTracker] resolved here already batches into Amplitude. Null-safe against the
     * widget process where the tracker may not be bound. All best-effort — failure never affects
     * app start. See [InstallReferrerCapture] for the retry/one-shot semantics.
     */
    private fun captureInstallReferrer() {
        applicationScope.launch {
            val koin = GlobalContext.getOrNull() ?: return@launch
            val tracker: AnalyticsTracker = koin.getOrNull() ?: return@launch
            val logger: AppLogger? = koin.getOrNull()
            runCatching {
                InstallReferrerCapture(applicationContext, tracker, logger).capture()
            }.onFailure { e ->
                logger?.warning("InstallReferrer", "capture dispatch failed: ${e.message}")
            }
        }
    }

    /**
     * Initialize and start Koin with the base appModule.
     *
     * Override in subclasses (e.g. GistiAndroidApplication in :androidApp) to
     * provide additional modules that depend on androidApp-specific bindings
     * (widget, reminder scheduler) or to change startKoin parameters.
     *
     * Default implementation loads only appModule — suitable for widget process,
     * test overrides, or standalone library usage.
     */
    protected open fun startKoinIfNeeded() {
        val koinAlreadyStarted = GlobalContext.getOrNull() != null
        if (!koinAlreadyStarted) {
            startKoin {
                // Allow definition overrides so instrumented tests (TestApplication)
                // can swap PaywallRepository -> FakePaywallRepository for screenshot harness.
                // Production code never overrides bindings.
                allowOverride(true)
                androidLogger()
                androidContext(this@GistiApplication)
                modules(appModule)
            }
            android.util.Log.d("Koin", "startKoin called from GistiApplication.onCreate")
        } else {
            android.util.Log.d("Koin", "startKoin skipped — already started (probably by widget)")
        }
    }

    private fun rescheduleReminders() {
        applicationScope.launch {
            val koin = GlobalContext.getOrNull() ?: return@launch
            followReminders(
                koin = koin,
                days = newDays(applicationContext),
                // On its own: drawing takes its time, and the alarms must not wait for it.
                onReopened = { applicationScope.launch { refreshLauncherWidgets(applicationContext, koin.getOrNull()) } },
            ) {
                // The items' too: taking the exact alarm permission away cancels them and kills the process.
                val items = rescheduleAllReminders(koin)
                if (koin.getOrNull<ChecklistReminderScheduler>()?.canScheduleExactAlarms() == false) {
                    DeskWidgetAlarm.startedWithoutExactAlarms(applicationContext, items.mapNotNull { if (it.repeatRule != null) it.repeatNextAt else it.reminderAt })
                }
            }
        }
    }

    private fun watchGoneReminders() {
        applicationScope.launch {
            val koin = GlobalContext.getOrNull() ?: return@launch
            val checklists: ChecklistDao = koin.getOrNull() ?: return@launch
            val fills: ChecklistFillDao = koin.getOrNull() ?: return@launch
            takeDownGoneReminders(applicationContext, checklists, fills, koin.getOrNull())
        }
    }

    /**
     * On every process start, make sure the server has this install's FCM token — WITHOUT moving
     * `lastActiveAt`. onCreate runs on every background wake (the FCM delivery of a promo, the
     * retry worker, widget, alarms), and writing activity here made every delivered promo look
     * answered, so the server's "pushes without a reaction" stop and dormancy window never fired.
     * Activity is written only by MainActivity's foreground ([PushTokenRepository.touchLastActive]).
     *
     * [PushTokenRepository.syncTokenOnProcessStart] sends `mark_active = false` and only when the
     * server has not confirmed this user/token pair yet (a token minted before `user_id` was ready,
     * a converged `user_id`), so a background wake normally sends no request at all — and a cold
     * foreground start does not duplicate the foreground write.
     *
     * No-ops gracefully when `user_id` is not ready (the repository logs a warning). A failed token
     * fetch (typically `FIS_AUTH_ERROR`) is NOT covered by onNewToken — a device stuck there never
     * gets a token to rotate — so the repository hands it to the bounded
     * [com.antonchuraev.homesearchchecklist.push.PushTokenRetryWorker] chain (one non-fatal on
     * exhaustion, then a cooldown before a new chain).
     */
    private fun syncPushTokenOnProcessStart() {
        applicationScope.launch {
            val repository: PushTokenRepository =
                GlobalContext.getOrNull()?.getOrNull() ?: return@launch
            repository.syncTokenOnProcessStart()
        }
    }

    /**
     * Apply consent defaults synchronously.
     * Uses SharedPreferences (not DataStore) for instant synchronous read.
     * The EEA/UK region check (telephony binder IPC) is never done here: the decision uses the
     * region cached by the previous process (none → DENIED); the fresh per-process detection is
     * started by [ConsentManager.startRegionResolution] after Koin.
     */
    private fun initConsent() {
        consentManager = ConsentManager(this, applicationScope)
        consentManager.applyConsentDefaults()
    }

    /**
     * Initialize RevenueCat for subscription management.
     * Open so that test Application subclass can skip it to avoid
     * creating fake anonymous users in RevenueCat dashboard.
     */
    protected open fun initRevenueCat() {
        RevenueCatInitializer.initialize(
            apiKey = PaywallConfig.ANDROID_API_KEY,
            isDebug = AppBuildConfig.isDebug
        )
    }

    companion object {
        lateinit var consentManager: ConsentManager
            private set
    }
}
