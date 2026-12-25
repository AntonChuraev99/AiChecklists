package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the due tiles of the item sheet offer and which one is chosen. */
class DueTilesTest {

    private val zone = TimeZone.of("Europe/Berlin")
    private val task = ChecklistFillItem(text = "Call the plumber", checked = false)

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime(2026, 12, day, hour, minute).toInstant(zone)
    private fun ms(day: Int, hour: Int, minute: Int = 0) = at(day, hour, minute).toEpochMilliseconds()

    @Test
    fun aTaskWithoutADateIsOfferedFourTimesAndNoneIsChosen() {
        assertEquals(
            listOf(
                DueTile(DueTileId.TODAY, ms(24, 11, 15), selected = false),
                DueTile(DueTileId.TONIGHT, ms(24, 18), selected = false),
                DueTile(DueTileId.TOMORROW, ms(25, 9), selected = false),
                DueTile(DueTileId.PICK, null, selected = false),
            ),
            dueTiles(task, at(24, 10, 7), zone),
        )
    }

    /** At 17:30 "in an hour" is past the evening tile; at 18:00 the evening itself is gone; at 23:30 today is. */
    @Test
    fun aTimeAlreadyGoneIsNotOffered() {
        assertEquals(listOf(DueTileId.TONIGHT, DueTileId.TOMORROW, DueTileId.PICK), ids(at(24, 17, 30)))
        assertEquals(listOf(DueTileId.TODAY, DueTileId.TOMORROW, DueTileId.PICK), ids(at(24, 18)))
        assertEquals(listOf(DueTileId.TOMORROW, DueTileId.PICK), ids(at(24, 23, 30)))
    }

    @Test
    fun theTasksOwnDateChoosesItsTileAndShowsItsTime() {
        val now = at(24, 10)
        assertEquals(DueTile(DueTileId.TODAY, ms(24, 17), true), chosen(ms(24, 17), now))
        assertEquals(DueTile(DueTileId.TONIGHT, ms(24, 18), true), chosen(ms(24, 18), now))
        assertEquals(DueTile(DueTileId.TODAY, ms(24, 20), true), chosen(ms(24, 20), now))
        assertEquals(DueTile(DueTileId.TOMORROW, ms(25, 14, 30), true), chosen(ms(25, 14, 30), now))
        assertEquals(DueTile(DueTileId.PICK, ms(29, 8), true), chosen(ms(29, 8), now))
    }

    @Test
    fun anOverdueOrDoneTaskHasNoTileChosen() {
        val now = at(24, 10)
        assertEquals(0, dueTiles(task.withReminderAt(ms(24, 9)), now, zone).count { it.selected })
        assertEquals(0, dueTiles(task.withReminderAt(ms(20, 9)), now, zone).count { it.selected })
        assertEquals(0, dueTiles(task.withReminderAt(ms(24, 17)).withChecked(true, 1L), now, zone).count { it.selected })
    }

    @Test
    fun aRepeatingTaskHasNoTilesToDropItsSeriesWith() {
        val weekly = task.withRepeatRule(ReminderRepeatRule(type = RepeatType.WEEKLY, interval = 1), 9 * 60, ms(28, 9))
        assertEquals(emptyList(), dueTiles(weekly, at(24, 10), zone))
    }

    private fun ids(now: kotlin.time.Instant) = dueTiles(task, now, zone).map { it.id }

    private fun chosen(due: Long, now: kotlin.time.Instant): DueTile =
        dueTiles(task.withReminderAt(due), now, zone).single { it.selected }
}
