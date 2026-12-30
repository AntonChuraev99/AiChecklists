package com.antonchuraev.homesearchchecklist.desingsystem.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.next_task_done
import aichecklists.core.designsystem.generated.resources.next_task_later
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import org.jetbrains.compose.resources.stringResource

/**
 * The next timed task as one coloured line of Home: when, what, and a round "done" button.
 *
 * The card opens the task; the button is its own node. White on [containerColor] — pass a deep fill
 * ([GistiColors.projectSolid] / [GistiColors.inboxSolid]), never a pale tint.
 *
 * @param doneDescription spoken label of the check, e.g. "Mark “Call mum” as done".
 */
@Composable
fun NextTaskCardCompact(
    title: String,
    timeText: String,
    containerColor: Color,
    onClick: () -> Unit,
    onDone: () -> Unit,
    doneDescription: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("next_task_open")
            .semantics { role = Role.Button },
        shape = AppShapeTokens.Group,
        color = containerColor,
        contentColor = GistiColors.onSolid,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 20.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            ) {
                TimeLine(timeText)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                onClick = onDone,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("next_task_done")
                    .semantics {
                        role = Role.Button
                        contentDescription = doneDescription
                    },
                shape = CircleShape,
                color = GistiColors.onSolid,
                contentColor = containerColor,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null, // carried by the button node
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }
    }
}

/**
 * The next timed task as the hero of "My day": when and how soon, the task itself, "Done" and
 * "Move to 09:40". An overdue task says so in [timeText]; the colour does not change.
 *
 * @param laterTime the time [onLater] moves the task to: the button promises the result, not a shift.
 */
@Composable
fun NextTaskCardFull(
    title: String,
    timeText: String,
    containerColor: Color,
    onClick: () -> Unit,
    onDone: () -> Unit,
    laterTime: String,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("next_task_open")
            .semantics { role = Role.Button },
        shape = AppShapeTokens.Group,
        color = containerColor,
        contentColor = GistiColors.onSolid,
    ) {
        Column(Modifier.padding(20.dp)) {
            TimeLine(timeText)
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            NextTaskActions(containerColor, laterTime, onDone, onLater)
        }
    }
}

/** "17:00, in 40 minutes". */
@Composable
private fun TimeLine(text: String) = Text(text = text, style = MaterialTheme.typography.labelLarge)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NextTaskActions(containerColor: Color, laterTime: String, onDone: () -> Unit, onLater: () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            onClick = onDone,
            modifier = Modifier.testTag("next_task_done").semantics { role = Role.Button },
            shape = AppShapeTokens.Pill,
            color = GistiColors.onSolid,
            contentColor = containerColor,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .padding(start = 14.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
                Text(stringResource(Res.string.next_task_done), style = MaterialTheme.typography.labelLarge)
            }
        }
        Surface(
            onClick = onLater,
            modifier = Modifier.testTag("next_task_later").semantics { role = Role.Button },
            shape = AppShapeTokens.Pill,
            color = Color.Transparent,
            contentColor = GistiColors.onSolid,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(stringResource(Res.string.next_task_later, laterTime), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
