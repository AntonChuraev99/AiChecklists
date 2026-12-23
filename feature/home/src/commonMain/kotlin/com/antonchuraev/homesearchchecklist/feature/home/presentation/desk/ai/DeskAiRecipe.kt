package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import androidx.compose.runtime.Immutable

// The recipe of an AI widget: what to count, over which data, and how it looks. Never code, never data.
// Contract: docs/designs/ai-widget-2026-12-23/FEATURE_SPEC.md §3, shared with the server through
// firebase-functions/contracts/desk_ai_recipe_v1.cases.json. A rule changes in all three places or in none.

/** The recipe version this build writes and asks the server for. */
const val DESK_AI_RECIPE_VERSION: Int = 1

/** Code points, not UTF-16 units: the server counts the same way. */
const val DESK_AI_TITLE_MAX: Int = 28
const val DESK_AI_LIST_NAME_MAX: Int = 60
const val DESK_AI_PROMPT_MAX: Int = 300
const val DESK_AI_RECIPE_MAX_BYTES: Int = 2048
const val DESK_AI_TARGET_MAX_YEARS: Int = 10
val DESK_AI_GOAL_RANGE: IntRange = 1..999

/** A constant that has a fixed name in JSON, so renaming it in Kotlin cannot break stored recipes. */
interface DeskAiWire {
    val wire: String
}

internal fun <T : DeskAiWire> List<T>.byWire(name: String?): T? = firstOrNull { it.wire == name }

enum class DeskAiObject(override val wire: String) : DeskAiWire {
    Calendar("calendar"),
    Shelf("shelf"),
    Barbell("barbell"),
    Basket("basket"),
    Roller("roller"),
    Plant("plant"),
    Jar("jar"),
}

/**
 * @property defaultObject what the tile draws when the chosen object does not fit or is not known here.
 * @property usesPeriod false when the number does not depend on a period.
 */
enum class DeskAiMeasure(override val wire: String, val defaultObject: DeskAiObject, val usesPeriod: Boolean) : DeskAiWire {
    /** Whole days until a day. */
    Countdown("countdown", DeskAiObject.Calendar, usesPeriod = false),

    /** Items ticked in the period; the only measure that may have a goal. */
    Done("done", DeskAiObject.Jar, usesPeriod = true),

    /** Ticked items of all items of ONE list. */
    Progress("progress", DeskAiObject.Roller, usesPeriod = false),

    /** Open items. */
    Left("left", DeskAiObject.Basket, usesPeriod = true),

    /** Days of the period with at least one tick. */
    ActiveDays("active_days", DeskAiObject.Plant, usesPeriod = true),
}

enum class DeskAiPeriod(override val wire: String) : DeskAiWire {
    Any("any"),
    Today("today"),
    Week("week"),
    Month("month"),
    Year("year"),
}

/** One of the seven `AppTilePalette` sets; a colour value is never stored. */
enum class DeskAiAccent(override val wire: String) : DeskAiWire {
    Blue("blue"),
    Green("green"),
    Peach("peach"),
    Lilac("lilac"),
    Pink("pink"),
    Amber("amber"),
    Graphite("graphite"),
}

/** What the cream sheet of the Large size shows. */
enum class DeskAiSheet(override val wire: String) : DeskAiWire {
    Rows("rows"),
    Week("week"),
    Month("month"),
    ;

    fun fits(measure: DeskAiMeasure): Boolean = when (this) {
        Rows -> true
        Week -> measure == DeskAiMeasure.Done || measure == DeskAiMeasure.ActiveDays
        Month -> measure == DeskAiMeasure.ActiveDays
    }
}

/** [List] does not say which one: the list is the tile's own binding. */
enum class DeskAiSource(override val wire: String) : DeskAiWire {
    List("list"),
    AllLists("all_lists"),
}

/** The day a [DeskAiMeasure.Countdown] counts to. */
@Immutable
sealed interface DeskAiTarget {
    /** The due day of a task. [itemId] is an alias in a server answer and a real item id in a stored recipe. */
    data class Item(val itemId: String) : DeskAiTarget

    /** A local day, `yyyy-MM-dd`. */
    data class Day(val isoDate: String) : DeskAiTarget

    /** The nearest dated task of the source. */
    data object NextDue : DeskAiTarget
}

/**
 * @property id set by this device, never by the AI. It stays the same through edits, so placed phone widgets
 *   can be found and updated.
 * @property target null on a countdown only while the date is still being asked for.
 */
@Immutable
data class DeskAiRecipe(
    val id: String,
    val title: String,
    val measure: DeskAiMeasure,
    val accent: DeskAiAccent,
    val tileObject: DeskAiObject,
    val source: DeskAiSource,
    val period: DeskAiPeriod = DeskAiPeriod.Any,
    val goal: Int? = null,
    val target: DeskAiTarget? = null,
    val sheet: DeskAiSheet = DeskAiSheet.Rows,
    val v: Int = DESK_AI_RECIPE_VERSION,
)
