package com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview

import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.FoundItemDate
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill

/**
 * One row of the review. [included] is what will be saved, [alreadyThere] means the chosen project
 * has the same thing still to do. [date] is what will be set for the item; the row then shows the title
 * without those words.
 */
data class ReviewRow(
    val text: String,
    val included: Boolean,
    val alreadyThere: Boolean,
    val date: FoundItemDate? = null,
) {
    val title: String get() = date?.title ?: text
}

/**
 * Two texts that differ only in case, spaces and punctuation get the same key: "Oat milk" and
 * "oat-milk!". Anything between two digits stays, or "1.5 kg" would match "15 kg". Vowel signs and
 * emoji stay as well: they carry meaning.
 */
internal fun matchKey(text: String): String {
    val source = text.trim().lowercase()
    val key = buildString {
        source.forEachIndexed { index, char ->
            val ignored = char.isWhitespace() || char.category in IgnoredCategories
            if (!ignored) {
                append(char)
            } else if (source.getOrNull(index - 1)?.isDigit() == true && source.getOrNull(index + 1)?.isDigit() == true) {
                append(char)
            }
        }
    }
    // A text of punctuation only ("???") still has to match itself and nothing else.
    return key.ifEmpty { source }
}

private val IgnoredCategories = setOf(
    CharCategory.DASH_PUNCTUATION,
    CharCategory.START_PUNCTUATION,
    CharCategory.END_PUNCTUATION,
    CharCategory.CONNECTOR_PUNCTUATION,
    CharCategory.OTHER_PUNCTUATION,
    CharCategory.INITIAL_QUOTE_PUNCTUATION,
    CharCategory.FINAL_QUOTE_PUNCTUATION,
    CharCategory.CONTROL,
)

/** The project the list is offered to: only one with the very same name, never a guess. */
internal fun projectNamed(name: String, projects: List<Checklist>): Checklist? {
    val key = matchKey(name)
    if (key.isEmpty()) return null
    return projects.filter { matchKey(it.name) == key }.singleOrNull()
}

/** Keys of what is still to do in [project]. Ticked items are done, so they never block a new one. */
internal fun openItemKeys(project: Checklist, defaultFill: ChecklistFill?): Set<String> {
    if (defaultFill == null) return project.items.filterNot { it.isFolder }.mapTo(mutableSetOf()) { matchKey(it.text) }
    val folderIds = project.items.filter { it.isFolder }.mapTo(mutableSetOf()) { it.id }
    return defaultFill.items
        .filter { !it.checked && it.templateItemId !in folderIds }
        .mapTo(mutableSetOf()) { matchKey(it.text) }
}

/**
 * [choices] are the user's own taps, one per text, null = not touched. An untouched row is on, unless
 * the project already has it; a tap always wins, also after the project changes.
 */
internal fun reviewRows(texts: List<String>, choices: List<Boolean?>, openKeys: Set<String>): List<ReviewRow> =
    texts.mapIndexed { index, text ->
        val alreadyThere = matchKey(text) in openKeys
        ReviewRow(text, included = choices.getOrNull(index) ?: !alreadyThere, alreadyThere = alreadyThere)
    }

/** The dates of [rows] as they will be set: only for what is saved, in order, and at most [left] (null = any number). */
internal fun rowsWithDates(rows: List<ReviewRow>, dates: Map<String, FoundItemDate>, left: Int?): List<ReviewRow> {
    var free = left ?: Int.MAX_VALUE
    return rows.map { row ->
        val date = dates[row.text]?.takeIf { row.included && free > 0 } ?: return@map row
        free--
        row.copy(date = date)
    }
}

/** How many more items fit into [project] (null = a new list) under the Remote Config [maxItems]. */
internal fun roomFor(project: Checklist?, maxItems: Int): Int =
    (maxItems - (project?.items?.count { !it.isFolder } ?: 0)).coerceAtLeast(0)
