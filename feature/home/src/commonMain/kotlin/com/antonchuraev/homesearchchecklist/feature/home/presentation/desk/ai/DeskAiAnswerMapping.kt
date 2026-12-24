package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import kotlinx.serialization.json.JsonObject

/** An answer with the real ids of this device, or why it cannot be used. */
internal sealed interface DeskAiOutcome {
    data class Widget(val widget: DeskAiDraftWidget) : DeskAiOutcome
    data class Cannot(val reason: DeskAiCannotReason) : DeskAiOutcome

    /** @property problem rule and field names only, safe to log. */
    data class Invalid(val problem: String) : DeskAiOutcome
}

/**
 * @param current the version an edit started from: it keeps its id, its size and, over the same list, its fill.
 * @param newId the recipe id of a new widget.
 */
internal fun readDeskAiAnswer(answer: JsonObject, keys: DeskAiAnswerKeys, current: DeskAiDraftWidget?, newId: () -> String): DeskAiOutcome {
    val today = parseDeskAiDay(keys.today) ?: return DeskAiOutcome.Invalid("today")
    val verdict = DeskAiAnswerValidator.validate(
        answer,
        DeskAiAnswerContext(today = today, lists = keys.lists.keys, datedItems = keys.items.keys),
        recipeId = current?.recipe?.id ?: newId(),
    )
    val accepted = when (val result = verdict.answer) {
        null -> return DeskAiOutcome.Invalid(verdict.violations.joinToString { "${it.rule.wire}:${it.field}" })
        is DeskAiAnswer.Cannot -> return DeskAiOutcome.Cannot(result.reason)
        is DeskAiAnswer.Widget -> result
    }
    // The validator has checked every alias against the same keys.
    val target = when (val target = accepted.recipe.target) {
        is DeskAiTarget.Item -> DeskAiTarget.Item(keys.items.getValue(target.itemId))
        else -> target
    }
    val listId = (accepted.list as? DeskAiListChoice.Existing)?.let { keys.lists.getValue(it.alias) }
    val sameList = (current?.binding as? DeskTileBinding.Checklist)?.takeIf { it.checklistId == listId }
    return DeskAiOutcome.Widget(
        DeskAiDraftWidget(
            recipe = accepted.recipe.copy(target = target),
            binding = sameList ?: listId?.let { DeskTileBinding.Checklist(it) } ?: DeskTileBinding.None,
            size = current?.size ?: DeskTileKind.AiWidget.defaultSize,
            newListName = (accepted.list as? DeskAiListChoice.New)?.name,
            needsDate = accepted.needsDate,
        ),
    )
}

/**
 * FEATURE_SPEC §3.2: a new widget does not take the colour of the AI widgets it will stand next to. A new tile goes
 * to the end of the desk, where at most two tiles touch it. Done once, for a draft; a kept tile is never repainted.
 */
internal fun DeskAiAccent.apartFrom(placements: List<DeskPlacement>): DeskAiAccent {
    val near = placements.sortedBy { it.order }.takeLast(2).mapNotNull { it.recipe?.accent }
    if (this !in near) return this
    val all = DeskAiAccent.entries
    return (1 until all.size).map { all[(ordinal + it) % all.size] }.first { it !in near }
}
