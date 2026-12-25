package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistItemConverters
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `completedAt` on the fill item (FEATURE_SPEC §11.1, owner decision 1). */
class ChecklistFillItemCompletedAtTest {

    private val t1 = 1_764_000_000_000L
    private val t2 = 1_764_000_060_000L

    private fun unchecked() = ChecklistFillItem(text = "Buy milk", checked = false)

    @Test
    fun uncheckedToChecked_setsCompletedAt() {
        assertEquals(t1, unchecked().withChecked(true, t1).completedAt)
    }

    @Test
    fun checkedToChecked_keepsTheFirstCompletionTime() {
        val first = unchecked().withChecked(true, t1)
        assertEquals(t1, first.withChecked(true, t2).completedAt)
    }

    @Test
    fun uncheck_clearsCompletedAt() {
        val item = unchecked().withChecked(true, t1).withChecked(false, t2)
        assertFalse(item.checked)
        assertNull(item.completedAt)
    }

    @Test
    fun nullAtMillis_aiPrefill_checksWithoutCompletionTime() {
        val item = unchecked().withChecked(true, atMillis = null)
        assertTrue(item.checked)
        assertNull(item.completedAt)
    }

    @Test
    fun legacyCheckedItem_rechecked_staysWithoutCompletionTime() {
        // A row checked by a build that predates the field reads as "done long ago"; a re-sync tick
        // (checked → checked) must not invent a completion time for it.
        val legacy = unchecked().withChecked(true, atMillis = null)
        assertNull(legacy.withChecked(true, t2).completedAt)
    }

    @Test
    fun everyOtherCopyPreservesCompletedAt() {
        val done = unchecked().withChecked(true, t1)
        val att = Attachment(id = "a1", path = "/x", fileName = "x.png", mimeType = "image/png", sizeBytes = 1L, createdAt = 0L)
        val copies = listOf(
            done.withNote("n"),
            done.withWeekday(3),
            done.withText("Buy oat milk"),
            done.withPriority(1),
            done.withReminderAt(t2),
            done.withRepeatRule(ReminderRepeatRule(RepeatType.DAILY), 540, t2),
            done.withRepeatAdvanced(t2, 2),
            done.withReminderCleared(),
            done.withAttachmentAdded(att),
            done.withAttachmentAdded(att).withAttachmentRemoved("a1"),
            done.withAttachments(emptyList()),
            done.withTemplateItemId("tpl-1"),
            done.withReminderFullScreen(true),
            done.withAlarmEnabled(false),
        )
        copies.forEachIndexed { index, copy -> assertEquals(t1, copy.completedAt, "copy #$index dropped completedAt") }
    }

    @Test
    fun tickThenReminderClear_theInboxPath_keepsTheTickTime() {
        // InboxViewModel / ChecklistDetailViewModel: withChecked(true, now) then withReminderCleared().
        val withReminder = unchecked().withReminderAt(t2)
        val ticked = withReminder.withChecked(true, t1).withReminderCleared()
        assertNull(ticked.reminderAt)
        assertEquals(t1, ticked.completedAt)
    }

    @Test
    fun nullCompletedAt_isOmittedFromItemsJson() {
        val json = Json { ignoreUnknownKeys = true }
        val encoded = json.encodeToString(ListSerializer(ChecklistFillItem.serializer()), listOf(unchecked()))
        assertFalse(encoded.contains("completedAt"), encoded)
    }

    @Test
    fun completedAt_roundTripsThroughTheItemsJsonCodec() {
        // The Room column codec — the same Json config the sync layer uses for itemsJson.
        val converters = ChecklistItemConverters()
        val items = listOf(unchecked().withChecked(true, t1), unchecked())
        val encoded = converters.fillItemsToString(items)
        assertTrue(encoded.contains("\"completedAt\":$t1"), encoded)
        val decoded = converters.fillItemsFromString(encoded)
        assertEquals(items, decoded)
        assertEquals(t1, decoded[0].completedAt)
        assertNull(decoded[1].completedAt)
        // Unchecking after the round trip still clears it.
        assertNull(decoded[0].withChecked(false, t2).completedAt)
    }

    @Test
    fun legacyItemsJson_withoutTheKey_decodesToNull() {
        val legacy = """[{"text":"Old","checked":true,"id":"1_1"}]"""
        val decoded = ChecklistItemConverters().fillItemsFromString(legacy)
        assertTrue(decoded.single().checked)
        assertNull(decoded.single().completedAt)
    }

    @Test
    fun completedAt_isTheLastKey() {
        // itemsJson key order follows constructor order; the MCP encoder mirrors it (FEATURE_SPEC §11.3).
        val done = unchecked().withAlarmEnabled(false).withChecked(true, t1)
        val encoded = Json.encodeToString(ChecklistFillItem.serializer(), done)
        assertTrue(encoded.endsWith("\"alarmEnabled\":false,\"completedAt\":$t1}"), encoded)
    }
}
