package com.antonchuraev.homesearchchecklist.csat

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Milestone review requests ride the CSAT review channel. These pin that the two flows stay apart at
 * completion: a milestone logs review_prompt_completed and shows no thanks snackbar, and never emits
 * csat_review_completed. The CSAT-only behaviour is pinned by [CsatViewModelTest].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CsatViewModelMilestoneReviewTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var analytics: Recorder

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        analytics = Recorder()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun milestoneRequest_emitsReviewRequest_andLogsRequested() = runTest {
        val vm = createViewModel()

        assertTrue(vm.requestMilestoneReview(ReviewMilestone.FirstItem))

        assertNotNull(withTimeoutOrNull(1_000L) { vm.reviewRequests.first() }, "the shared launcher must get a request")
        assertEquals(
            AnalyticsEvents.ReviewPrompt.TRIGGER_FIRST_ITEM,
            analytics.paramOf(AnalyticsEvents.ReviewPrompt.REQUESTED, AnalyticsEvents.ReviewPrompt.PARAM_TRIGGER),
        )
    }

    @Test
    fun milestoneCompletion_noThanks_noCsatEvent_logsCompletedLaunched() = runTest {
        val vm = createViewModel()
        vm.requestMilestoneReview(ReviewMilestone.FirstAiReply)

        vm.onIntent(CsatIntent.ReviewComplete(ReviewLaunchOutcome.Launched))
        advanceUntilIdle()

        assertFalse(vm.screenState.value.showFeedbackThanks, "a milestone prompt is not feedback — no thanks snackbar")
        assertFalse(analytics.has(AnalyticsEvents.Csat.REVIEW_COMPLETED), "the CSAT funnel starts at a survey tap")
        assertEquals(
            AnalyticsEvents.ReviewPrompt.TRIGGER_FIRST_AI_REPLY,
            analytics.paramOf(AnalyticsEvents.ReviewPrompt.COMPLETED, AnalyticsEvents.ReviewPrompt.PARAM_TRIGGER),
        )
        assertEquals(
            AnalyticsEvents.ReviewPrompt.OUTCOME_LAUNCHED,
            analytics.paramOf(AnalyticsEvents.ReviewPrompt.COMPLETED, AnalyticsParams.OUTCOME),
        )
        assertEquals(null, analytics.paramOf(AnalyticsEvents.ReviewPrompt.COMPLETED, AnalyticsParams.REASON))
    }

    @Test
    fun milestoneCompletion_notShown_carriesReason() = runTest {
        val vm = createViewModel()
        vm.requestMilestoneReview(ReviewMilestone.FirstVoiceCall)

        vm.onIntent(CsatIntent.ReviewComplete(ReviewLaunchOutcome.Unsupported))
        advanceUntilIdle()

        assertEquals(
            AnalyticsEvents.ReviewPrompt.OUTCOME_NOT_SHOWN,
            analytics.paramOf(AnalyticsEvents.ReviewPrompt.COMPLETED, AnalyticsParams.OUTCOME),
        )
        assertEquals("unsupported", analytics.paramOf(AnalyticsEvents.ReviewPrompt.COMPLETED, AnalyticsParams.REASON))
        assertFalse(vm.screenState.value.showFeedbackThanks)
    }

    @Test
    fun repeatCallbackAfterMilestone_staysACsatRepeatCallback() = runTest {
        val vm = createViewModel()
        vm.requestMilestoneReview(ReviewMilestone.FirstItem)
        vm.onIntent(CsatIntent.ReviewComplete(ReviewLaunchOutcome.Launched))
        vm.onIntent(CsatIntent.ReviewComplete(ReviewLaunchOutcome.Launched))
        advanceUntilIdle()

        assertEquals(1, analytics.count(AnalyticsEvents.ReviewPrompt.COMPLETED), "one completion per request")
        assertEquals("repeat_callback", analytics.paramOf(AnalyticsEvents.Csat.REVIEW_COMPLETED, AnalyticsParams.SOURCE))
        assertFalse(vm.screenState.value.showFeedbackThanks)
    }

    @Test
    fun milestoneRefused_whileCsatSheetIsUp_orAnotherRequestOutstanding() = runTest {
        val vm = createViewModel()
        vm.onIntent(CsatIntent.ForceShow)
        advanceUntilIdle()
        assertFalse(vm.requestMilestoneReview(ReviewMilestone.FirstItem), "the card must not land on the survey")

        vm.onIntent(CsatIntent.Dismiss)
        advanceUntilIdle()
        assertTrue(vm.requestMilestoneReview(ReviewMilestone.FirstItem))
        assertFalse(vm.requestMilestoneReview(ReviewMilestone.FirstVoiceCall), "one review request at a time")
        assertEquals(1, analytics.count(AnalyticsEvents.ReviewPrompt.REQUESTED))
    }

    @Test
    fun loveItWhileMilestoneOutstanding_completionClosesBoth_csatKeepsItsThanks() = runTest {
        val vm = createViewModel()
        vm.requestMilestoneReview(ReviewMilestone.FirstItem)
        vm.onIntent(CsatIntent.ForceShow)
        vm.onIntent(CsatIntent.SelectRating(CsatRating.LoveIt))
        advanceUntilIdle()

        vm.onIntent(CsatIntent.ReviewComplete(ReviewLaunchOutcome.Launched))
        advanceUntilIdle()

        assertEquals(1, analytics.count(AnalyticsEvents.ReviewPrompt.COMPLETED))
        assertEquals("review_launch", analytics.paramOf(AnalyticsEvents.Csat.REVIEW_COMPLETED, AnalyticsParams.SOURCE))
        assertTrue(vm.screenState.value.showFeedbackThanks, "the Love-It tap is still owed its thanks")
    }

    @Test
    fun loveItAfterLauncherTookMilestoneRequest_sendsNoSecondRequest() = runTest {
        val vm = createViewModel()
        vm.requestMilestoneReview(ReviewMilestone.FirstItem)
        // The launcher collects at once in prod and then sits in the network-bound Play call — the
        // milestone element is already OUT of the channel when the user taps Love It.
        assertNotNull(withTimeoutOrNull(1_000L) { vm.reviewRequests.first() })

        vm.onIntent(CsatIntent.ForceShow)
        vm.onIntent(CsatIntent.SelectRating(CsatRating.LoveIt))
        advanceUntilIdle()

        assertEquals(
            null,
            withTimeoutOrNull(200L) { vm.reviewRequests.first() },
            "the outstanding launch closes both — a second element would call Play twice",
        )
        vm.onIntent(CsatIntent.ReviewComplete(ReviewLaunchOutcome.Launched))
        advanceUntilIdle()
        assertEquals("review_launch", analytics.paramOf(AnalyticsEvents.Csat.REVIEW_COMPLETED, AnalyticsParams.SOURCE))
        assertTrue(vm.screenState.value.showFeedbackThanks, "the Love-It tap is still owed its thanks")
    }

    // Same on-disk DataStore setup as CsatViewModelTest (backgroundScope — see its KDoc).
    private fun TestScope.createViewModel(): CsatViewModel {
        val datastore = AppDatastore(
            PreferenceDataStoreFactory.createWithPath(scope = backgroundScope) {
                "build/csat_milestone_test_prefs_${Random.nextLong()}.preferences_pb".toPath()
            },
            testDispatcher,
        )
        return CsatViewModel(
            csatManager = CsatManager(datastore),
            analyticsTracker = analytics,
            milestoneReviewTrigger = MilestoneReviewTrigger(datastore),
        )
    }

    private class Recorder : AnalyticsTracker {
        private val events = mutableListOf<Pair<String, Map<String, Any>>>()
        override fun setUserId(userId: String) = Unit
        override fun setUserProperties(properties: Map<String, Any>) = Unit
        override fun screenView(name: String) = Unit
        override fun event(name: String, params: Map<String, Any>) {
            events += name to params
        }

        fun has(name: String) = events.any { it.first == name }
        fun count(name: String) = events.count { it.first == name }
        fun paramOf(name: String, param: String): Any? = events.lastOrNull { it.first == name }?.second?.get(param)
    }
}
