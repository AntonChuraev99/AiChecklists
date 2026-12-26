package com.antonchuraev.homesearchchecklist.launch

import android.content.Intent
import android.os.Bundle
import com.antonchuraev.homesearchchecklist.ProcessTextContract
import com.antonchuraev.homesearchchecklist.ProcessTextMode
import com.antonchuraev.homesearchchecklist.awaitAppShell
import com.antonchuraev.homesearchchecklist.awaitShellOrOnboarding
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.onboardingCompletedBySharedText
import com.antonchuraev.homesearchchecklist.core.navigation.api.AddToChecklistPurpose
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.ReadyDestination
import com.antonchuraev.homesearchchecklist.feature.analyze.platform.AnalysisNotificationIntents
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.navigateToReadyDestination
import com.antonchuraev.homesearchchecklist.leaveOnboarding
import com.antonchuraev.homesearchchecklist.notification.ReminderReceiver
import com.antonchuraev.homesearchchecklist.push.PushAnalytics
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * What MainActivity's intent asks to open: the list of a reminder or a push, a finished analysis, a text
 * selected in another app. Cold and warm starts go the same way, each kind through a [LaunchTap] of its own:
 * a text may end onboarding, a list waits for its end.
 *
 * @param claimAnalysis claims the delivery of a finished analysis; null = it was delivered in the app already,
 *   which then simply opens where it was.
 */
internal class LaunchArrivals(
    private val navigator: AppNavigator,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    private val completeOnboarding: suspend () -> Unit,
    private val claimAnalysis: suspend (jobId: String) -> ReadyDestination?,
) {
    private val list = LaunchTap(encode = Long::toString, decode = String::toLongOrNull)
    private val analysis = LaunchTap<String>(encode = { it }, decode = { it })
    private val sharedText = LaunchTap(encode = SharedText::encoded, decode = SharedText::decode)

    fun onCreate(intent: Intent, saved: Bundle?) {
        val restored = saved != null
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        val listId = listIdOf(intent)
        list.onCreate(listId, restored, saved?.getString(STATE_LIST), fromHistory)
        analysis.onCreate(AnalysisNotificationIntents.jobIdFrom(intent), restored, saved?.getString(STATE_ANALYSIS), fromHistory)
        sharedText.onCreate(SharedText.of(intent), restored, saved?.getString(STATE_TEXT), fromHistory)
        if (!restored && !fromHistory && listId != null) reportListTapped(listId)
    }

    fun onNewIntent(intent: Intent) {
        val listId = listIdOf(intent)
        list.onNewIntent(listId)
        analysis.onNewIntent(AnalysisNotificationIntents.jobIdFrom(intent))
        sharedText.onNewIntent(SharedText.of(intent))
        // A push reuses the action of a local reminder: one push tap would inflate the reminders' event too.
        if (listId != null && !PushAnalytics.isPushIntent(intent)) reportListTapped(listId)
    }

    /** What still waits, into the saved instance state. */
    fun save(outState: Bundle) {
        list.toSave()?.let { outState.putString(STATE_LIST, it) }
        analysis.toSave()?.let { outState.putString(STATE_ANALYSIS, it) }
        sharedText.toSave()?.let { outState.putString(STATE_TEXT, it) }
    }

    suspend fun openLists(): Nothing = list.openEach(navigator::awaitAppShell) { navigator.navigateToChecklistDetail(it) }

    /** A claim is given once: a rotation between it and the navigation must not lose the result. */
    suspend fun openAnalyses(): Nothing = analysis.openEach(navigator::awaitAppShell) { jobId ->
        withContext(NonCancellable) { claimAnalysis(jobId)?.let(navigator::navigateToReadyDestination) }
    }

    /**
     * The splash and onboarding end by replacing the stack, so the screen for the text opens after them:
     * the splash is waited for, and onboarding gives way to what the person came with.
     */
    suspend fun openSharedTexts(): Nothing = sharedText.openEach(
        awaitReady = navigator::awaitShellOrOnboarding,
        prepare = {
            navigator.leaveOnboarding(
                report = analytics::onboardingCompletedBySharedText,
                complete = completeOnboarding,
                logger = logger,
            )
        },
        open = { shared, _ -> route(shared) },
    )

    private fun route(shared: SharedText) {
        analytics.event("process_text_entry", mapOf("mode" to shared.mode.name.lowercase()))
        when (shared.mode) {
            ProcessTextMode.CREATE_AI -> navigator.navigateToAnalyzeScreen(initialText = shared.text, fillDefault = false)
            ProcessTextMode.FILL_AI ->
                navigator.navigateToAddToChecklistPicker(text = shared.text, purpose = AddToChecklistPurpose.FILL_AI)
            ProcessTextMode.NEW_CHECKLIST -> navigator.navigateToCreateChecklistScreen(initialText = shared.text)
            ProcessTextMode.ADD_TO_EXISTING -> navigator.navigateToAddToChecklistPicker(shared.text)
        }
    }

    private fun reportListTapped(listId: Long) =
        analytics.event(AnalyticsEvents.Reminder.NOTIFICATION_TAPPED, mapOf("checklist_id" to listId.toString()))

    private fun listIdOf(intent: Intent): Long? {
        if (intent.action != ReminderReceiver.ACTION_OPEN_CHECKLIST) return null
        return intent.getLongExtra(ReminderReceiver.EXTRA_NAVIGATE_CHECKLIST_ID, -1L).takeIf { it != -1L }
    }

    /** A text selected in another app and what to do with it (the selection toolbar's item). */
    private data class SharedText(val text: String, val mode: ProcessTextMode) {

        /** The mode on the first line (it has no line breaks), the text after it. */
        fun encoded(): String = "${mode.name}\n$text"

        companion object {
            fun decode(saved: String): SharedText? {
                val mode = ProcessTextMode.entries.firstOrNull { it.name == saved.substringBefore('\n') } ?: return null
                return SharedText(saved.substringAfter('\n'), mode)
            }

            fun of(intent: Intent): SharedText? {
                if (intent.action != ProcessTextContract.ACTION_PROCESS_TEXT) return null
                val text = intent.getStringExtra(ProcessTextContract.EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: return null
                val mode = intent.getStringExtra(ProcessTextContract.EXTRA_MODE)
                    ?.let { name -> ProcessTextMode.entries.firstOrNull { it.name == name } }
                    ?: ProcessTextMode.CREATE_AI
                return SharedText(text, mode)
            }
        }
    }

    private companion object {
        const val STATE_LIST = "launch_list"
        const val STATE_ANALYSIS = "launch_analysis"
        const val STATE_TEXT = "launch_text"
    }
}
