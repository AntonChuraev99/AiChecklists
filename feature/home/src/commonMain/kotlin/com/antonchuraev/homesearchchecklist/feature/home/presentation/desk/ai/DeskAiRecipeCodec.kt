package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * @property recipe null = this build cannot show it: the tile keeps its place and asks for an update.
 * @property problem why, for the log. Field names and codes only, never the user's words.
 */
data class DeskAiStoredRecipe(val recipe: DeskAiRecipe?, val problem: String?)

/**
 * The recipe inside a desk tile's `raw_json`, under the key [KEY] (FEATURE_SPEC §3.4, §4.1).
 *
 * The tile may come from a newer build, so reading is tolerant and writing touches only what this build
 * changed. An unknown measure, period, source or target changes what the number means, so such a recipe is not
 * shown at all; an unknown colour, object or sheet only changes the look, so a default stands in for it.
 */
object DeskAiRecipeCodec {

    const val KEY: String = "ai"

    /** The recipe stored in a tile's [rawJson]. */
    fun read(rawJson: String): DeskAiStoredRecipe {
        val ai = tileObject(rawJson)?.get(KEY)
        if (ai == null || ai is JsonNull) return DeskAiStoredRecipe(null, "no '$KEY' key")
        if (ai !is JsonObject) return DeskAiStoredRecipe(null, "'$KEY' is not an object")
        return decode(ai)
    }

    /**
     * [rawJson] with [recipe] stored in it. Every other key of the tile stays, and inside the recipe only the
     * fields that differ from the stored one are replaced: a new colour must not erase an object or a field
     * this build does not know.
     */
    fun write(rawJson: String, recipe: DeskAiRecipe): String {
        val tile = tileObject(rawJson).orEmpty()
        val storedJson = tile[KEY] as? JsonObject
        val stored = storedJson?.let { decode(it).recipe }
        val next = encode(recipe)
        val ai = if (storedJson == null || stored == null) {
            next
        } else {
            val before = encode(stored)
            val merged = LinkedHashMap<String, JsonElement>(storedJson)
            (before.keys + next.keys).filter { before[it] != next[it] }.forEach { key ->
                val value = next[key]
                if (value == null) merged.remove(key) else merged[key] = value
            }
            JsonObject(merged)
        }
        return JsonObject(LinkedHashMap<String, JsonElement>(tile).apply { put(KEY, ai) }).toString()
    }

    /** The canonical JSON of [recipe]: `period` and `sheet` always present, `goal` and `target` only when set. */
    fun encode(recipe: DeskAiRecipe): JsonObject = JsonObject(
        buildMap {
            put("v", JsonPrimitive(recipe.v))
            put("id", JsonPrimitive(recipe.id))
            put("title", JsonPrimitive(recipe.title))
            put("measure", JsonPrimitive(recipe.measure.wire))
            put("period", JsonPrimitive(recipe.period.wire))
            recipe.goal?.let { put("goal", JsonPrimitive(it)) }
            recipe.target?.let { put("target", encodeTarget(it)) }
            put("accent", JsonPrimitive(recipe.accent.wire))
            put("object", JsonPrimitive(recipe.tileObject.wire))
            put("sheet", JsonPrimitive(recipe.sheet.wire))
            put("source", JsonPrimitive(recipe.source.wire))
        },
    )

    private fun encodeTarget(target: DeskAiTarget): JsonObject = JsonObject(
        when (target) {
            is DeskAiTarget.Item -> mapOf("type" to JsonPrimitive("item"), "itemId" to JsonPrimitive(target.itemId))
            is DeskAiTarget.Day -> mapOf("type" to JsonPrimitive("date"), "isoDate" to JsonPrimitive(target.isoDate))
            DeskAiTarget.NextDue -> mapOf("type" to JsonPrimitive("next_due"))
        },
    )

    private fun decode(ai: JsonObject): DeskAiStoredRecipe {
        val v = ai["v"].intOrNull() ?: return unreadable("v")
        if (v !in 1..DESK_AI_RECIPE_VERSION) return DeskAiStoredRecipe(null, "version $v")
        val id = ai["id"].stringOrNull()?.takeIf { it.isNotBlank() } ?: return unreadable("id")
        val title = ai["title"].stringOrNull() ?: return unreadable("title")
        val measure = DeskAiMeasure.entries.byWire(ai["measure"].stringOrNull()) ?: return unreadable("measure")
        val source = DeskAiSource.entries.byWire(ai["source"].stringOrNull()) ?: return unreadable("source")
        val period = if (ai["period"].isAbsent()) {
            DeskAiPeriod.Any
        } else {
            DeskAiPeriod.entries.byWire(ai["period"].stringOrNull()) ?: return unreadable("period")
        }
        val target = if (ai["target"].isAbsent()) null else decodeTarget(ai["target"]) ?: return unreadable("target")
        val knownObject = DeskAiObject.entries.byWire(ai["object"].stringOrNull())
        val knownAccent = DeskAiAccent.entries.byWire(ai["accent"].stringOrNull())
        val recipe = DeskAiRecipe(
            id = id,
            title = title,
            measure = measure,
            accent = knownAccent ?: DeskAiAccent.Graphite,
            tileObject = knownObject ?: measure.defaultObject,
            source = source,
            period = period,
            goal = ai["goal"].intOrNull()?.takeIf { measure == DeskAiMeasure.Done && it in DESK_AI_GOAL_RANGE },
            target = target,
            sheet = DeskAiSheet.entries.byWire(ai["sheet"].stringOrNull())?.takeIf { it.fits(measure) } ?: DeskAiSheet.Rows,
            v = v,
        )
        val replaced = listOfNotNull("object".takeIf { knownObject == null }, "accent".takeIf { knownAccent == null })
        return DeskAiStoredRecipe(recipe, replaced.takeIf { it.isNotEmpty() }?.joinToString(prefix = "default used for "))
    }

    private fun unreadable(field: String) = DeskAiStoredRecipe(null, "'$field' is missing or not known")

    private fun decodeTarget(element: JsonElement?): DeskAiTarget? {
        val target = element as? JsonObject ?: return null
        return when (target["type"].stringOrNull()) {
            "item" -> target["itemId"].stringOrNull()?.let { DeskAiTarget.Item(it) }
            "date" -> target["isoDate"].stringOrNull()?.takeIf { parseDeskAiDay(it) != null }?.let { DeskAiTarget.Day(it) }
            "next_due" -> DeskAiTarget.NextDue
            else -> null
        }
    }

    private fun tileObject(rawJson: String): JsonObject? = try {
        Json.parseToJsonElement(rawJson) as? JsonObject
    } catch (_: IllegalArgumentException) {
        null // reported by the caller through DeskAiStoredRecipe.problem
    }
}

internal fun JsonElement?.isAbsent(): Boolean = this == null || this is JsonNull

internal fun JsonElement?.stringOrNull(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

/** A JSON integer written without a fraction; `4.0`, `"4"` and `true` are not integers in the contract. */
internal fun JsonElement?.isInteger(): Boolean =
    this is JsonPrimitive && !isString && INTEGER.matches(content)

/** null also when the integer does not fit an Int; use [isInteger] to tell the two apart. */
internal fun JsonElement?.intOrNull(): Int? =
    if (isInteger()) (this as JsonPrimitive).content.toIntOrNull() else null

private val INTEGER = Regex("-?(0|[1-9][0-9]*)")
