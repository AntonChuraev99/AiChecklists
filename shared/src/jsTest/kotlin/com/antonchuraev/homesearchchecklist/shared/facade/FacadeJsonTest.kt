package com.antonchuraev.homesearchchecklist.shared.facade

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatChoice
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatMessage
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatRole
import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBannerState
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.PendingChoice
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatSessionState
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class FacadeJsonTest {

    private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content

    @Test
    fun workspaceListsInboxFirstAndDefaultFillFirst() {
        val inbox = Checklist(id = 9, name = "Inbox", items = emptyList(), position = 5, isInbox = true)
        val trip = Checklist(id = 2, name = "Trip", items = emptyList(), position = 0)
        val extra = ChecklistFill(id = 21, checklistId = 2, name = "Second run", items = emptyList(), createdAt = 1)
        val default = ChecklistFill(id = 20, checklistId = 2, name = "Trip", items = emptyList(), createdAt = 5, isDefault = true)

        val json = workspaceJson(listOf(trip to listOf(extra, default), inbox to emptyList()), activeReminderCount = 3)

        assertEquals("3", json.str("activeReminderCount"))

        val lists = json.getValue("checklists").jsonArray.map { it.jsonObject }
        assertEquals(listOf("Inbox", "Trip"), lists.map { it.str("name") })
        assertEquals(listOf("20", "21"), lists[1].getValue("fills").jsonArray.map { it.jsonObject.str("id") })
    }

    @Test
    fun folderRowsAreNotTasksAndATaskTakesItsFolderFromTheTemplate() {
        val folder = ChecklistItem(text = "Documents", checked = false, type = ChecklistNodeType.FOLDER)
        val passport = ChecklistItem(text = "Passport", checked = false, parentId = folder.id)
        val checklist = Checklist(id = 1, name = "Trip", items = listOf(folder, passport), foldersEnabled = true)
        val fill = ChecklistFill(
            id = 10,
            checklistId = 1,
            name = "Trip",
            isDefault = true,
            items = listOf(
                ChecklistFillItem(text = "Documents", checked = false, templateItemId = folder.id),
                ChecklistFillItem(text = "Passport", checked = true, templateItemId = passport.id),
            ),
        )

        val list = checklistJson(checklist, listOf(fill))

        assertEquals(listOf(folder.id), list.getValue("folders").jsonArray.map { it.jsonObject.str("id") })
        val items = list.getValue("fills").jsonArray.single().jsonObject.getValue("items").jsonArray.map { it.jsonObject }
        assertEquals(listOf("Passport"), items.map { it.str("text") })
        assertEquals(folder.id, items.single().str("folderId"))
        assertEquals("true", items.single().str("checked"))
    }

    private fun patchOf(text: String) = Json.parseToJsonElement(text).jsonObject

    private val weekly = ReminderRepeatRule(type = RepeatType.WEEKLY)

    @Test
    fun aPatchThatOnlyTakesAwayIsARemovalEvenWhenSomethingStays() {
        assertEquals(
            ReminderPatch.Remove(oneShot = false, repeat = true),
            reminderPatchOf(patchOf("""{"repeatRule":null}"""), weekly, 5_000L),
        )
        assertEquals(
            ReminderPatch.Remove(oneShot = true, repeat = false),
            reminderPatchOf(patchOf("""{"reminderAt":null}"""), weekly, 5_000L),
        )
        assertEquals(
            ReminderPatch.Remove(oneShot = true, repeat = true),
            reminderPatchOf(patchOf("""{"reminderAt":null,"repeatRule":null}"""), weekly, 5_000L),
        )
    }

    @Test
    fun aPatchWithANewTimeOrRuleSetsAndKeepsTheOtherHalf() {
        assertEquals(ReminderPatch.Set(weekly, 9_000L), reminderPatchOf(patchOf("""{"reminderAt":9000}"""), weekly, 5_000L))
        assertEquals(ReminderPatch.Set(null, 9_000L), reminderPatchOf(patchOf("""{"reminderAt":9000,"repeatRule":null}"""), weekly, 5_000L))
        assertNull(reminderPatchOf(patchOf("""{"text":"x"}"""), weekly, 5_000L))
    }

    /** The date becomes the first occurrence of the repeat: left beside it, the task would remind twice. */
    @Test
    fun aRepeatPutOnADatedTaskReplacesItsDate() {
        val patch = reminderPatchOf(patchOf("""{"repeatRule":{"type":"WEEKLY","interval":1}}"""), null, 5_000L)

        val set = assertIs<ReminderPatch.Set>(patch)
        assertEquals(RepeatType.WEEKLY, set.rule?.type)
        assertNull(set.reminderAt)
    }

    @Test
    fun aRepeatBeginsOnTheDateItReplaces() {
        val friday = 1_767_348_000_000L // 2026-01-02T10:00Z
        val tomorrow = friday - 3 * 86_400_000L
        val dated = ChecklistFillItem(text = "x", checked = false).withReminderAt(friday)
        fun written(rule: ReminderRepeatRule) = dated.withReminderAt(null).withRepeatRule(rule, 600, tomorrow)
        assertEquals(friday, repeatStartOf(dated, written(weekly), TimeZone.UTC))
        assertEquals(friday, repeatStartOf(dated, written(weekly.copy(weekDays = setOf(5))), TimeZone.UTC))
        assertNull(repeatStartOf(dated, written(weekly.copy(weekDays = setOf(1))), TimeZone.UTC), "a Friday is no Monday")
        assertNull(repeatStartOf(dated.withReminderAt(tomorrow - 1), written(weekly), TimeZone.UTC), "the date has passed")
    }

    @Test
    fun repeatRuleSurvivesTheRoundTrip() {
        val rule = ReminderRepeatRule(
            type = RepeatType.WEEKLY,
            interval = 2,
            weekDays = setOf(5, 1),
            endCondition = RepeatEndCondition.AfterCount(4),
            resetChecks = true,
        )

        val json = repeatRuleJson(rule)

        assertEquals("[1,5]", json.getValue("weekDays").toString())
        assertEquals(rule, parseRepeatRule(json))
        assertEquals(
            RepeatEndCondition.UntilDate(1_000),
            parseRepeatRule(Json.parseToJsonElement("""{"type":"DAILY","endCondition":{"kind":"until_date","dateMillis":1000}}"""))?.endCondition,
        )
        assertNull(parseRepeatRule(JsonNull))
        assertFailsWith<IllegalArgumentException> {
            parseRepeatRule(Json.parseToJsonElement("""{"type":"DAILY","endCondition":{"kind":"sometimes"}}"""))
        }
    }

    @Test
    fun pendingChoiceRidesOnTheLatestAssistantMessageAndRatingsAreEchoed() {
        val state = ChatSessionState(
            messages = listOf(
                ChatMessage(id = "a1", role = ChatRole.Assistant, content = "Hi", timestamp = 1),
                ChatMessage(id = "u1", role = ChatRole.User, content = "Make a list", timestamp = 2, costCredits = 1),
                ChatMessage(id = "a2", role = ChatRole.Assistant, content = "Which list?", timestamp = 3),
            ),
            pendingChoice = PendingChoice(ChatChoice(prompt = "Which list?", options = emptyList()), editText = "milk"),
            isProcessing = true,
            outOfCredits = OutOfCreditsBannerState.Free(premiumDailyCredits = 300, lowBalance = false),
        )

        val thread = chatThreadJson(state, mapOf("a1" to ChatRating.Up))

        val messages = thread.getValue("messages").jsonArray.map { it.jsonObject }
        assertEquals(listOf("ASSISTANT", "USER", "ASSISTANT"), messages.map { it.str("role") })
        assertEquals(JsonNull, messages[0].getValue("choice"))
        assertEquals("milk", messages[2].getValue("choice").jsonObject.str("editText"))
        assertEquals("up", messages[0].str("feedback"))
        assertEquals("true", thread.str("isProcessing"))
        assertEquals("""{"kind":"Free","cap":300,"lowBalance":false}""", thread.getValue("outOfCredits").toString())
    }

    @Test
    fun errorsCarryTheStoreErrorKind() {
        assertEquals("""{"kind":"not_found"}""", storeErrorJson(NotFoundException("checklist 4")).toString())
        assertEquals(
            """{"ok":false,"reason":"error","error":{"kind":"unknown","detail":"boom"}}""",
            errorResultJson(IllegalStateException("boom")).toString(),
        )
        assertEquals("""{"ok":false,"reason":"item_limit","limit":100}""", limitJson("item_limit", 100).toString())
    }
}
