package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** Wednesday, 23 December 2026. */
internal const val TODAY = "2026-12-23"
internal val NOW: Long = millis("${TODAY}T10:00")

internal fun millis(local: String, zone: TimeZone = TimeZone.UTC): Long = LocalDateTime.parse(local).toInstant(zone).toEpochMilliseconds()

internal fun open(text: String, due: String? = null): ChecklistFillItem =
    ChecklistFillItem(text = text, checked = false).let { item -> if (due == null) item else item.withReminderAt(millis(due)) }

internal fun ticked(text: String, at: String?, due: String? = null): ChecklistFillItem = open(text, due).withChecked(true, at?.let { millis(it) })

internal fun list(id: Long, name: String, vararg items: ChecklistFillItem, nodes: List<ChecklistItem> = emptyList(), updatedAt: Long = 0): DeskListData = DeskListData(
    Checklist(id = id, name = name, items = nodes, updatedAt = updatedAt),
    ChecklistFill(id = id * 10, checklistId = id, name = "default", isDefault = true, items = items.toList()),
)

/** What the desk hands over as `completed`: ticks that have a time. */
internal fun List<DeskListData>.completions(): List<DeskTask> = flatMap { list ->
    list.defaultFill!!.items.filter { it.completedAt != null }.map { DeskTask(it, list.checklist.id, list.checklist.name, list.defaultFill!!.id) }
}

internal fun recipe(
    measure: DeskAiMeasure,
    period: DeskAiPeriod = DeskAiPeriod.Any,
    goal: Int? = null,
    target: DeskAiTarget? = null,
    source: DeskAiSource = DeskAiSource.AllLists,
    sheet: DeskAiSheet = DeskAiSheet.Rows,
    accent: DeskAiAccent = DeskAiAccent.Blue,
) = DeskAiRecipe(
    id = "w_1", title = "Title", measure = measure, accent = accent, tileObject = measure.defaultObject, source = source,
    period = period, goal = goal, target = target, sheet = sheet,
)
