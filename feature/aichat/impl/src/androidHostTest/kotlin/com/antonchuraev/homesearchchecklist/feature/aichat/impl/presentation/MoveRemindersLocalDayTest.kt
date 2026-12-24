package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatIntent
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.IntentClassification
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RoutingLayer
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/**
 * "Move today's reminders to tomorrow" is about the user's day. India is 5:30 ahead of UTC, so its
 * midnight never coincides with the UTC one and the test does not depend on the hour it runs at.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MoveRemindersLocalDayTest {

    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    private lateinit var previousZone: TimeZone

    @Before
    fun setUp() {
        previousZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        TimeZone.setDefault(previousZone)
    }

    @Test
    fun moveReminders_takesTheUsersDayNotTheUtcOne() = runTest {
        val rig = buildVmRig(
            classification = IntentClassification(
                intent = ChatIntent.MoveReminders,
                confidence = 1f,
                layer = RoutingLayer.Classifier,
                preBuiltToolCall = null,
            ),
        )
        val today = LocalDate.now(zone)

        rig.send("move my reminders to tomorrow")
        // The question reads its strings on a background dispatcher, hence the real clock.
        withContext(Dispatchers.Default) {
            withTimeoutOrNull(10_000L) { rig.viewModel.screenState.first { it.pendingChoice != null } }
        }

        assertEquals(
            listOf(
                ToolCall.MoveAllReminders(
                    fromDayStartMs = startOf(today),
                    fromDayEndMs = startOf(today.plusDays(1)) - 1,
                    toDayStartMs = startOf(today.plusDays(1)),
                ),
            ),
            rig.viewModel.screenState.value.pendingExecuteToolCalls(),
        )
    }

    private fun startOf(day: LocalDate): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()
}
