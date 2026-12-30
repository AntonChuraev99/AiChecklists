package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.PendingRepeatConfig
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The capture dock's repeat starts on a day the rule names. */
class DraftDueRepeatFirstTriggerTest {

    @Test
    fun `a weekdays draft sent on Friday evening is due on Monday`() {
        val draft = TaskDraft(text = "Stand-up").withRepeat(
            PendingRepeatConfig(
                type = RepeatType.WEEKLY,
                weekDays = setOf(1, 2, 3, 4, 5),
                timeHour = 9,
                timeMinute = 0,
            ),
        )

        val outcome = draft.resolveDueOutcome(Instant.parse("2026-12-11T20:00:00Z"), TimeZone.UTC)

        assertEquals(Instant.parse("2026-12-14T09:00:00Z").toEpochMilliseconds(), outcome.repeatFirstTriggerAt)
    }
}
