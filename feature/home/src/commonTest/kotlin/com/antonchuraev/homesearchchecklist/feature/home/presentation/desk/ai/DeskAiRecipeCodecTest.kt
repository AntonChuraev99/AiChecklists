package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * The recipe inside a tile's `raw_json` (ai-widget FEATURE_SPEC §3.4, §4.1): what a newer build wrote is either
 * shown with a stand-in or not shown, and never lost.
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipeCodecTest"
 */
class DeskAiRecipeCodecTest {

    private val books = DeskAiRecipe(
        id = "r1",
        title = "Books this year",
        measure = DeskAiMeasure.Done,
        accent = DeskAiAccent.Lilac,
        tileObject = DeskAiObject.Shelf,
        source = DeskAiSource.List,
        period = DeskAiPeriod.Year,
        goal = 24,
    )

    @Test
    fun everyTarget_andAGoal_surviveTheRoundTrip() {
        val countdown = books.copy(measure = DeskAiMeasure.Countdown, tileObject = DeskAiObject.Calendar, period = DeskAiPeriod.Any, goal = null)
        val recipes = listOf(
            books,
            countdown.copy(target = DeskAiTarget.Item("item-7")),
            countdown.copy(target = DeskAiTarget.Day("2027-01-09")),
            countdown.copy(target = DeskAiTarget.NextDue),
        )
        assertEquals(recipes, recipes.map { DeskAiRecipeCodec.read(DeskAiRecipeCodec.write("{}", it)).recipe })
    }

    @Test
    fun newerVersion_orUnknownMeaning_isNotShown() {
        val v1 = """{"v":1,"id":"r","title":"T","measure":"done","period":"week","accent":"pink","object":"jar","source":"list"}"""
        assertNotNull(read(v1).recipe, "the base of the cases below is readable")
        assertNull(read(v1.replace("\"v\":1", "\"v\":2")).recipe)
        assertNull(read(v1.replace("\"done\"", "\"streak\"")).recipe)
        assertNull(read(v1.replace("\"week\"", "\"quarter\"")).recipe)
        assertNull(read(v1.replace("\"source\":\"list\"", "\"source\":\"two_lists\"")).recipe)
        assertNull(DeskAiRecipeCodec.read("""{"id":"t","kind":"AiWidget"}""").recipe, "no recipe at all")
        assertNull(DeskAiRecipeCodec.read("not json").recipe)
    }

    @Test
    fun unknownLook_getsAStandIn_andSaysSo() {
        val stored = read("""{"v":1,"id":"r","title":"T","measure":"left","accent":"teal","object":"rocket","sheet":"timeline","source":"all_lists"}""")
        val recipe = assertNotNull(stored.recipe)
        assertEquals(DeskAiObject.Basket, recipe.tileObject)
        assertEquals(DeskAiAccent.Graphite, recipe.accent)
        assertEquals(DeskAiSheet.Rows, recipe.sheet)
        assertEquals("default used for object, accent", stored.problem)
    }

    /** A new title from this build must not replace the object and the field only the newer build knows. */
    @Test
    fun write_changesOnlyWhatDiffers() {
        val raw = """{"id":"t","kind":"AiWidget","pinned":true,"ai":{"v":1,"id":"r","title":"Old","measure":"done","period":"week","goal":4,""" +
            """"accent":"pink","object":"rocket","glow":0.5,"source":"list"}}"""
        val recipe = assertNotNull(DeskAiRecipeCodec.read(raw).recipe)

        val written = DeskAiRecipeCodec.write(raw, recipe.copy(title = "New", goal = null))

        assertEquals(
            """{"id":"t","kind":"AiWidget","pinned":true,"ai":{"v":1,"id":"r","title":"New","measure":"done","period":"week",""" +
                """"accent":"pink","object":"rocket","glow":0.5,"source":"list"}}""",
            written,
        )
        assertEquals("rocket", Json.parseToJsonElement(written).jsonObject.getValue("ai").jsonObject.getValue("object").stringOrNull())
    }

    private fun read(ai: String) = DeskAiRecipeCodec.read("""{"id":"t","kind":"AiWidget","ai":$ai}""")
}
