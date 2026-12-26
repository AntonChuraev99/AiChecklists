package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.item_priority_action
import aichecklists.core.designsystem.generated.resources.task_reminder_off
import aichecklists.core.designsystem.generated.resources.task_sheet_attachments
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What a screen reader says for a row's details zone. The invisible zones of a row lie over its words, and
 * Android drops covered nodes from the accessibility tree, so the zone has to say them itself.
 */
@Composable
internal fun rowSpeech(
    title: String,
    due: TaskWhen?,
    important: Boolean,
    attachments: Int,
): String = listOfNotNull(
    title,
    due?.time?.takeIf { it.isNotEmpty() },
    due?.clock,
    due?.note,
    if (due?.alarmOff == true) stringResource(Res.string.task_reminder_off) else null,
    if (important) stringResource(Res.string.item_priority_action) else null,
    if (attachments > 0) pluralStringResource(Res.plurals.task_sheet_attachments, attachments, attachments) else null,
).joinToString(", ")
