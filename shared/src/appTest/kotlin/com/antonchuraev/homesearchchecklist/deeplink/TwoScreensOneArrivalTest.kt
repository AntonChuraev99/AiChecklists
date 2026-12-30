package com.antonchuraev.homesearchchecklist.deeplink

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.feature.create.domain.usecase.CreateChecklistFromGalleryTemplateUseCase.Result
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Two instances of the app's screen in one process, both collecting the same holder: a link opened over a
 * running app made one list per instance (emulator, Android 16: 0 → 2 lists, then 2 → 5).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TwoScreensOneArrivalTest {

    private val holder = PendingGalleryDeepLink()
    private val analytics = Events()
    private val lists = mutableListOf<Long>()
    private val opened = mutableListOf<Long>()
    private var onboardingLeft = 0

    /** What App.kt runs in every instance. */
    private fun CoroutineScope.screen(
        visible: CompletableDeferred<Unit> = CompletableDeferred(Unit),
        create: suspend GalleryCreation.() -> Result = { save() },
    ): Job = launch {
        launch {
            holder.handleEach(awaitVisible = visible::await) { link ->
                handleGalleryDeepLink(
                    link = link,
                    pending = holder,
                    analyticsTracker = analytics,
                    createFromGallery = { create() },
                    onCreated = holder::offerList,
                    showNotFoundMessage = {},
                    showErrorMessage = {},
                )
            }
        }
        launch {
            openListsFromGalleryLinks(
                pending = holder,
                awaitScreen = visible::await,
                leaveOnboarding = {
                    onboardingLeft++
                    kotlinx.coroutines.yield()
                },
                openList = { opened += it },
            )
        }
    }

    private suspend fun GalleryCreation.save(): Result {
        kotlinx.coroutines.yield()
        val id = lists.size + 1L
        lists += id
        persisted(id)
        return Result.Created(id)
    }

    @Test
    fun oneLink_twoScreens_oneList_openedOnce() = runTest {
        val screens = List(2) { screen() }
        runCurrent()

        holder.submit(LINK)
        runCurrent()

        assertEquals(1, lists.size, "one link is one list, however many screens are alive")
        assertEquals(listOf(1L), opened)
        assertEquals(1, onboardingLeft)
        assertEquals(1, analytics.count(AnalyticsEvents.Gallery.DEEPLINK_OPENED))
        assertEquals(1, analytics.count(AnalyticsEvents.Checklist.CREATED))

        holder.submit(LINK)
        runCurrent()
        assertEquals(2, lists.size, "an equal link later is a new arrival, not the one already handled")
        screens.forEach(Job::cancel)
    }

    @Test
    fun cancelledMidCreate_theOtherScreenFinishesIt_countedOnce() = runTest {
        val first = screen { awaitCancellation() }
        runCurrent()
        val second = screen()
        holder.submit(LINK)
        runCurrent()
        assertEquals(0, lists.size, "the first one is still at it")

        first.cancel()
        runCurrent()

        assertEquals(1, lists.size)
        assertNull(holder.pending.value)
        assertEquals(1, analytics.count(AnalyticsEvents.Gallery.DEEPLINK_OPENED))
        assertEquals(1, analytics.count(AnalyticsEvents.Checklist.CREATED))
        second.cancel()
    }

    /** Cancelled once the list is saved: the retry would make the second copy. */
    @Test
    fun cancelledAfterTheListIsSaved_noSecondList_andItStillOpens() = runTest {
        val first = screen {
            save()
            awaitCancellation()
        }
        holder.submit(LINK)
        runCurrent()
        first.cancel()
        val second = screen()
        runCurrent()

        assertEquals(1, lists.size)
        assertEquals(listOf(1L), opened)
        assertEquals(1, analytics.count(AnalyticsEvents.Checklist.CREATED))
        assertEquals(0, analytics.count(AnalyticsEvents.Gallery.DEEPLINK_FAILED))
        second.cancel()
    }

    @Test
    fun aHiddenScreen_leavesTheLinkToTheVisibleOne() = runTest {
        val hidden = screen(visible = CompletableDeferred()) { error("must not be asked") }
        runCurrent()
        val visible = screen()
        holder.submit(LINK)
        runCurrent()

        assertEquals(1, lists.size)
        assertEquals(0, analytics.count(AnalyticsEvents.Gallery.DEEPLINK_FAILED))
        hidden.cancel()
        visible.cancel()
    }

    /** The list is saved, its notes are not yet: the first arrival is over, its handler is not. */
    @Test
    fun theSameLinkAgainWhileTheFirstOneIsBeingFinished_isNotLost() = runTest {
        val notes = CompletableDeferred<Unit>()
        val only = screen { save().also { notes.await() } }
        holder.submit(LINK)
        runCurrent()
        assertEquals(1, lists.size)
        assertNull(holder.pending.value)

        holder.submit(LINK)
        runCurrent()
        notes.complete(Unit)
        runCurrent()

        assertEquals(2, lists.size, "the second tap hangs in the holder")
        assertNull(holder.pending.value)
        assertEquals(2, analytics.count(AnalyticsEvents.Gallery.DEEPLINK_OPENED))
        only.cancel()
    }

    private class Events : AnalyticsTracker {
        private val names = mutableListOf<String>()
        override fun setUserId(userId: String) = Unit
        override fun setUserProperties(properties: Map<String, Any>) = Unit
        override fun screenView(name: String) = Unit
        override fun event(name: String, params: Map<String, Any>) {
            names += name
        }

        fun count(name: String) = names.count { it == name }
    }

    private companion object {
        val LINK = GalleryDeepLink("beach-vacation-packing-list")
    }
}
