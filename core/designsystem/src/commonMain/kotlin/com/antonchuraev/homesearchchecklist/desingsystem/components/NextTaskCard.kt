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
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
 * The next timed task as the hero of "My day": where it lives, how soon, the task itself, "Done",
 * "1 hour later" and a large time.
 *
 * The time shares the button line only while it fits there; on a narrow phone, a large font or a
 * long language it takes its own line above the buttons. An overdue task says so in [relativeText];
 * the colour does not change.
 */
@Composable
fun NextTaskCardFull(
    title: String,
    projectName: String,
    relativeText: String,
    timeText: String,
    containerColor: Color,
    onClick: () -> Unit,
    onDone: () -> Unit,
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
        Column(Modifier.padding(start = 20.dp, top = 18.dp, end = 18.dp, bottom = 18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = projectName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // Not weighted: "how soon" keeps its words, a long list name gives way.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = relativeText,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
            )
            ActionsWithTime(
                time = {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.headlineLarge,
                        maxLines = 1,
                    )
                },
                actions = { NextTaskActions(containerColor, onDone, onLater) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NextTaskActions(containerColor: Color, onDone: () -> Unit, onLater: () -> Unit) {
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
            color = GistiColors.onSolid.copy(alpha = LaterFillAlpha),
            contentColor = GistiColors.onSolid,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(stringResource(Res.string.next_task_later), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * Buttons at the start and the time at the end of one line, or the time above the buttons when the
 * two do not fit. Decided in measure from the real widths, so it covers the font scale, the screen
 * width and the language with one rule.
 */
@Composable
private fun ActionsWithTime(
    time: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    // Boxes, so each slot is exactly one measurable. Time first: it is also read first.
    Layout(
        content = {
            Box { time() }
            Box { actions() }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { (timeSlot, actionSlot), constraints ->
        val gap = 12.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val sideBySide = timeSlot.maxIntrinsicWidth(loose.maxHeight) + gap +
            actionSlot.maxIntrinsicWidth(loose.maxHeight) <= loose.maxWidth
        val timePlaceable = timeSlot.measure(loose)
        val actionPlaceable = actionSlot.measure(
            if (sideBySide) loose.copy(maxWidth = loose.maxWidth - timePlaceable.width - gap) else loose,
        )
        val width = constraints.maxWidth
        if (sideBySide) {
            val height = maxOf(timePlaceable.height, actionPlaceable.height)
            layout(width, height) {
                actionPlaceable.placeRelative(0, (height - actionPlaceable.height) / 2)
                timePlaceable.placeRelative(
                    width - timePlaceable.width,
                    (height - timePlaceable.height) / 2,
                )
            }
        } else {
            layout(width, timePlaceable.height + gap + actionPlaceable.height) {
                timePlaceable.placeRelative(0, 0)
                actionPlaceable.placeRelative(0, timePlaceable.height + gap)
            }
        }
    }
}

/** White at 18% over a deep fill keeps the white label above 4.5:1 on every solid. */
private const val LaterFillAlpha = 0.18f
