package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_choice_action_add
import aichecklists.core.designsystem.generated.resources.chat_task_no_date
import aichecklists.core.designsystem.generated.resources.due_rail_clear_a11y
import aichecklists.core.designsystem.generated.resources.inbox_title
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppChatColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatTaskSuggestion
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.label
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.resolveDueLabel
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource

/**
 * The draft as a task, above the composer: one tap adds it to the Inbox without the AI and without
 * credits. Quiet on purpose, sending the message stays the main action.
 *
 * @param onClearDate The cross beside a recognised date.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatTaskCard(
    task: ChatTaskSuggestion,
    onAdd: () -> Unit,
    onClearDate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val due = remember(task.date) {
        task.date?.let { resolveDueLabel(it.at, repeatRule = null, nowMillis = Clock.System.now().toEpochMilliseconds()) }
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = AppChatColors.raised(),
        border = BorderStroke(1.dp, AppChatColors.contentOutline()),
        modifier = modifier
            .fillMaxWidth()
            .padding(start = AppDimens.SpacingMd, end = AppDimens.SpacingMd, top = AppDimens.SpacingSm)
            .testTag("chat_task_card"),
    ) {
        // Large text: Add goes under the words, beside them it would break the task mid-word.
        val stacked = LocalDensity.current.fontScale >= 1.3f
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
            modifier = Modifier.padding(start = AppDimens.SpacingLg, end = AppDimens.SpacingSm, top = 4.dp, bottom = 4.dp),
        ) {
            // A picture of the task's checkbox, not a control: there is nothing to tick yet.
            Box(modifier = Modifier.size(22.dp).border(2.dp, scheme.outline, CircleShape))
            Column(modifier = Modifier.weight(1f).padding(vertical = AppDimens.SpacingSm)) {
                Text(
                    text = task.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                ) {
                    if (due != null) {
                        val clear = stringResource(Res.string.due_rail_clear_a11y)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClickLabel = clear, onClick = onClearDate)
                                .heightIn(min = 48.dp)
                                .testTag("chat_task_date"),
                        ) {
                            Text(due.label(), style = MaterialTheme.typography.bodyMedium, color = scheme.primary)
                            Icon(
                                imageVector = GistiIcons.Close,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(Res.string.chat_task_no_date),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = stringResource(Res.string.inbox_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                if (stacked) AddPill(task.text, onAdd)
            }
            if (!stacked) AddPill(task.text, onAdd)
        }
    }
}

@Composable
private fun AddPill(taskText: String, onAdd: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val add = stringResource(Res.string.chat_choice_action_add)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onAdd)
            .heightIn(min = 48.dp)
            .semantics { contentDescription = "$add: $taskText" }
            .testTag("chat_task_add"),
    ) {
        Surface(shape = CircleShape, color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer) {
            Text(
                text = add,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = AppDimens.SpacingLg, vertical = 10.dp),
            )
        }
    }
}
