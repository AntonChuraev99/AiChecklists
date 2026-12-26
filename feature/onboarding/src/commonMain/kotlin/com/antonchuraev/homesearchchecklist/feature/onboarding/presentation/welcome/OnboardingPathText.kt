package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import androidx.compose.foundation.layout.size
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** `480` as `08:00`, like every other time in the app. */
internal fun clockOf(minutes: Int): String =
    "${(minutes / 60).toString().padStart(2, '0')}:${(minutes % 60).toString().padStart(2, '0')}"

internal fun clockAt(at: Long, zone: TimeZone = TimeZone.currentSystemDefault()): String =
    Instant.fromEpochMilliseconds(at).toLocalDateTime(zone).let { clockOf(it.hour * 60 + it.minute) }

/** A sentence and where the person's own words stand in it, in the order of the values. */
internal data class FilledSentence(val text: String, val values: List<IntRange>)

/**
 * Puts [values] in the places of [marks] in [template]. The words around them are one string of the translation, so
 * the values keep their place in any language.
 */
internal fun fillSentence(template: String, marks: List<String>, values: List<String>): FilledSentence {
    val places = marks.indices.filter { marks[it] in template }.sortedBy { template.indexOf(marks[it]) }
    val spots = arrayOfNulls<IntRange>(marks.size)
    val text = StringBuilder()
    var from = 0
    places.forEach { i ->
        val at = template.indexOf(marks[i])
        text.append(template, from, at)
        spots[i] = text.length until text.length + values[i].length
        text.append(values[i])
        from = at + marks[i].length
    }
    text.append(template, from, template.length)
    return FilledSentence(text.toString(), spots.filterNotNull())
}

/** [name] whole when it [fits], else its longest start that does, with an ellipsis. */
internal fun fitName(name: String, fits: (String) -> Boolean): String {
    if (fits(name)) return name
    fun cut(length: Int): String {
        val start = name.take(length).let { if (it.isNotEmpty() && it.last().isHighSurrogate()) it.dropLast(1) else it }
        return start.trimEnd(' ', ',', '.', ':', ';') + "…"
    }
    var low = 1
    var high = name.length - 1
    while (low < high) {
        val middle = (low + high + 1) / 2
        if (fits(cut(middle))) low = middle else high = middle - 1
    }
    return cut(low)
}
