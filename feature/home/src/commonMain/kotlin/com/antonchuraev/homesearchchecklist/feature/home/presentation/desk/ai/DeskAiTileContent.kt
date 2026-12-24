package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskViewInput
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskTitle

/** What the desk shows for a kept AI widget. A recipe this build cannot read keeps its place and asks for an update. */
internal fun aiTileContent(placement: DeskPlacement, input: DeskViewInput): DeskTileContent {
    val recipe = placement.recipe
        ?: return DeskTileContent.Ready(DeskTileData.Ai(null, DeskAiContent.Unsupported))
    val binding = placement.binding
    if (binding is DeskTileBinding.PendingChecklist) {
        return if (input.pullSettled) DeskTileContent.SourceGone(null) else DeskTileContent.Loading
    }
    val content = DefaultDeskAiEvaluator.evaluate(
        recipe,
        DeskAiInput(
            source = deskAiSource(recipe, binding, input.lists, input.boundFills, input.inboxTitle),
            completed = input.aiCompleted,
            nowMillis = input.nowMillis,
            timeZone = input.timeZone,
            inboxTitle = input.inboxTitle,
            lists = input.lists,
        ),
    )
    return if (content is DeskAiContent.SourceGone) {
        DeskTileContent.SourceGone(content.lastKnownTitle)
    } else {
        DeskTileContent.Ready(DeskTileData.Ai(recipe, content))
    }
}

/** The lists behind [binding]. [newListName] is the list of a draft that Keep will create. */
fun deskAiSource(
    recipe: DeskAiRecipe,
    binding: DeskTileBinding,
    lists: List<DeskListData>,
    boundFills: Map<Long, ChecklistFill>,
    inboxTitle: String,
    newListName: String? = null,
): DeskAiSourceData {
    if (recipe.source == DeskAiSource.AllLists) return DeskAiSourceData.AllLists(lists)
    if (newListName != null) return DeskAiSourceData.NewList(newListName)
    val bound = binding as? DeskTileBinding.Checklist ?: return DeskAiSourceData.Gone(null)
    val list = lists.firstOrNull { it.checklist.id == bound.checklistId } ?: return DeskAiSourceData.Gone(null)
    val fill = when (bound.fillId) {
        null -> list.defaultFill
        else -> boundFills[bound.fillId] ?: list.defaultFill?.takeIf { it.id == bound.fillId }
    }
    return if (fill == null) DeskAiSourceData.Gone(list.checklist.deskTitle(inboxTitle)) else DeskAiSourceData.OneList(list, fill)
}
