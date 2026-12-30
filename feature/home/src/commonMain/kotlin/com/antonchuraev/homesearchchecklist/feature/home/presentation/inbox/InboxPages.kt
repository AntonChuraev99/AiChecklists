package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxDisplayOptions
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxSort
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isDoneForGood
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.OptimisticTicks

// The pager's pages between the database and the screen. A page, a row or a list that did not change
// keeps its instance on every step: Compose skips what is the same object.

/** This page, made of the [previous] page's own objects wherever they are equal. */
internal fun InboxPage.reusing(previous: InboxPage?): InboxPage {
    if (previous == null) return this
    if (this == previous) return previous
    if (tasks == previous.tasks) return copy(tasks = previous.tasks)
    val rows = previous.tasks.associateBy { it.fillItemId }
    return copy(tasks = tasks.map { task -> rows[task.fillItemId]?.takeIf { it == task } ?: task })
}

/** These pages, made of [previous]'s own objects wherever they are equal; the same list when nothing changed. */
internal fun List<InboxPage>.reusing(previous: List<InboxPage>?): List<InboxPage> {
    if (previous == null) return this
    val byId = previous.associateBy { it.checklistId }
    val pages = map { it.reusing(byId[it.checklistId]) }
    return if (pages.sameAs(previous)) previous else pages
}

private fun List<InboxPage>.sameAs(other: List<InboxPage>): Boolean = size == other.size && indices.all { this[it] === other[it] }

/** These pages with the ticks the database has not shown yet; keyed by the task's id. */
internal fun OptimisticTicks.over(stored: List<InboxPage>): List<InboxPage> = if (keys.isEmpty()) stored else stored.map(::over)

private fun OptimisticTicks.over(page: InboxPage): InboxPage {
    var doneForGood = 0
    val tasks = page.tasks.map { task ->
        val item = over(task.fillItemId, task.item)
        if (item === task.item) return@map task
        doneForGood += (if (item.isDoneForGood()) 1 else 0) - (if (task.item.isDoneForGood()) 1 else 0)
        InboxTask(item)
    }
    if (tasks.indices.all { tasks[it] === page.tasks[it] }) return page
    return page.copy(tasks = tasks, menu = page.menu.copy(completedCount = page.menu.completedCount + doneForGood))
}

/** Gone counts too: an auto-deleted task. */
internal fun List<InboxPage>.showsAlready(taskId: String, checked: Boolean): Boolean =
    firstNotNullOfOrNull { page -> page.tasks.firstOrNull { it.fillItemId == taskId } }.let { it == null || it.checked == checked }

/**
 * The pages as the list shows them, counted once per change of the pages or the options, whoever asks.
 * Main thread only.
 */
internal class DisplayedPages {
    private var source: List<InboxPage>? = null
    private var options: InboxDisplayOptions? = null
    private var shown: List<InboxPage> = emptyList()

    /** What each page was made of and what came out, by list id. */
    private var made: Map<Long, Pair<InboxPage, InboxPage>> = emptyMap()

    private var targetsOf: List<InboxPage>? = null
    private var targetsWithout: Long? = null
    private var targets: List<InboxPage> = emptyList()

    fun of(pages: List<InboxPage>, options: InboxDisplayOptions): List<InboxPage> {
        if (pages === source && options == this.options) return shown
        val sameOptions = options == this.options
        val next = pages.map { page ->
            val before = made[page.checklistId]
            if (sameOptions && before?.first === page) before.second else page.applyDisplayOptions(options).reusing(before?.second)
        }
        made = pages.indices.associate { i -> pages[i].checklistId to (pages[i] to next[i]) }
        shown = if (next.sameAs(shown)) shown else next
        source = pages
        this.options = options
        return shown
    }

    /** Where a task of [currentId]'s page can move: every other project. */
    fun moveTargets(shown: List<InboxPage>, currentId: Long?): List<InboxPage> {
        if (shown !== targetsOf || currentId != targetsWithout) {
            targets = shown.filter { !it.isInbox && it.checklistId != currentId }
            targetsOf = shown
            targetsWithout = currentId
        }
        return targets
    }
}

/**
 * Projects one page through the display options: hide completed, then reorder.
 *
 * A projection only — nothing here writes back. [InboxSort.MANUAL] returns the list untouched
 * BECAUSE that is already the stored template order; re-sorting by anything else and persisting
 * it would rewrite the order the detail screen, the widget and MCP all read.
 *
 * `sortedBy`/`sortedByDescending` are stable in Kotlin, so ties inside NAME and PRIORITY keep
 * manual order rather than shuffling between emissions.
 */
internal fun InboxPage.applyDisplayOptions(options: InboxDisplayOptions): InboxPage {
    val visible = if (options.showCompleted || tasks.none { it.checked }) tasks else tasks.filterNot { it.checked }
    val ordered = when (options.sort) {
        InboxSort.MANUAL -> visible
        // Case-insensitive: an A/a split reads as a broken sort, not as a rule.
        InboxSort.NAME -> visible.sortedBy { it.text.lowercase() }
        InboxSort.PRIORITY -> visible.sortedByDescending { it.priority }
    }
    return if (ordered === tasks) this else copy(tasks = ordered)
}
