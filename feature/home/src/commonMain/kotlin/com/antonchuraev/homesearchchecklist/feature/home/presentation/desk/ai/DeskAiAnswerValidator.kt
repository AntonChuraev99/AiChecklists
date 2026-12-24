package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

enum class DeskAiCannotReason(override val wire: String) : DeskAiWire {
    OutsideData("outside_data"),
    NotSupported("not_supported"),
    Unclear("unclear"),
}

/** Which list the answer picked. Aliases are the request's own (`l1`); the caller turns them into real ids. */
sealed interface DeskAiListChoice {
    data object AllLists : DeskAiListChoice
    data class Existing(val alias: String) : DeskAiListChoice

    /** No list of the user fits: a proposed name, created only on Keep. */
    data class New(val name: String) : DeskAiListChoice
}

/** An answer of `desk_widget` that passed every rule. */
sealed interface DeskAiAnswer {
    /** @property needsDate a countdown whose day the user has to pick; `recipe.target` is null then. */
    data class Widget(val recipe: DeskAiRecipe, val list: DeskAiListChoice, val needsDate: Boolean) : DeskAiAnswer
    data class Cannot(val reason: DeskAiCannotReason) : DeskAiAnswer
}

/** Hard rules (FEATURE_SPEC §3.3): one is enough to refuse the answer. */
enum class DeskAiRule(override val wire: String) : DeskAiWire {
    NotJson("not_json"),
    WrongType("wrong_type"),
    MissingField("missing_field"),
    UnknownValue("unknown_value"),
    TooLarge("too_large"),
    WrongVersion("wrong_version"),
    EmptyTitle("empty_title"),
    GoalNotAllowed("goal_not_allowed"),
    GoalOutOfRange("goal_out_of_range"),
    UnknownAlias("unknown_alias"),
    DateInvalid("date_invalid"),
    DatePast("date_past"),
    DateTooFar("date_too_far"),
    TargetNotAllowed("target_not_allowed"),
    TargetMissing("target_missing"),
    NeedsDateNotAllowed("needs_date_not_allowed"),
    ProgressNeedsList("progress_needs_list"),
    ActiveDaysNeedsPeriod("active_days_needs_period"),
    ListMissing("list_missing"),
}

/** Soft rules: the answer is used after a fix. */
enum class DeskAiRepair(override val wire: String) : DeskAiWire {
    UnknownKey("unknown_key"),
    TitleCleaned("title_cleaned"),
    TitleCut("title_cut"),
    PeriodReset("period_reset"),
    ObjectReplaced("object_replaced"),
    SheetReset("sheet_reset"),
    ListDropped("list_dropped"),
    NewListDropped("new_list_dropped"),
    NewListCleaned("new_list_cleaned"),
}

/** [field] is a key of the contract, so a violation is safe to log. */
data class DeskAiViolation(val rule: DeskAiRule, val field: String)

/** What the request offered; an answer is judged only against this. */
data class DeskAiAnswerContext(
    val today: LocalDate,
    val lists: Set<String>,
    val datedItems: Set<String>,
    val objects: Set<DeskAiObject> = DeskAiObject.entries.toSet(),
    val version: Int = DESK_AI_RECIPE_VERSION,
)

/** Accepted when [answer] is not null, and only then [violations] is empty. */
data class DeskAiVerdict(
    val answer: DeskAiAnswer?,
    val violations: List<DeskAiViolation>,
    val repairs: Set<DeskAiRepair>,
)

/**
 * The client's twin of `validate_answer` in `firebase-functions/desk_widget_logic.py`. The server has already
 * checked the answer; the client checks again because it stores the recipe and a stored one is never repaired.
 * Both sides run the same case file.
 */
object DeskAiAnswerValidator {

    /** @param recipeId the id the accepted recipe gets: a new one for a build, the kept one for an edit. */
    fun validate(text: String, context: DeskAiAnswerContext, recipeId: String): DeskAiVerdict {
        val json = parseStrict(text)
            ?: return DeskAiVerdict(null, listOf(DeskAiViolation(DeskAiRule.NotJson, "answer")), emptySet())
        return validate(json, context, recipeId)
    }

    fun validate(answer: JsonElement, context: DeskAiAnswerContext, recipeId: String): DeskAiVerdict {
        val check = Check(context, recipeId)
        val result = check.run(answer)
        return DeskAiVerdict(result.takeIf { check.violations.isEmpty() }, check.violations, check.repairs)
    }

    /** kotlinx reads a bare word as an unquoted literal; the contract does not. */
    private fun parseStrict(text: String): JsonElement? = try {
        Json.parseToJsonElement(text).takeIf { it.isStrict() }
    } catch (_: IllegalArgumentException) {
        null // becomes the violation not_json
    }

    private fun JsonElement.isStrict(): Boolean = when (this) {
        is JsonObject -> values.all { it.isStrict() }
        is JsonArray -> all { it.isStrict() }
        JsonNull -> true
        is JsonPrimitive -> isString || content == "true" || content == "false" || NUMBER.matches(content)
    }

    private val NUMBER = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")
}

private class Check(private val context: DeskAiAnswerContext, private val recipeId: String) {

    val violations = mutableListOf<DeskAiViolation>()
    val repairs = linkedSetOf<DeskAiRepair>()

    fun run(answer: JsonElement): DeskAiAnswer? {
        if (answer !is JsonObject) return reject(DeskAiRule.WrongType, "answer")
        val outcome = choice(answer, "outcome", Outcome.entries) ?: return null
        if (outcome == Outcome.Cannot) {
            return choice(answer, "reason", DeskAiCannotReason.entries)?.let { DeskAiAnswer.Cannot(it) }
        }
        val raw = answer["recipe"]
        if (raw.isAbsent()) return reject(DeskAiRule.MissingField, "recipe")
        if (raw !is JsonObject) return reject(DeskAiRule.WrongType, "recipe")
        if (raw.toString().encodeToByteArray().size > DESK_AI_RECIPE_MAX_BYTES) return reject(DeskAiRule.TooLarge, "recipe")

        // Both run whatever the other found: a refusal names every broken rule at once.
        val source = choice(raw, "source", DeskAiSource.entries)
        val recipe = recipe(raw, source, needsDate = outcome == Outcome.NeedsDate)
        val list = list(answer, source)
        if (recipe == null || list == null) return null
        return DeskAiAnswer.Widget(recipe, list, needsDate = outcome == Outcome.NeedsDate)
    }

    private fun recipe(raw: JsonObject, source: DeskAiSource?, needsDate: Boolean): DeskAiRecipe? {
        if (raw.keys.any { it !in RECIPE_FIELDS }) repairs += DeskAiRepair.UnknownKey
        version(raw["v"])
        val title = title(raw["title"])
        val measure = choice(raw, "measure", DeskAiMeasure.entries)
        var period = choice(raw, "period", DeskAiPeriod.entries, default = DeskAiPeriod.Any)
        val accent = choice(raw, "accent", DeskAiAccent.entries)
        var tileObject = choice(raw, "object", context.objects.toList())
        var sheet = choice(raw, "sheet", DeskAiSheet.entries, default = DeskAiSheet.Rows)
        val goal = goal(raw["goal"], measure)
        val target = target(raw["target"])

        if (measure != null) {
            val countdown = measure == DeskAiMeasure.Countdown
            when {
                target != null && (!countdown || needsDate) -> reject(DeskAiRule.TargetNotAllowed, "target")
                raw["target"].isAbsent() && countdown && !needsDate -> reject(DeskAiRule.TargetMissing, "target")
            }
            if (needsDate && !countdown) reject(DeskAiRule.NeedsDateNotAllowed, "outcome")
            if (measure == DeskAiMeasure.Progress && source == DeskAiSource.AllLists) reject(DeskAiRule.ProgressNeedsList, "source")
            if (!measure.usesPeriod && period != null && period != DeskAiPeriod.Any) {
                repairs += DeskAiRepair.PeriodReset
                period = DeskAiPeriod.Any
            }
            if (measure == DeskAiMeasure.ActiveDays && (period == DeskAiPeriod.Any || period == DeskAiPeriod.Today)) {
                reject(DeskAiRule.ActiveDaysNeedsPeriod, "period")
            }
            if (tileObject != null && (tileObject == DeskAiObject.Calendar) != countdown) {
                repairs += DeskAiRepair.ObjectReplaced
                tileObject = measure.defaultObject
            }
            if (sheet != null && !sheet.fits(measure)) {
                repairs += DeskAiRepair.SheetReset
                sheet = DeskAiSheet.Rows
            }
        }
        return DeskAiRecipe(
            id = recipeId,
            title = title ?: return null,
            measure = measure ?: return null,
            accent = accent ?: return null,
            tileObject = tileObject ?: return null,
            source = source ?: return null,
            period = period ?: return null,
            goal = goal,
            target = target,
            sheet = sheet ?: return null,
            v = context.version,
        )
    }

    private fun version(value: JsonElement?) {
        when {
            value.isAbsent() -> reject(DeskAiRule.MissingField, "v")
            !value.isInteger() -> reject(DeskAiRule.WrongType, "v")
            value.intOrNull() != context.version -> reject(DeskAiRule.WrongVersion, "v")
        }
    }

    private fun title(value: JsonElement?): String? {
        if (value.isAbsent()) return reject(DeskAiRule.MissingField, "title")
        val text = value.stringOrNull() ?: return reject(DeskAiRule.WrongType, "title")
        val cleaned = cleanDeskAiText(text, stripLinks = true)
        if (cleaned.isEmpty()) return reject(DeskAiRule.EmptyTitle, "title")
        if (cleaned != text) repairs += DeskAiRepair.TitleCleaned
        val title = cutDeskAiText(cleaned, DESK_AI_TITLE_MAX)
        if (title != cleaned) repairs += DeskAiRepair.TitleCut
        return title
    }

    private fun goal(value: JsonElement?, measure: DeskAiMeasure?): Int? {
        if (value.isAbsent()) return null
        if (!value.isInteger()) return reject(DeskAiRule.WrongType, "goal")
        if (measure != null && measure != DeskAiMeasure.Done) return reject(DeskAiRule.GoalNotAllowed, "goal")
        return value.intOrNull()?.takeIf { it in DESK_AI_GOAL_RANGE } ?: reject(DeskAiRule.GoalOutOfRange, "goal")
    }

    /** A target of the right shape is returned even when its value breaks a rule: the rules about the measure need it. */
    private fun target(value: JsonElement?): DeskAiTarget? {
        if (value.isAbsent()) return null
        if (value !is JsonObject) return reject(DeskAiRule.WrongType, "target")
        val type = choice(value, "type", TargetType.entries) ?: return null
        if (value.any { (key, content) -> key != "type" && key != type.field && content !is JsonNull }) repairs += DeskAiRepair.UnknownKey
        val field = type.field ?: return DeskAiTarget.NextDue
        if (value[field].isAbsent()) return reject(DeskAiRule.MissingField, field)
        val content = value[field].stringOrNull() ?: return reject(DeskAiRule.WrongType, field)
        if (type == TargetType.Item) {
            if (content !in context.datedItems) reject(DeskAiRule.UnknownAlias, field)
            return DeskAiTarget.Item(content)
        }
        val day = parseDeskAiDay(content)
        when {
            day == null -> reject(DeskAiRule.DateInvalid, field)
            day < context.today -> reject(DeskAiRule.DatePast, field)
            isDeskAiDayTooFar(day, context.today) -> reject(DeskAiRule.DateTooFar, field)
        }
        return DeskAiTarget.Day(content)
    }

    private fun list(answer: JsonObject, source: DeskAiSource?): DeskAiListChoice? {
        val alias = answer["list"].stringOrNull()
        val proposed = answer["new_list"].stringOrNull()
        if (alias == null && !answer["list"].isAbsent()) return reject(DeskAiRule.WrongType, "list")
        if (proposed == null && !answer["new_list"].isAbsent()) return reject(DeskAiRule.WrongType, "new_list")
        if (alias != null && alias !in context.lists) return reject(DeskAiRule.UnknownAlias, "list")
        val name = proposed?.let { cutDeskAiText(cleanDeskAiText(it), DESK_AI_LIST_NAME_MAX) }?.takeIf { it.isNotEmpty() }
        return when {
            source == null -> null
            source == DeskAiSource.AllLists -> {
                if (alias != null || name != null) repairs += DeskAiRepair.ListDropped
                DeskAiListChoice.AllLists
            }
            alias != null -> {
                if (name != null) repairs += DeskAiRepair.NewListDropped
                DeskAiListChoice.Existing(alias)
            }
            name == null -> reject(DeskAiRule.ListMissing, "list")
            else -> {
                if (name != proposed) repairs += DeskAiRepair.NewListCleaned
                DeskAiListChoice.New(name)
            }
        }
    }

    private fun <T : DeskAiWire> choice(from: JsonObject, key: String, allowed: List<T>, default: T? = null): T? {
        val value = from[key]
        if (value.isAbsent()) return default ?: reject(DeskAiRule.MissingField, key)
        val name = value.stringOrNull() ?: return reject(DeskAiRule.WrongType, key)
        return allowed.byWire(name) ?: reject(DeskAiRule.UnknownValue, key)
    }

    /** Always null, so a caller can record the rule and give up on the value in one expression. */
    private fun reject(rule: DeskAiRule, field: String): Nothing? {
        violations += DeskAiViolation(rule, field)
        return null
    }

    private enum class Outcome(override val wire: String) : DeskAiWire {
        Widget("widget"),
        NeedsDate("needs_date"),
        Cannot("cannot"),
    }

    private enum class TargetType(override val wire: String, val field: String?) : DeskAiWire {
        Item("item", "itemId"),
        Date("date", "isoDate"),
        NextDue("next_due", null),
    }

    private companion object {
        val RECIPE_FIELDS = setOf("v", "title", "measure", "period", "goal", "target", "accent", "object", "sheet", "source")
    }
}
