package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskTitle
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.isDeskOverdue
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.leafItems
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

/** Counts an AI widget over the user's own lists (FEATURE_SPEC §3.2, §5.1). Weeks run Monday to Sunday. */
object DefaultDeskAiEvaluator : DeskAiEvaluator {
    override fun evaluate(recipe: DeskAiRecipe, input: DeskAiInput): DeskAiContent =
        when (val source = input.source) {
            is DeskAiSourceData.Gone -> DeskAiContent.SourceGone(source.lastKnownTitle)
            else -> Count(recipe, input, source).content()
        }
}

/**
 * From when [DeskAiInput.completed] has to reach back for [recipe]; null = it reads no completions at all.
 * The stream the desk keeps for its Today tile starts at midnight, so a caller loads this one separately.
 */
fun aiCompletedSince(recipe: DeskAiRecipe, nowMillis: Long, timeZone: TimeZone): Long? {
    val today = epochDayOf(nowMillis, timeZone)
    val counted = when (recipe.measure) {
        DeskAiMeasure.Done, DeskAiMeasure.ActiveDays -> periodDays(recipe.period, today)?.first
        DeskAiMeasure.Countdown, DeskAiMeasure.Progress, DeskAiMeasure.Left -> null
    }
    val marked = when (recipe.sheet) {
        DeskAiSheet.Rows -> null
        DeskAiSheet.Week -> periodDays(DeskAiPeriod.Week, today)?.first
        DeskAiSheet.Month -> periodDays(DeskAiPeriod.Month, today)?.first
    }
    val first = listOfNotNull(counted, marked).minOrNull() ?: return null
    return LocalDate.fromEpochDays(first).atStartOfDayIn(timeZone).toEpochMilliseconds()
}

/** The local days of the current [period]; null = no bounds. */
internal fun periodDays(period: DeskAiPeriod, today: Long): LongRange? {
    val date = LocalDate.fromEpochDays(today)
    return when (period) {
        DeskAiPeriod.Any -> null
        DeskAiPeriod.Today -> today..today
        // Day 0 of the epoch was a Thursday.
        DeskAiPeriod.Week -> (today - (today + 3).mod(DAYS_IN_WEEK)).let { monday -> monday..monday + DAYS_IN_WEEK - 1 }
        DeskAiPeriod.Month -> LocalDate(date.year, date.month, 1).let { first ->
            first.toEpochDays()..first.plus(1, DateTimeUnit.MONTH).toEpochDays() - 1
        }
        DeskAiPeriod.Year -> LocalDate(date.year, 1, 1).toEpochDays()..LocalDate(date.year, 12, 31).toEpochDays()
    }
}

private const val DAYS_IN_WEEK = 7L

private class Count(private val recipe: DeskAiRecipe, private val input: DeskAiInput, private val source: DeskAiSourceData) {

    private val today = epochDayOf(input.nowMillis, input.timeZone)

    private val sourceLists: List<DeskListData> = when (source) {
        is DeskAiSourceData.AllLists -> source.lists
        is DeskAiSourceData.OneList -> listOf(source.list)
        is DeskAiSourceData.NewList, is DeskAiSourceData.Gone -> emptyList()
    }

    /** Checked and open leaf items: the default fill of every list, or the bound fill of one. */
    private val leaves: List<DeskTask> = when (source) {
        is DeskAiSourceData.OneList -> leavesOf(source.list, source.fill)
        else -> sourceLists.flatMap { list -> list.defaultFill?.let { leavesOf(list, it) }.orEmpty() }
    }

    private val open: List<DeskTask> = leaves.filterNot { it.item.checked }
        .sortedBy { if (it.item.isDeskOverdue(today, input.timeZone)) 0 else 1 }

    /** The local day of every tick in the source, one entry per tick. A folder's own row is not an item. */
    private val doneDays: List<Long> by lazy {
        val folders = sourceLists.associate { list ->
            list.checklist.id to list.checklist.items.filter { it.isFolder }.mapTo(HashSet()) { it.id }
        }
        input.completed.mapNotNull { task ->
            val listFolders = folders[task.checklistId] ?: return@mapNotNull null
            if (task.item.templateItemId?.let { it in listFolders } == true) return@mapNotNull null
            // A clock that was ahead when the item was ticked: such a tick counts as today, not as the future.
            task.item.completedAt?.let { minOf(epochDayOf(it, input.timeZone), today) }
        }
    }

    fun content(): DeskAiContent = when (recipe.measure) {
        DeskAiMeasure.Countdown -> countdown()
        DeskAiMeasure.Done -> done()
        DeskAiMeasure.Progress -> progress()
        DeskAiMeasure.Left -> left()
        DeskAiMeasure.ActiveDays -> activeDays()
    }

    private fun countdown(): DeskAiContent {
        var ticked = false
        val day = when (val target = recipe.target) {
            is DeskAiTarget.Day -> parseDeskAiDay(target.isoDate)?.toEpochDays()
            is DeskAiTarget.Item -> targetTask(target.itemId)?.let { task ->
                ticked = task.item.checked
                dueDay(task)
            }
            DeskAiTarget.NextDue -> open.mapNotNull { dueDay(it) }.filter { it >= today }.minOrNull()
            null -> null
        } ?: return DeskAiContent.TargetGone
        return ready(number = (day - today).toInt(), drawing = DeskAiDrawing(done = 0), targetEpochDay = day, isComplete = ticked)
    }

    /** The answer may name a task of another list than the one the widget shows, so every list is searched. */
    private fun targetTask(itemId: String): DeskTask? =
        leaves.firstOrNull { it.item.id == itemId }
            ?: input.lists.firstNotNullOfOrNull { list ->
                list.defaultFill?.let { leavesOf(list, it) }?.firstOrNull { it.item.id == itemId }
            }

    private fun done(): DeskAiContent {
        val range = periodDays(recipe.period, today)
        // Without a period the ticks are read off the items: old ones have no time of their own.
        val number = if (range == null) leaves.count { it.item.checked } else doneDays.count { it in range }
        val goal = recipe.goal
        return ready(
            number = number,
            drawing = DeskAiDrawing(done = number, ahead = goal?.let { maxOf(it - number, 0) } ?: 0, share = goal?.let { share(number, it) } ?: 0f),
            goal = goal,
            isComplete = goal != null && number >= goal,
        )
    }

    private fun progress(): DeskAiContent {
        val done = leaves.size - open.size
        return ready(
            number = done,
            drawing = DeskAiDrawing(done = done, ahead = open.size, share = share(done, leaves.size)),
            total = leaves.size,
            isComplete = leaves.isNotEmpty() && open.isEmpty(),
        )
    }

    /** With a period: due by the end of it, so what is overdue is still left. An undated item has no period. */
    private fun left(): DeskAiContent {
        val range = periodDays(recipe.period, today)
        val number = if (range == null) open.size else open.count { task -> dueDay(task)?.let { it <= range.last } == true }
        return ready(
            number = number,
            drawing = DeskAiDrawing(done = number, share = if (range == null) share(leaves.size - number, leaves.size) else 0f),
            total = leaves.size.takeIf { range == null },
            isComplete = leaves.isNotEmpty() && number == 0,
        )
    }

    private fun activeDays(): DeskAiContent {
        val range = periodDays(recipe.period, today)
        val number = doneDays.toSet().count { range == null || it in range }
        return ready(number = number, drawing = DeskAiDrawing(done = number))
    }

    private fun ready(
        number: Int,
        drawing: DeskAiDrawing,
        total: Int? = null,
        goal: Int? = null,
        targetEpochDay: Long? = null,
        isComplete: Boolean = false,
    ) = DeskAiContent.Ready(
        number = number,
        drawing = drawing,
        sheet = sheet(),
        total = total,
        goal = goal,
        targetEpochDay = targetEpochDay,
        sourceTitle = when (source) {
            is DeskAiSourceData.OneList -> source.list.checklist.deskTitle(input.inboxTitle)
            is DeskAiSourceData.NewList -> source.name
            is DeskAiSourceData.AllLists, is DeskAiSourceData.Gone -> null
        },
        checklistId = (source as? DeskAiSourceData.OneList)?.list?.checklist?.id,
        // Ticks in another fill of the list are data too: a list with an empty default fill is not "None yet" then.
        sourceIsEmpty = leaves.isEmpty() && doneDays.isEmpty(),
        isComplete = isComplete,
    )

    private fun sheet(): DeskAiSheetData = when (recipe.sheet) {
        DeskAiSheet.Rows -> DeskAiSheetData.Rows(open)
        DeskAiSheet.Week -> DeskAiSheetData.Week(marks(DeskAiPeriod.Week), openToday())
        DeskAiSheet.Month -> DeskAiSheetData.Month(marks(DeskAiPeriod.Month), openToday())
    }

    private fun marks(period: DeskAiPeriod): List<DeskAiDay> {
        val done = doneDays.toSet()
        return periodDays(period, today).orEmpty().map { day ->
            DeskAiDay(epochDay = day, isDone = day in done, isToday = day == today, isAhead = day > today)
        }
    }

    private fun openToday(): DeskTask? = open.filter { dueDay(it) == today }.minByOrNull { it.dueAtMillis ?: Long.MAX_VALUE }

    private fun dueDay(task: DeskTask): Long? = task.dueAtMillis?.let { epochDayOf(it, input.timeZone) }

    private fun share(part: Int, whole: Int): Float = if (whole <= 0) 0f else (part.toFloat() / whole).coerceIn(0f, 1f)

    private fun leavesOf(list: DeskListData, fill: ChecklistFill) =
        fill.leafItems(list.checklist).map { item ->
            DeskTask(item = item, checklistId = list.checklist.id, listTitle = list.checklist.deskTitle(input.inboxTitle), fillId = fill.id)
        }
}

private fun LongRange?.orEmpty(): Iterable<Long> = this ?: emptyList()
