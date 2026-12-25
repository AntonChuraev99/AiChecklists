package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

/**
 * Rows of the one card of the v2 project screen, top to bottom: the open rows, the "Completed" toggle
 * (when there is something under it), then the completed rows while they are expanded.
 */
internal data class DetailCard(val openRows: Int, val completedRows: Int, val completedExpanded: Boolean) {
    /** Place of the "Completed" toggle in the card. */
    val toggleIndex: Int get() = openRows

    val size: Int get() = when {
        completedRows == 0 -> openRows
        completedExpanded -> openRows + 1 + completedRows
        else -> openRows + 1
    }

    fun completedIndex(row: Int): Int = openRows + 1 + row
}

/**
 * Lazy-list index of the item [id], or null when the list does not draw it.
 *
 * @param leadingItems list items before the first row (the header, the "all fills" card).
 */
internal fun detailItemIndex(id: String, openIds: List<String>, completedIds: List<String>, leadingItems: Int): Int? {
    val open = openIds.indexOf(id)
    if (open >= 0) return leadingItems + open
    val completed = completedIds.indexOf(id)
    if (completed < 0) return null
    return leadingItems + DetailCard(openIds.size, completedIds.size, completedExpanded = true).completedIndex(completed)
}
