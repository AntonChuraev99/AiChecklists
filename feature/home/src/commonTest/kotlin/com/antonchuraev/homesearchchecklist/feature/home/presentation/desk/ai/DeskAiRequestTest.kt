package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.resizeSizes
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** From the desk to the request and back: aliases out, real ids in (ai-widget FEATURE_SPEC §6.1, §6.6), and the saved form. */
class DeskAiRequestTest {

    private val flight = open("Flight", "2026-12-30T08:00")
    private val travel = list(7001, "Travel", flight, open("Visa", "2026-12-20T08:00"), open("Book hotel"), ticked("Pay", "2026-12-01T08:00"), updatedAt = 1)
    private val books = list(7002, "Books", open("Dune"), updatedAt = 2)

    @Test
    fun aBuild_carriesNamesAndCounts_butNoRealId() {
        val request = request(listOf(travel, books))
        val body = body(request)
        assertEquals("build", body.text("action"))
        assertEquals(TODAY, body.text("today"))
        val lists = body.getValue("lists").jsonArray.map { it.jsonObject }
        assertEquals(listOf("Books", "Travel"), lists.map { it.text("name") }, "the latest first")
        assertEquals(listOf("3", "1", "2"), listOf("open", "done", "dated").map { lists[1].text(it) })
        val dated = body.getValue("dated_items").jsonArray.map { it.jsonObject }
        assertEquals(listOf("Flight" to "2026-12-30"), dated.map { it.text("title") to it.text("date") }, "a past date cannot be counted down to")

        assertEquals(mapOf("l1" to 7002L, "l2" to 7001L), request.keys.lists)
        assertEquals(mapOf("i1" to flight.id), request.keys.items)
        assertFalse(listOf("7001", "7002", flight.id, "Dune", "Book hotel").any { it in request.job.body })
    }

    /** Cut away, the list of the widget could not come back in the answer. */
    @Test
    fun theLimitsHold_andTheListOfAnEditedWidgetIsAlwaysThere() {
        val many = (1L..60L).map { list(it, "List $it", updatedAt = it) }
        assertEquals(DESK_AI_LISTS_MAX, body(request(many)).getValue("lists").jsonArray.size)

        val oldest = widget(binding = DeskTileBinding.Checklist(1))
        val edit = request(many, current = oldest)
        assertEquals("edit", body(edit).text("action"))
        assertEquals(1L, edit.keys.lists[body(edit).text("list")])

        val dates = list(1, "A", *Array(30) { open("t$it", "2026-12-30T08:00") })
        assertEquals(DESK_AI_DATED_ITEMS_MAX, body(request(listOf(dates))).getValue("dated_items").jsonArray.size)
    }

    @Test
    fun anEdit_sendsTheTargetAsAnAlias_andNoIdOfTheRecipe() {
        val current = widget(
            recipe(DeskAiMeasure.Countdown, target = DeskAiTarget.Item(flight.id), source = DeskAiSource.List), DeskTileBinding.Checklist(7001),
        )
        val recipe = body(request(listOf(travel), current = current)).getValue("recipe").jsonObject
        assertEquals("i1", recipe.getValue("target").jsonObject.text("itemId"))
        assertNull(recipe["id"])
    }

    @Test
    fun theWish_isCleaned_andCutByCodePoints() {
        assertEquals("", deskAiPrompt(" \n\t "))
        val emoji = "\uD83D\uDCDA"
        assertEquals(emoji.repeat(300), deskAiPrompt(emoji.repeat(301)))
        assertEquals(emoji.repeat(2), (emoji.repeat(2) + "abc").takeCodePoints(2))
    }

    @Test
    fun afterRegistering_onlyTheWalletChanges() {
        val job = request(listOf(travel)).job
        val again = job.forWallet("u2")
        assertEquals("u2" to job.requestId, again.userId to again.requestId)
        assertEquals("u2", Json.parseToJsonElement(again.body).jsonObject.text("user_id"))
        assertEquals(Json.parseToJsonElement(job.body).jsonObject - "user_id", Json.parseToJsonElement(again.body).jsonObject - "user_id")
        assertEquals("books this year", again.prompt())
    }

    // ── The answer ───────────────────────────────────────────────────────────

    @Test
    fun anAnswer_getsRealIds() {
        val keys = DeskAiAnswerKeys(TODAY, lists = mapOf("l2" to 7001L), items = mapOf("i1" to "real-item"))
        val answer = answer("countdown", "calendar", target = """{"type":"item","itemId":"i1"}""", list = "l2")
        val widget = assertIs<DeskAiOutcome.Widget>(readDeskAiAnswer(answer, keys, current = null) { "w_new" }).widget
        assertEquals(DeskAiTarget.Item("real-item"), widget.recipe.target)
        assertEquals(DeskTileBinding.Checklist(7001), widget.binding)
        assertEquals("w_new", widget.recipe.id)

        assertIs<DeskAiOutcome.Invalid>(readDeskAiAnswer(answer, keys.copy(lists = emptyMap()), current = null) { "w_new" }, "a list that was not in the request")
    }

    @Test
    fun anEdit_keepsTheIdTheSizeAndTheFill() {
        val current = widget(binding = DeskTileBinding.Checklist(7001, fillId = 5)).copy(size = DeskTileSize.Large)
        val keys = DeskAiAnswerKeys(TODAY, lists = mapOf("l1" to 7001L, "l2" to 7002L))
        fun edited(list: String) = assertIs<DeskAiOutcome.Widget>(readDeskAiAnswer(answer("done", "jar", list = list), keys, current) { "w_new" }).widget
        assertEquals(current.recipe.id, edited("l1").recipe.id)
        assertEquals(DeskTileSize.Large, edited("l1").size)
        assertEquals(DeskTileBinding.Checklist(7001, fillId = 5), edited("l1").binding)
        assertEquals(DeskTileBinding.Checklist(7002), edited("l2").binding, "another list has other fills")
    }

    @Test
    fun aNewWidget_doesNotRepeatTheColourOfItsNeighbours() {
        fun tile(order: Int, accent: DeskAiAccent?) =
            DeskPlacement(order.toLong(), DeskTileKind.AiWidget, DeskTileSize.Square, order, recipe = accent?.let { recipe(DeskAiMeasure.Done, accent = it) })
        val desk = listOf(tile(0, DeskAiAccent.Pink), tile(1, DeskAiAccent.Blue), tile(2, DeskAiAccent.Green))
        assertEquals(DeskAiAccent.Peach, DeskAiAccent.Blue.apartFrom(desk), "blue and green are taken")
        assertEquals(DeskAiAccent.Pink, DeskAiAccent.Pink.apartFrom(desk), "too far away to matter")
        assertEquals(DeskAiAccent.Blue, DeskAiAccent.Blue.apartFrom(listOf(tile(0, null))))
    }

    @Test
    fun aTileThisBuildCannotRead_offersNoSize() {
        val unreadable = DeskPlacement(1, DeskTileKind.AiWidget, DeskTileSize.Square, 0)
        assertEquals(emptyList(), unreadable.resizeSizes)
        assertEquals(DeskTileKind.AiWidget.sizes, unreadable.copy(recipe = recipe(DeskAiMeasure.Done)).resizeSizes)
        assertEquals(DeskTileKind.Projects.sizes, unreadable.copy(kind = DeskTileKind.Projects).resizeSizes)
    }

    // ── The saved form ───────────────────────────────────────────────────────

    @Test
    fun theSavedState_survivesTheRoundTrip() {
        val keys = DeskAiAnswerKeys(TODAY, mapOf("l1" to 7001L), mapOf("i1" to "item"))
        val job = DeskAiJob("r1", DeskAiJobKind.Edit, "u1", """{"prompt":"с \"кавычками\""}""")
        val drafts = listOf(
            DeskAiDraft("книги", "u1"),
            DeskAiDraft(
                "p", "u1", job, keys, jobStartedAt = NOW, reported = true, widget = widget(binding = DeskTileBinding.Checklist(7001, 5)),
                previous = widget().copy(newListName = "New", needsDate = true),
                problem = DeskAiDraftProblem.Failed(DeskAiFailure.Offline, null), editingTileId = 3, edits = 2, restyled = true,
            ),
            DeskAiDraft("p", "u1", problem = DeskAiDraftProblem.Cannot(DeskAiCannotReason.Unclear, 11)),
            null,
        )
        for (draft in drafts) {
            val state = DeskAiSavedState(draft, listOf(DeskAiQueuedDiscard("u0", "r0", keys), DeskAiQueuedDiscard("u0", "r2")))
            assertEquals(DeskAiDecodedState(state, null), DeskAiDraftCodec.decode(DeskAiDraftCodec.encode(state)!!))
        }
        assertNull(DeskAiDraftCodec.encode(DeskAiSavedState()))
    }

    /** The queue holds credits that are still to come back, so a broken draft must not take it along. */
    @Test
    fun aBrokenDraft_isDropped_andTheQueueStays() {
        val state = DeskAiSavedState(DeskAiDraft("p", "u1", DeskAiJob("r1", DeskAiJobKind.Build, "u1", "{}")), listOf(DeskAiQueuedDiscard("u1", "r0")))
        val broken = DeskAiDraftCodec.encode(state)!!.replace("\"kind\":\"build\"", "\"kind\":\"dream\"")
        assertNotEquals(DeskAiDraftCodec.encode(state), broken)
        val decoded = DeskAiDraftCodec.decode(broken)
        assertEquals(state.copy(draft = null), decoded.state)
        assertTrue(decoded.problem != null)
        assertEquals(DeskAiSavedState(), DeskAiDraftCodec.decode("{not json").state)
    }

    private fun widget(recipe: DeskAiRecipe = recipe(DeskAiMeasure.Done, source = DeskAiSource.List), binding: DeskTileBinding = DeskTileBinding.None) =
        DeskAiDraftWidget(recipe, binding, DeskTileSize.Square)

    private fun request(lists: List<com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData>, current: DeskAiDraftWidget? = null) =
        deskAiRequest("r1", "u1", "books this year", "en", DeskAiRequestData(lists, "Inbox", NOW, TimeZone.UTC), current)

    private fun body(request: DeskAiRequest): JsonObject = Json.parseToJsonElement(request.job.body).jsonObject

    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content
}

/** An answer as the server sends it. */
internal fun answer(measure: String, tileObject: String, target: String? = null, list: String? = null, newList: String? = null, needsDate: Boolean = false): JsonObject =
    Json.parseToJsonElement(
        """{"outcome":"${if (needsDate) "needs_date" else "widget"}","recipe":{"v":1,"title":"Title","measure":"$measure","accent":"blue","object":"$tileObject",
            "source":"${if (list == null && newList == null) "all_lists" else "list"}"${target?.let { ",\"target\":$it" }.orEmpty()}}
            ${list?.let { ",\"list\":\"$it\"" }.orEmpty()}${newList?.let { ",\"new_list\":\"$it\"" }.orEmpty()}}""",
    ).jsonObject
