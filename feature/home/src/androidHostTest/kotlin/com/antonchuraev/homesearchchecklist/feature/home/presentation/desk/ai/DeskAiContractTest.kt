package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The client's recipe rules against the case file the server's validator runs too, so the two cannot drift.
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContractTest"
 */
class DeskAiContractTest {

    private val file = Json.parseToJsonElement(contractFile().readText()).jsonObject
    private val cases = file.getValue("cases").jsonArray.map { it.jsonObject }

    @Test
    fun everyCaseEndsAsTheServerSays() {
        val failures = cases.mapNotNull { case ->
            val expect = case.getValue("expect").jsonObject
            val expected = Outcome(
                violations = expect.codes("violations"),
                // The contract states repairs for accepted answers only.
                repairs = expect.codes("repairs"),
                answer = expect["answer"],
            )
            val verdict = run(case)
            val accepted = verdict.answer != null
            val actual = Outcome(
                violations = verdict.violations.map { it.rule.wire }.toSet(),
                repairs = if (accepted) verdict.repairs.map { it.wire }.toSet() else emptySet(),
                answer = verdict.answer?.canonical(),
            )
            if (actual == expected) null else "${case.text("name")}\n  expected $expected\n  actual   $actual"
        }
        assertTrue("the case file is empty", cases.isNotEmpty())
        assertEquals("${failures.size} of ${cases.size} cases differ:\n${failures.joinToString("\n")}", 0, failures.size)
    }

    /** Whatever the validator lets through can be stored and read back. */
    @Test
    fun everyAcceptedRecipeSurvivesStorage() {
        val recipes = cases.mapNotNull { (run(it).answer as? DeskAiAnswer.Widget)?.recipe }
        assertTrue("no accepted recipes", recipes.isNotEmpty())
        assertEquals(recipes, recipes.map { DeskAiRecipeCodec.read(DeskAiRecipeCodec.write("{}", it)).recipe })
    }

    private fun run(case: JsonObject): DeskAiVerdict {
        val context = context((case["context"] ?: file.getValue("context")).jsonObject)
        val text = case["input_text"]?.jsonPrimitive?.content ?: case.getValue("input").toString()
        return DeskAiAnswerValidator.validate(text, context, recipeId = "r")
    }

    private fun context(json: JsonObject) = DeskAiAnswerContext(
        today = LocalDate.parse(json.text("today")),
        lists = json.strings("lists"),
        datedItems = json.strings("dated_items"),
        objects = json.strings("objects").map { name -> DeskAiObject.entries.first { it.wire == name } }.toSet(),
        version = json.text("recipe_version").toInt(),
    )

    private fun DeskAiAnswer.canonical(): JsonElement = when (this) {
        is DeskAiAnswer.Cannot -> JsonObject(mapOf("outcome" to JsonPrimitive("cannot"), "reason" to JsonPrimitive(reason.wire)))
        is DeskAiAnswer.Widget -> JsonObject(
            buildMap {
                put("outcome", JsonPrimitive(if (needsDate) "needs_date" else "widget"))
                // The id is the client's own; the wire recipe has none.
                put("recipe", JsonObject(DeskAiRecipeCodec.encode(recipe) - "id"))
                when (val choice = list) {
                    DeskAiListChoice.AllLists -> Unit
                    is DeskAiListChoice.Existing -> put("list", JsonPrimitive(choice.alias))
                    is DeskAiListChoice.New -> put("new_list", JsonPrimitive(choice.name))
                }
            },
        )
    }

    private data class Outcome(val violations: Set<String>, val repairs: Set<String>, val answer: JsonElement?)

    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content
    private fun JsonObject.strings(key: String): Set<String> = getValue(key).jsonArray.map { it.jsonPrimitive.content }.toSet()
    private fun JsonObject.codes(key: String): Set<String> = this[key]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet().orEmpty()

    /** Up from the test's working directory (the module), so the test does not depend on who sets it. */
    private fun contractFile(): File {
        val start = File("").absoluteFile
        return generateSequence(start) { it.parentFile }
            .map { File(it, "firebase-functions/contracts/desk_ai_recipe_v1.cases.json") }
            .firstOrNull { it.isFile }
            ?: error("desk_ai_recipe_v1.cases.json not found above $start")
    }
}
