package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.PendingRepeatConfig
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/**
 * The chips of a draft (the answer to "when" and the star) as one line, for a draft that has to outlive
 * its screen or the process. Null = no chip is on. The recognised date is left out: the words that spell
 * it travel in the text and are read again.
 */
fun TaskDraft.chipsToWire(): String? {
    val preset = reminderPreset
    val at = reminderAt
    val repeats = repeat
    val answer = when {
        repeats != null -> REPEAT + repeats.toWire()
        preset != null && preset != ItemCreateReminderPreset.CUSTOM -> PRESET + preset.name
        at != null -> AT + at
        dueDismissed -> NO_DATE
        else -> ""
    }
    return ((if (important) IMPORTANT else "") + answer).ifEmpty { null }
}

/** The draft with the chips of [wire] on; null when [wire] cannot be read, for the caller to log. */
fun TaskDraft.withChipsFromWire(wire: String, now: Instant, timeZone: TimeZone): TaskDraft? {
    val base = copy(important = wire.startsWith(IMPORTANT))
    val answer = wire.removePrefix(IMPORTANT)
    return when {
        answer.isEmpty() -> base
        answer == NO_DATE -> base.copy(dueDismissed = true)
        answer.startsWith(AT) -> answer.removePrefix(AT).toLongOrNull()?.let { base.withCustomReminder(it) }
        answer.startsWith(PRESET) -> ItemCreateReminderPreset.entries
            .firstOrNull { it.name == answer.removePrefix(PRESET) }
            ?.let { base.copy(reminderPreset = null).withPreset(it, now, timeZone) }
        answer.startsWith(REPEAT) -> repeatFromWire(answer.removePrefix(REPEAT))?.let { base.withRepeat(it) }
        else -> null
    }
}

private fun PendingRepeatConfig.toWire(): String = listOf(
    type.name,
    interval,
    weekDays.sorted().joinToString("."),
    timeHour,
    timeMinute,
    resetChecks,
    isCustom,
    when (val end = endCondition) {
        RepeatEndCondition.Never -> ""
        is RepeatEndCondition.UntilDate -> UNTIL + end.dateMillis
        is RepeatEndCondition.AfterCount -> COUNT + end.maxCount
    },
).joinToString(",")

private fun repeatFromWire(wire: String): PendingRepeatConfig? {
    val parts = wire.split(",")
    if (parts.size != REPEAT_PARTS) return null
    val end = parts[7]
    return PendingRepeatConfig(
        type = RepeatType.entries.firstOrNull { it.name == parts[0] } ?: return null,
        interval = parts[1].toIntOrNull() ?: return null,
        weekDays = parts[2].split(".").filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: return null }.toSet(),
        timeHour = parts[3].toIntOrNull()?.takeIf { it in 0..23 } ?: return null,
        timeMinute = parts[4].toIntOrNull()?.takeIf { it in 0..59 } ?: return null,
        resetChecks = parts[5].toBooleanStrictOrNull() ?: return null,
        isCustom = parts[6].toBooleanStrictOrNull() ?: return null,
        endCondition = when {
            end.isEmpty() -> RepeatEndCondition.Never
            end.startsWith(UNTIL) -> RepeatEndCondition.UntilDate(end.removePrefix(UNTIL).toLongOrNull() ?: return null)
            end.startsWith(COUNT) -> RepeatEndCondition.AfterCount(end.removePrefix(COUNT).toIntOrNull() ?: return null)
            else -> return null
        },
    )
}

private const val IMPORTANT = "!"
private const val NO_DATE = "none"
private const val AT = "at:"
private const val PRESET = "preset:"
private const val REPEAT = "repeat:"
private const val UNTIL = "until="
private const val COUNT = "count="
private const val REPEAT_PARTS = 8
