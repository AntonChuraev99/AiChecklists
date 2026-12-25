package com.antonchuraev.homesearchchecklist.feature.analyze.data.job

import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJob
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobInput
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobOutcome
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobStatus
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobTarget
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisScreenAttachments
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.DeliveryClaimant
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.ReadyDestination
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.StoredFileKind
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeResultHolder
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.ReviewSourceKind
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** A new list that waits for the user: paid for, written nowhere, so nothing may lose it. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ListReviewJobTest {

    private val store = InMemoryAnalysisJobStore()
    private val payloads = InMemoryAnalysisPayloadStore()
    private val photo = AnalysisJobInput.StoredFile(StoredFileKind.PHOTO, "note.jpg", "image/jpeg")
    private val outcome = AnalysisJobOutcome.ListReady(
        suggestedItems = listOf(ChecklistItem(text = "Eggs")),
        suggestedName = "Groceries",
        summary = null,
        hasFolders = false,
    )

    @AfterTest
    fun tearDown() = AnalyzeResultHolder.clear()

    private fun reviewJob(status: AnalysisJobStatus = AnalysisJobStatus.Succeeded(outcome)): AnalysisJob =
        queuedJob("job", input = photo, status = status)
            .copy(target = AnalysisJobTarget.NewChecklist(fromActivationHero = false, review = true))

    private fun TestScope.manager() = AnalysisJobManager(
        store = store,
        payloadStore = payloads,
        launcher = RecordingLauncher(),
        analyticsTracker = RecordingTracker(),
        logger = SilentAppLogger,
        scope = backgroundScope,
        readFileBytes = { null },
        readFileText = { null },
    )

    private fun TestScope.signal(
        manager: AnalysisJobManager,
        saveUnreviewed: suspend (AnalysisJobOutcome.ListReady) -> Boolean = { true },
    ) = AnalysisReadySignalImpl(
        scheduler = manager,
        foregroundMonitor = FakeForeground(),
        attachments = AnalysisScreenAttachments(),
        activationCoordinator = NoOpActivation,
        analyticsTracker = RecordingTracker(),
        notifier = RecordingNotifier(),
        logger = SilentAppLogger,
        scope = backgroundScope,
        defaultFillName = { "Fill" },
        saveUnreviewed = saveUnreviewed,
    )

    @Test
    fun processor_reviewedList_writesNoChecklist_andKeepsThePhoto() = runTest {
        store.put(reviewJob(status = AnalysisJobStatus.Queued(waitingForNetwork = false)))
        payloads.put("job", byteArrayOf(1))
        val repo = ScriptedAnalyzeRepository(successResult())
        val tracker = RecordingTracker()
        AnalysisJobProcessorImpl(
            store = store,
            payloadStore = payloads,
            downscaler = PassThroughImageDownscaler(),
            analyzeRepository = repo,
            findChecklist = { null },
            analyticsTracker = tracker,
            foregroundMonitor = FakeForeground(),
            notifier = RecordingNotifier(),
            logger = SilentAppLogger,
            defaultChecklistName = { "Checklist" },
        ).process("job", isLastAttempt = false)

        assertIs<AnalysisJobOutcome.ListReady>((store.get("job")?.status as AnalysisJobStatus.Succeeded).outcome)
        assertEquals(0, repo.createCount)
        assertEquals(0, tracker.events.count { it.first == AnalyticsEvents.Checklist.CREATED })
        assertEquals(1, tracker.events.count { it.first == AnalyticsEvents.Analyze.COMPLETED })
        assertNotNull(payloads.read("job"), "the review shows the photo")
    }

    @Test
    fun open_handsTheListToTheReview_andKeepsTheJobUntilItIsSaved() = runTest {
        store.put(reviewJob())
        val signal = signal(manager())
        testScheduler.advanceUntilIdle()

        assertEquals(ReadyDestination.ListReview, signal.onOpen("job", DeliveryClaimant.NOTIFICATION))

        assertEquals(ReviewSourceKind.Photo, AnalyzeResultHolder.get()?.reviewSource?.kind)
        assertNotNull(store.get("job"))
    }

    @Test
    fun dismissedSnackbar_savesTheListOnce_thenForgetsTheJob() = runTest {
        store.put(reviewJob())
        val saved = mutableListOf<String>()
        val signal = signal(manager()) { saved += it.suggestedName; true }
        testScheduler.advanceUntilIdle()

        signal.onDismissed("job")
        testScheduler.advanceUntilIdle()

        assertEquals(listOf("Groceries"), saved)
        assertNull(store.get("job"))
    }

    @Test
    fun dismissedSnackbar_listNotSaved_keepsTheJob() = runTest {
        store.put(reviewJob())
        val signal = signal(manager()) { false }
        testScheduler.advanceUntilIdle()

        signal.onDismissed("job")
        testScheduler.advanceUntilIdle()

        assertNotNull(store.get("job"))
    }

    @Test
    fun nextProcess_offersAnUnsavedListAgain_butOnlyOnce() = runTest {
        store.put(reviewJob().copy(deliveredBy = DeliveryClaimant.SCREEN))
        val manager = manager()

        manager.resumePending()
        advanceUntilIdle()
        assertNull(store.get("job")?.deliveredBy)

        // The review is open now; recreating the Activity must not offer it a second time.
        store.update("job") { it.copy(deliveredBy = DeliveryClaimant.SCREEN) }
        manager.resumePending()
        advanceUntilIdle()
        assertEquals(DeliveryClaimant.SCREEN, store.get("job")?.deliveredBy)
    }

    private object NoOpActivation : ActivationCoordinator {
        override val reminderOptInRequests: SharedFlow<Long> = MutableSharedFlow()
        override suspend fun onAiChecklistCreated(checklistId: Long) {}
        override suspend fun onUserChecklistCreated(checklistId: Long) {}
        override suspend fun reportReminderOptInOutcome(granted: Boolean) {}
    }
}
