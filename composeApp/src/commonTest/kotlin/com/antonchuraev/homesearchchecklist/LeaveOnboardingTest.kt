package com.antonchuraev.homesearchchecklist

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.onboardingCompletedBySharedText
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavRoute
import com.antonchuraev.homesearchchecklist.core.navigation.impl.AppNavigatorImpl
import com.antonchuraev.homesearchchecklist.telegram.RecordingTelegramAnalytics
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** [leaveOnboarding]: a text sent from another app while the first screen is up gets its own screen, not that one. */
class LeaveOnboardingTest {

    private val errors = mutableListOf<String>()
    private val logger = object : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {
            errors += message
        }
    }
    private val analytics = RecordingTelegramAnalytics()

    @Test
    fun onboardingOnScreen_isCompleted_andTheActionOpensOverHome() = runTest {
        val navigator = AppNavigatorImpl()
        navigator.navigateToWelcomeOnboarding()
        var completed = 0

        navigator.leaveOnboarding(analytics::onboardingCompletedBySharedText, { completed++ }, logger)
        navigator.navigateToAnalyzeScreen(initialText = "Milk")

        assertEquals(1, completed)
        assertTrue(navigator.backStack.none { it is AppNavRoute.WelcomeOnboarding }, "Back must not return to onboarding")
        assertEquals("Milk", (navigator.backStack.last() as AppNavRoute.Analyze).initialText)
        val params = analytics.params("onboarding_completed").single()
        assertEquals("shared_text", params[AnalyticsParams.SEED])
        assertEquals("false", params[AnalyticsParams.CHECKLIST_CREATED])
    }

    @Test
    fun completionFails_theActionStillOpens() = runTest {
        val navigator = AppNavigatorImpl()
        navigator.navigateToWelcomeOnboarding()

        navigator.leaveOnboarding({}, { error("disk is full") }, logger)

        assertTrue(navigator.backStack.none { it is AppNavRoute.WelcomeOnboarding })
        assertEquals(1, errors.size)
    }

    @Test
    fun noOnboarding_nothingChanges() = runTest {
        val navigator = AppNavigatorImpl()
        navigator.navigateToMainScreen(clearBackStack = true)
        navigator.navigateToSettings()
        val before = navigator.backStack.toList()

        navigator.leaveOnboarding(analytics::onboardingCompletedBySharedText, { error("must not run") }, logger)

        assertEquals(before, navigator.backStack.toList())
        assertTrue(analytics.events.isEmpty())
        assertTrue(errors.isEmpty())
    }
}
