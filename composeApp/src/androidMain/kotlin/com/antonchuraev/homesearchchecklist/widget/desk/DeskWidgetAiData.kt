package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DefaultDeskAiEvaluator
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiInput
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiMeasure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.aiCompletedSince
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.deskAiSource
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.completedTasks
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlin.math.abs

// "Your own widget" on the phone: what it reads, what it says, and how it follows its tile. The counting is the
// desk's own (DefaultDeskAiEvaluator), so the tile and the widget cannot disagree. Drawn in DeskWidgetAi.kt.

/** Everything the recipe is counted over. Ticks are read from the start of its period, not of the day. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun WidgetRepository.observeAiData(recipe: DeskAiRecipe, binding: DeskTileBinding): Flow<DeskWidgetData.Ai> {
    val bound = binding as? DeskTileBinding.Checklist
    // A new day, or a clock set by hand, may start a new period.
    val completed: Flow<List<CompletedFillItem>> = DeskWidgetMoment.current
        .map { aiCompletedSince(recipe, it.millis, TimeZone.currentSystemDefault()) }
        .distinctUntilChanged()
        .flatMapLatest { since -> if (since == null) flowOf(emptyList()) else observeCompletedSince(since) }
    return combine(observeDeskLists(), observeNamedFill(bound?.checklistId, bound?.fillId), completed) { lists, fills, stream ->
        DeskWidgetData.Ai(recipe, binding, lists, fills, stream)
    }
}

/** Counted when drawn: the same data means another number tomorrow. */
internal fun DeskWidgetData.Ai.content(nowMillis: Long, timeZone: TimeZone): DeskAiContent {
    // The widget says no list's name, so the Inbox needs no localized one here.
    val inboxTitle = ""
    val since = aiCompletedSince(recipe, nowMillis, timeZone)
    return DefaultDeskAiEvaluator.evaluate(
        recipe,
        DeskAiInput(
            source = deskAiSource(recipe, binding, lists, boundFills, inboxTitle),
            completed = if (since == null) emptyList() else completedTasks(lists, completed, since, inboxTitle),
            nowMillis = nowMillis,
            timeZone = timeZone,
            inboxTitle = inboxTitle,
            lists = lists,
        ),
    )
}

/**
 * The widget's big answer, the longest wording first: "14 books", then "14". The desk's words (`deskAiPhrase`).
 *
 * @param dayLabel a short date of the countdown's day, for the days after it.
 */
internal fun aiPhrase(context: Context, recipe: DeskAiRecipe, content: DeskAiContent.Ready, dayLabel: String?): List<String> {
    val n = content.number
    val number = n.toString()
    val res = context.resources
    fun nothing() = listOf(context.getString(R.string.desk_widget_ai_none_yet))
    fun of(total: Int) = listOf(context.getString(R.string.desk_widget_of, n, total), "$n/$total")
    fun allDone(total: Int) = listOf(context.getString(R.string.desk_widget_all_done, total), context.getString(R.string.desk_widget_projects_all_done))
    if (content.sourceIsEmpty && recipe.measure != DeskAiMeasure.Countdown) return nothing()
    return when (recipe.measure) {
        DeskAiMeasure.Countdown -> when {
            content.isComplete -> listOf(context.getString(R.string.desk_widget_ai_done))
            n == 0 -> listOf(context.getString(R.string.desk_widget_ai_today))
            n < 0 -> listOfNotNull(res.getQuantityString(R.plurals.desk_widget_ai_days_ago, abs(n), abs(n)), dayLabel)
            else -> listOf(res.getQuantityString(R.plurals.desk_widget_ai_days, n, n), number)
        }
        DeskAiMeasure.Done -> {
            val goal = content.goal
            when {
                goal != null -> of(goal)
                n == 0 -> nothing()
                recipe.tileObject == DeskAiObject.Shelf -> listOf(res.getQuantityString(R.plurals.desk_widget_ai_books, n, n), number)
                else -> listOf(context.getString(R.string.desk_widget_ai_done_count, n), number)
            }
        }
        DeskAiMeasure.Progress -> (content.total ?: n).let { if (content.isComplete) allDone(it) else of(it) }
        DeskAiMeasure.Left -> {
            val total = content.total
            when {
                content.isComplete && total != null -> allDone(total)
                content.isComplete -> listOf(context.getString(R.string.desk_widget_all_clear))
                recipe.tileObject == DeskAiObject.Basket -> listOf(context.getString(R.string.desk_widget_ai_to_buy, n), number)
                else -> listOf(context.getString(R.string.desk_widget_phrase_left, n), number)
            }
        }
        DeskAiMeasure.ActiveDays ->
            if (n == 0) nothing() else listOf(res.getQuantityString(R.plurals.desk_widget_ai_days, n, n), number)
    }
}

/**
 * The tile a placed widget with [spec] follows: the one with the same recipe id. A widget whose recipe this build
 * cannot read has no id to ask by, so it is found by the tile it was made from.
 */
internal fun followedDeskTile(spec: DeskExportSpec, tiles: List<DeskPlacement>): DeskPlacement? {
    if (spec.kind != DeskTileKind.AiWidget) return null
    val id = spec.recipe?.id
    return tiles.firstOrNull { it.kind == DeskTileKind.AiWidget && it.recipe != null && if (id != null) it.recipe?.id == id else it.id == spec.sourceTileId }
}

/**
 * What a placed widget with [spec] becomes after its tile was changed; `null` = nothing to do. A removed tile changes
 * nothing, the widget has a copy of its own.
 *
 * A widget on another list than its tile is not a changed tile yet: the list may have been chosen on the phone, after
 * the old one was deleted, and then it stays chosen. So the tile's list is compared with [taken], the one last taken
 * from it. `null` = not known (placed by an older build): then only a changed recipe counts.
 */
internal fun updatedDeskSpec(spec: DeskExportSpec, tiles: List<DeskPlacement>, taken: DeskTileBinding? = null): DeskExportSpec? {
    val tile = followedDeskTile(spec, tiles) ?: return null
    val rebound = taken != null && tile.binding != taken && tile.binding.isSettled
    if (tile.recipe == spec.recipe && !rebound) return null
    return spec.copy(recipe = tile.recipe, binding = tile.binding, sourceTileId = tile.id)
}

/** False while a synced tile waits for its list to be pulled: it may turn out to be the same list. */
internal val DeskTileBinding.isSettled: Boolean
    get() = this !is DeskTileBinding.PendingChecklist
