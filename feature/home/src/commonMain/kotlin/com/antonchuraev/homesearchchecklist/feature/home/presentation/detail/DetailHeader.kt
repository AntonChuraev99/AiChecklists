package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.back
import aichecklists.core.designsystem.generated.resources.detail_progress_content_description
import aichecklists.core.designsystem.generated.resources.more_options
import aichecklists.core.designsystem.generated.resources.project_look_title
import aichecklists.core.designsystem.generated.resources.reminder_set_reminder
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMark
import com.antonchuraev.homesearchchecklist.desingsystem.components.SegmentedProgress
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.DueLabelForm
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.DueLabelStyle
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.label
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.resolveDueLabel
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.timePart
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource

/** The "back" of the v2 project screen. */
@Composable
internal fun DetailBackButton(onClick: () -> Unit) =
    BarIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back), onClick)

/** The one action of the bar: the project sheet, which holds sharing and the reminder. */
@Composable
internal fun DetailActions(onMore: () -> Unit) =
    BarIcon(Icons.Filled.MoreVert, stringResource(Res.string.more_options), onMore)

@Composable
private fun BarIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
    }
}

/**
 * The large title of a project (or of one of its folders) with its progress. The name wraps in full
 * here; the bar shows it on one line once it has scrolled away.
 *
 * @param projectName drawn small above a folder's [title]; null at the project's own level.
 * @param reminder when the project itself rings ([reminderForms]); empty = no line.
 * @param onMarkClick opens "Colour and emoji"; the mark is drawn only for a chosen colour or emoji.
 * @param onTitleBottomChanged bottom edge of the title inside this header, px.
 */
@Composable
internal fun DetailHeader(
    checklistId: Long,
    title: String,
    projectName: String?,
    colorIndex: Int?,
    emoji: String?,
    done: Int,
    total: Int,
    reminder: List<DueLabelForm>,
    onMarkClick: (() -> Unit)?,
    onReminderClick: () -> Unit,
    onTitleBottomChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 4dp over the list's own 16dp: the title stands on the 20dp edge of every large header.
    Column(modifier.fillMaxWidth().padding(horizontal = AppDimens.SpacingXs)) {
        if (projectName != null) {
            Text(
                text = projectName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
            modifier = Modifier.onGloballyPositioned {
                onTitleBottomChanged((it.positionInParent().y + it.size.height).toInt())
            },
        ) {
            if (onMarkClick != null && (colorIndex != null || !emoji.isNullOrBlank())) {
                val label = stringResource(Res.string.project_look_title)
                ProjectMark(
                    colorIndex = colorIndex,
                    emoji = emoji,
                    autoKey = checklistId,
                    size = 44.dp,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button, onClick = onMarkClick)
                        .semantics { contentDescription = label },
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
        if (reminder.isNotEmpty()) ProjectReminderLine(reminder, onReminderClick)
        if (total > 0) {
            val progress = stringResource(Res.string.detail_progress_content_description, done, total)
            SegmentedProgress(
                done = done,
                total = total,
                color = GistiColors.projectContent(checklistId, colorIndex),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                height = 8.dp,
                gap = 5.dp,
                modifier = Modifier
                    .padding(top = AppDimens.SpacingSm, bottom = 4.dp)
                    .clearAndSetSemantics { contentDescription = progress },
            )
        }
    }
}

/** A bell and when it rings; a tap opens the reminder sheet. */
@Composable
private fun ProjectReminderLine(reminder: List<DueLabelForm>, onClick: () -> Unit) {
    val action = stringResource(Res.string.reminder_set_reminder)
    val words = reminder.map { it.label() }.joinToString(" · ")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick)
            .testTag("detail_reminder")
            .heightIn(min = AppDimens.MinTouchTarget),
    ) {
        Icon(
            imageVector = Icons.Outlined.Notifications,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = words,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * When the project itself reminds, soonest words first: its date, then its repeat. Empty = nothing will
 * ring: a date that has passed and a series that ran out are not news under a title.
 */
internal fun Checklist.reminderForms(nowMillis: Long, timeZone: TimeZone = TimeZone.currentSystemDefault()): List<DueLabelForm> {
    val date = reminderAt?.takeIf { it > nowMillis }?.let { at ->
        val short = resolveDueLabel(at, repeatRule = null, nowMillis = nowMillis, timeZone = timeZone)?.form
        // The short form of a far date drops the hour.
        if (short?.timePart() != null) {
            short
        } else {
            resolveDueLabel(at, null, nowMillis = nowMillis, style = DueLabelStyle.Absolute, timeZone = timeZone)?.form
        }
    }
    val repeat = repeatRule?.takeIf { repeatNextAt != null }?.let {
        resolveDueLabel(null, it, repeatTimeOfDayMinutes, repeatNextAt, nowMillis, DueLabelStyle.Absolute, timeZone)?.form
    }
    return listOfNotNull(date, repeat)
}
