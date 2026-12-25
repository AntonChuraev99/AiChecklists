package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.AudioRecorderErrorCodes
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.TranscriptionOutcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** What a dictation leaves in the capture dock, and where the "when" chips put the date. */
@OptIn(ExperimentalCoroutinesApi::class)
class CaptureDictationTest {

    private val answer = CompletableDeferred<TranscriptionOutcome>()
    private val events = mutableListOf<Map<String, Any>>()
    private val viewModel by lazy { CaptureDictationViewModel({ _, _ -> answer.await() }, Analytics(), Logger) }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun aRecordingIsRecognised_andItsWordsComeOut() = runTest {
        viewModel.onPressStarted()
        assertEquals(DictationPhase.Recording, viewModel.phase.value)
        viewModel.onRecorded("/a.m4a", "audio/m4a", "inbox")
        assertEquals(DictationPhase.Transcribing, viewModel.phase.value)
        answer.complete(TranscriptionOutcome.Success(" Call mum "))
        assertEquals(DictationResult.Text("Call mum"), viewModel.results.first())
        assertEquals(DictationPhase.Idle, viewModel.phase.value)
        assertEquals(listOf<Map<String, Any>>(mapOf("source" to "inbox", "outcome" to "text")), events)
    }

    @Test
    fun everyFailureSaysSomething() = runTest {
        viewModel.onRecorded("/a.m4a", "audio/m4a", "inbox")
        answer.complete(TranscriptionOutcome.EmptyTranscript)
        assertIs<DictationResult.Problem>(viewModel.results.first())
        viewModel.onPressStarted()
        viewModel.onRecorderError(AudioRecorderErrorCodes.PERMISSION_DENIED, "inbox")
        assertIs<DictationResult.Problem>(viewModel.results.first())
        assertEquals(DictationPhase.Idle, viewModel.phase.value)
    }

    @Test
    fun aCancelledRecordingLeavesTheMicrophoneReady() {
        viewModel.onPressStarted()
        viewModel.onRecorded(path = null, mimeType = "audio/m4a", surface = "detail")
        assertEquals(DictationPhase.Idle, viewModel.phase.value)
        assertEquals("cancelled", events.single()["outcome"])
    }

    @Test
    fun spokenWordsGoAfterTheTypedOnes() {
        assertEquals("Call mum", joinDictation(" ", "Call mum"))
        assertEquals("Buy milk and bread", joinDictation("Buy milk ", "and bread"))
    }

    /** The dock closed while the words were being recognised; the next one to open is another list's. */
    @Test
    fun wordsWaitForTheirOwnList() = runTest {
        viewModel.onPressStarted(dock = "groceries", listId = 1L, listName = "Groceries")
        viewModel.onRecorded("/a.m4a", "audio/m4a", "detail")
        viewModel.onDockList(dock = "work", listId = 2L, listName = "Work")
        answer.complete(TranscriptionOutcome.Success("Buy bread"))

        val work = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.spoken.takeFor(2L).collect(work::add) }
        assertEquals(emptyList(), work)
        assertEquals(DictationResult.Text("Buy bread", 1L, "Groceries"), viewModel.results.first())
        assertEquals("Buy bread", viewModel.spoken.takeFor(1L).first())
        assertEquals(false, viewModel.spoken.isWaiting(1L), "each word once")
    }

    /** The same dock, its task sent to another project meanwhile: the words belong to that task. */
    @Test
    fun wordsFollowTheTaskOfTheOpenDock() = runTest {
        viewModel.onPressStarted(dock = "inbox", listId = 1L, listName = "Inbox")
        viewModel.onRecorded("/a.m4a", "audio/m4a", "inbox")
        viewModel.onDockList(dock = "inbox", listId = 2L, listName = "Work")
        answer.complete(TranscriptionOutcome.Success("Call Ann"))
        assertEquals("Call Ann", viewModel.spoken.takeFor(2L).first())
    }

    @Test
    fun afterNoonTodaySaysEvening() {
        val tonight = ItemCreateReminderPreset.TONIGHT
        assertEquals(false, saysTonight(tonight, at(25, 11, 59), zone))
        assertEquals(true, saysTonight(tonight, at(25, 12), zone))
        assertEquals(false, saysTonight(ItemCreateReminderPreset.ONE_HOUR, at(25, 19), zone))
    }

    private val zone = TimeZone.UTC
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime(2026, 12, day, hour, minute).toInstant(zone)
    private fun place(repeats: Boolean, day: Int?) =
        captureAnswerPlace(hasAnswer = true, repeats, day?.let { at(it, 9).toEpochMilliseconds() }, at(25, 8), zone)

    @Test
    fun theDateStandsOnTheChipOfItsDay() {
        assertEquals(CaptureAnswerPlace.Today, place(repeats = false, day = 25))
        assertEquals(CaptureAnswerPlace.Tomorrow, place(repeats = false, day = 26))
        assertEquals(CaptureAnswerPlace.Calendar, place(repeats = false, day = 27))
        assertEquals(CaptureAnswerPlace.Calendar, place(repeats = true, day = 25))
        assertEquals(CaptureAnswerPlace.Calendar, place(repeats = false, day = null))
        assertEquals(CaptureAnswerPlace.None, captureAnswerPlace(false, false, null, at(25, 8), zone))
    }

    @Test
    fun todayNeverMeansTomorrow() {
        assertEquals(ItemCreateReminderPreset.TONIGHT, todayPreset(at(25, 12), zone))
        assertEquals(ItemCreateReminderPreset.ONE_HOUR, todayPreset(at(25, 21), zone))
        assertEquals(null, todayPreset(at(25, 23, 30), zone))
    }

    private inner class Analytics : AnalyticsTracker {
        override fun setUserId(userId: String) = Unit
        override fun setUserProperties(properties: Map<String, Any>) = Unit
        override fun screenView(name: String) = Unit
        override fun event(name: String, params: Map<String, Any>) {
            events += params
        }
    }

    private object Logger : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }
}
