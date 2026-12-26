package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParser
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.titleWithoutDate
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * What the task is called: [TaskDraft.text] without the words its date was read from, as in the field of a
 * project. The date is on the row, so "Call Mum tomorrow at 9" would say it twice, and tomorrow it would lie.
 *
 * The text stays whole when the date came from a chip or was dismissed, and whenever the shared rule says so.
 */
fun TaskDraft.titleWithoutDate(
    parser: SmartDateParser,
    now: Instant = Clock.System.now(),
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): String {
    val staged = parsedToken?.takeIf { (reminderPreset == null || typedOverChip() != null) && repeat == null && !dueDismissed } ?: return text.trim()
    return titleWithoutDate(text, staged, parser, now, timeZone)
}
