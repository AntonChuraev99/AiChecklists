package com.antonchuraev.homesearchchecklist.launch

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.snapshots.Snapshot
import com.antonchuraev.homesearchchecklist.ProcessTextContract
import com.antonchuraev.homesearchchecklist.ProcessTextMode
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavRoute
import com.antonchuraev.homesearchchecklist.core.navigation.impl.AppNavigatorImpl
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.ReadyDestination
import com.antonchuraev.homesearchchecklist.feature.analyze.platform.AnalysisNotificationIntents
import com.antonchuraev.homesearchchecklist.notification.ReminderReceiver
import com.antonchuraev.homesearchchecklist.push.PushAnalytics
import com.antonchuraev.homesearchchecklist.telegram.RecordingTelegramAnalytics
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A tap on a notification and a text from another app, from the intent MainActivity gets to the real back stack
 * that the splash and onboarding replace on their way.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LaunchArrivalsTest {

    /** One per process: it outlives every activity below. Starts with the splash on it. */
    private val navigator = AppNavigatorImpl()
    private val analytics = RecordingTelegramAnalytics()
    private val logger = object : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = throw AssertionError(message, throwable)
    }
    private var completeOnboarding: suspend () -> Unit = {}
    private val unclaimed = mutableSetOf("job")
    private var claimEnds = CompletableDeferred(Unit)

    private inner class Screen(private val scope: TestScope, private val intent: Intent, saved: Bundle?) {
        private val arrivals = LaunchArrivals(
            navigator, analytics, logger, { completeOnboarding() },
            claimAnalysis = { jobId ->
                val won = unclaimed.remove(jobId)
                claimEnds.await()
                if (won) ReadyDestination.ChecklistDetail(READY_LIST) else null
            },
        ).also { it.onCreate(intent, saved) }

        private val composition: List<Job> = listOf<suspend () -> Unit>(
            { arrivals.openLists() }, { arrivals.openAnalyses() }, { arrivals.openSharedTexts() },
        ).map { scope.backgroundScope.launch { it() } }.also { scope.settle() }

        fun rotated(): Screen {
            val state = Bundle().also(arrivals::save)
            composition.forEach(Job::cancel)
            scope.settle()
            // Android gives the new instance the very same launch intent.
            return Screen(scope, intent, state)
        }

        fun onNewIntent(intent: Intent) {
            arrivals.onNewIntent(intent)
            scope.settle()
        }
    }

    private fun TestScope.launched(intent: Intent) = Screen(this, intent, saved = null)

    /** Twice: snapshotFlow needs the stack writes published in between. */
    private fun TestScope.settle() = repeat(2) {
        runCurrent()
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    private fun TestScope.splashEnds() {
        navigator.navigateToMainScreen(clearBackStack = true)
        settle()
    }

    private fun top() = navigator.backStack.last()

    private fun reminder(listId: Long) = Intent(ReminderReceiver.ACTION_OPEN_CHECKLIST)
        .putExtra(ReminderReceiver.EXTRA_NAVIGATE_CHECKLIST_ID, listId)

    private fun ready() = Intent(AnalysisNotificationIntents.ACTION_OPEN_ANALYSIS_RESULT)
        .putExtra(AnalysisNotificationIntents.EXTRA_ANALYSIS_JOB_ID, "job")

    private fun text(text: String, mode: ProcessTextMode = ProcessTextMode.NEW_CHECKLIST) = Intent(ProcessTextContract.ACTION_PROCESS_TEXT)
        .putExtra(ProcessTextContract.EXTRA_TEXT, text)
        .putExtra(ProcessTextContract.EXTRA_MODE, mode.name)

    private fun createdFrom() = (top() as? AppNavRoute.CreateChecklistRoute.CreateChecklist)?.initialText

    // ── A reminder ─────────────────────────────────────────────────────────────

    @Test
    fun aReminderInAnUnloadedAppOpensItsList() = runTest {
        launched(reminder(7))
        assertEquals(listOf<Any>(AppNavRoute.Splash), navigator.backStack.toList(), "the splash would wipe it")
        splashEnds()
        assertEquals(listOf<Any>(AppNavRoute.Main, AppNavRoute.ChecklistDetail(7)), navigator.backStack.toList())
        assertEquals("7", analytics.params("reminder_notification_tapped").single()["checklist_id"])
    }

    @Test
    fun aReminderWaitsForTheEndOfOnboarding() = runTest {
        val screen = launched(reminder(7))
        navigator.navigateToWelcomeOnboarding()
        settle()
        assertEquals(listOf<Any>(AppNavRoute.WelcomeOnboarding), navigator.backStack.toList(), "not over onboarding")
        screen.rotated()
        assertEquals(listOf<Any>(AppNavRoute.WelcomeOnboarding), navigator.backStack.toList())
        splashEnds()
        assertEquals(AppNavRoute.ChecklistDetail(7), top())
    }

    @Test
    fun aRotationDoesNotOpenTheListAgain() = runTest {
        val screen = launched(reminder(7))
        splashEnds()
        navigator.onBack()
        screen.rotated()
        assertEquals(listOf<Any>(AppNavRoute.Main), navigator.backStack.toList())
        assertEquals(1, analytics.count("reminder_notification_tapped"))
    }

    @Test
    fun aRotationOnTheSplashKeepsTheList() = runTest {
        launched(reminder(7)).rotated().rotated()
        splashEnds()
        assertEquals(listOf<Any>(AppNavRoute.Main, AppNavRoute.ChecklistDetail(7)), navigator.backStack.toList())
        assertEquals(1, analytics.count("reminder_notification_tapped"))
    }

    @Test
    fun aReturnFromRecentsIsNotATap() = runTest {
        launched(reminder(7).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        splashEnds()
        assertEquals(listOf<Any>(AppNavRoute.Main), navigator.backStack.toList())
    }

    @Test
    fun aReminderOverARunningAppOpensAtOnce_aPushIsNotCountedAsOne() = runTest {
        val screen = launched(Intent(Intent.ACTION_MAIN))
        splashEnds()
        screen.onNewIntent(reminder(7))
        assertEquals(AppNavRoute.ChecklistDetail(7), top())
        screen.onNewIntent(reminder(8).putExtra(PushAnalytics.EXTRA_CAMPAIGN_ID, "c"))
        assertEquals(AppNavRoute.ChecklistDetail(8), top())
        assertEquals(1, analytics.count("reminder_notification_tapped"))
    }

    // ── "Your checklist is ready" ──────────────────────────────────────────────

    @Test
    fun aReadyListInAnUnloadedAppOpens_onceOverARotation() = runTest {
        val screen = launched(ready()).rotated()
        assertEquals(setOf("job"), unclaimed, "claimed on the splash it would be lost with the screen")
        splashEnds()
        assertEquals(AppNavRoute.ChecklistDetail(READY_LIST), top())
        navigator.onBack()
        screen.rotated()
        assertEquals(AppNavRoute.Main, top())
    }

    /** The claim is given once: the next screen would get "already delivered". */
    @Test
    fun aRotationDuringTheClaimDoesNotLoseTheReadyList() = runTest {
        claimEnds = CompletableDeferred()
        val screen = launched(ready())
        splashEnds()
        screen.rotated()
        claimEnds.complete(Unit)
        settle()
        assertEquals(listOf<Any>(AppNavRoute.Main, AppNavRoute.ChecklistDetail(READY_LIST)), navigator.backStack.toList())
    }

    // ── A text from another app ────────────────────────────────────────────────

    @Test
    fun aRotationOnTheSplashKeepsTheText() = runTest {
        val screen = launched(text("Milk\nBread")).rotated()
        splashEnds()
        assertEquals("Milk\nBread", createdFrom())
        navigator.onBack()
        screen.rotated()
        assertEquals(AppNavRoute.Main, top(), "it has had its screen")
    }

    @Test
    fun aRotationWhileOnboardingIsBeingCompletedKeepsTheText() = runTest {
        completeOnboarding = { CompletableDeferred<Unit>().await() }
        val screen = launched(text("Milk"))
        navigator.navigateToWelcomeOnboarding()
        settle()
        completeOnboarding = {}
        screen.rotated()
        assertEquals("Milk", createdFrom())
        assertEquals(1, analytics.count("onboarding_completed"))
    }

    private companion object {
        const val READY_LIST = 5L
    }
}
