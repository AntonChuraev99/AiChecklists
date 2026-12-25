package com.antonchuraev.homesearchchecklist.feature.home.presentation.projects

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.main_error_description
import aichecklists.core.designsystem.generated.resources.main_error_retry
import aichecklists.core.designsystem.generated.resources.main_error_title
import aichecklists.core.designsystem.generated.resources.project_look_title
import aichecklists.core.designsystem.generated.resources.projects_add_checklist
import aichecklists.core.designsystem.generated.resources.projects_complete
import aichecklists.core.designsystem.generated.resources.projects_count
import aichecklists.core.designsystem.generated.resources.projects_empty_description
import aichecklists.core.designsystem.generated.resources.projects_next
import aichecklists.core.designsystem.generated.resources.projects_no_items
import aichecklists.core.designsystem.generated.resources.projects_progress
import aichecklists.core.designsystem.generated.resources.projects_reminder_count
import aichecklists.core.designsystem.generated.resources.projects_title
import aichecklists.core.designsystem.generated.resources.templates_title
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.ChecklistRtl
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsScreens
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppLargeHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.EmptyState
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectLookSheet
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMark
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMarkDefaults
import com.antonchuraev.homesearchchecklist.desingsystem.components.SegmentedProgress
import com.antonchuraev.homesearchchecklist.desingsystem.components.StartActionRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppScaffold
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsToolbarAction
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * The v2 "Projects" tab: one card per checklist (mark with the open count, name, next task,
 * progress), then "New project" and the templates.
 *
 * @param contentBottomPadding inset the v2 shell reserves for whatever it draws over this screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(
    state: ProjectsScreenState,
    onIntent: (ProjectsIntent) -> Unit,
    contentBottomPadding: Dp = 0.dp,
    /**
     * Analytics `source` for the AI-credits chip in the header; **null draws no chip**. Hosts pass
     * [CreditsChipSource.V2_PROJECTS]; null keeps previews and screenshot tests Koin-free.
     */
    creditsSource: String? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val analyticsTracker: AnalyticsTracker = koinInject()
    LaunchedEffect(Unit) { analyticsTracker.screenView(AnalyticsScreens.PROJECTS) }

    val content = state as? ProjectsScreenState.Content

    AppScaffold(
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = contentBottomPadding)) },
    ) {
        // fill, then wrapContentWidth, then the cap: fillMaxSize pins the minimum width to the pane,
        // so the cap alone would be coerced away.
        Column(
            Modifier
                .fillMaxSize()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .adaptiveContentWidth(),
        ) {
            ProjectsHeader(content, creditsSource, onIntent)
            when {
                // The read failed: never an empty list, which would claim the user has no projects.
                state is ProjectsScreenState.Error -> EmptyState(
                    icon = Icons.Outlined.ErrorOutline,
                    title = stringResource(Res.string.main_error_title),
                    description = stringResource(Res.string.main_error_description),
                    action = {
                        AppButton(
                            text = stringResource(Res.string.main_error_retry),
                            onClick = { onIntent(ProjectsIntent.OnRetry) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                )

                content == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }

                content.projects.isEmpty() -> EmptyProjects(contentBottomPadding, onIntent)
                else -> ProjectList(content.projects, contentBottomPadding, onIntent)
            }
        }
    }

    content?.look?.let { look ->
        ProjectLookSheet(
            name = look.name,
            autoKey = look.checklistId,
            colorIndex = look.colorIndex,
            emoji = look.emoji,
            onColorChange = { onIntent(ProjectsIntent.OnProjectColorSelected(it)) },
            onEmojiChange = { onIntent(ProjectsIntent.OnProjectEmojiSelected(it)) },
            onDismiss = { onIntent(ProjectsIntent.OnProjectLookDismiss) },
        )
    }
}

@Composable
private fun ProjectsHeader(
    content: ProjectsScreenState.Content?,
    creditsSource: String?,
    onIntent: (ProjectsIntent) -> Unit,
) {
    val count = content?.projects?.size ?: 0
    AppLargeHeader(
        // Lists, not tasks: a task total here would be a second opinion about the Inbox's numbers.
        overline = if (count > 0) pluralStringResource(Res.plurals.projects_count, count, count) else null,
        title = stringResource(Res.string.projects_title),
        actions = {
            // Unconditional, unlike "+": a new user's small wallet runs out first.
            if (creditsSource != null) CreditsToolbarAction(source = creditsSource)
            // The empty state has its own create row.
            if (count > 0) {
                IconButton(onClick = { onIntent(ProjectsIntent.OnCreateChecklistClick) }) {
                    Icon(
                        imageVector = GistiIcons.Plus,
                        contentDescription = stringResource(Res.string.projects_add_checklist),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
    )
}

@Composable
private fun EmptyProjects(contentBottomPadding: Dp, onIntent: (ProjectsIntent) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
            .padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingXl + contentBottomPadding),
    ) {
        Text(
            text = stringResource(Res.string.projects_empty_description),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppDensity.GroupRowPaddingHorizontal).padding(bottom = AppDimens.SpacingLg),
        )
        StartActionRow(
            icon = Icons.Filled.Add,
            // The SAME id the "+" in the header uses: one action, one name.
            text = stringResource(Res.string.projects_add_checklist),
            onClick = { onIntent(ProjectsIntent.OnCreateChecklistClick) },
            position = GroupPosition.Single,
        )
        TemplatesRow(onIntent)
    }
}

@Composable
private fun TemplatesRow(onIntent: (ProjectsIntent) -> Unit, modifier: Modifier = Modifier) {
    StartActionRow(
        icon = Icons.Outlined.ChecklistRtl,
        text = stringResource(Res.string.templates_title),
        onClick = { onIntent(ProjectsIntent.OnTemplatesClick) },
        position = GroupPosition.Single,
        modifier = modifier.padding(top = AppDimens.SpacingMd),
    )
}

@Composable
private fun ProjectList(projects: List<ProjectRow>, contentBottomPadding: Dp, onIntent: (ProjectsIntent) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // No horizontal padding and no spacedBy: the gutter and half of each gap belong to the row's
        // own click band, so every pixel of the list opens a project.
        contentPadding = PaddingValues(top = CardHalfGap, bottom = AppDimens.SpacingXl + contentBottomPadding),
    ) {
        items(projects, key = { it.checklistId }) { project ->
            ProjectCard(
                project = project,
                onClick = { onIntent(ProjectsIntent.OnProjectClick(project.checklistId)) },
                onLook = { onIntent(ProjectsIntent.OnProjectLookClick(project.checklistId)) },
            )
        }
        item(key = "new_project") {
            NewProjectRow(onClick = { onIntent(ProjectsIntent.OnCreateChecklistClick) })
        }
        item(key = "templates") {
            TemplatesRow(onIntent, Modifier.padding(horizontal = AppDimens.ScreenPaddingHorizontal))
        }
    }
}

/**
 * One project. The click target is the full-width band (gutter and half of each gap included); the
 * ripple is drawn by the card off the same interaction source, so it keeps the card's corners.
 *
 * TalkBack reads the name, the next task, then `stateDescription` (progress and reminders in words);
 * the bare digits are cleared.
 */
@Composable
private fun ProjectCard(project: ProjectRow, onClick: () -> Unit, onLook: () -> Unit) {
    val lookLabel = stringResource(Res.string.project_look_title)
    val rowState = projectState(project)
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onLongClickLabel = lookLabel,
                onLongClick = onLook,
                onClick = onClick,
            )
            .semantics {
                rowState?.let { stateDescription = it }
                customActions = listOf(CustomAccessibilityAction(lookLabel) { onLook(); true })
            }
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal, vertical = CardHalfGap),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .groupSegment(GroupPosition.Single)
                .indication(interactionSource, ripple())
                .padding(start = 12.dp, top = 12.dp, end = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ProjectTile(project)
            Column(Modifier.weight(1f)) {
                TitleLine(project)
                SubtitleLine(project)
                if (project.totalCount > 0) {
                    SegmentedProgress(
                        done = project.totalCount - project.openCount,
                        total = project.totalCount,
                        color = GistiColors.projectContent(project.checklistId, project.colorIndex),
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.padding(top = 6.dp).clearAndSetSemantics {},
                    )
                }
            }
        }
    }
}

/** Progress and reminders in words; null when there is nothing to say. */
@Composable
private fun projectState(project: ProjectRow): String? {
    val progress = when {
        project.isComplete -> stringResource(Res.string.projects_complete)
        project.totalCount > 0 ->
            stringResource(Res.string.projects_progress, project.totalCount - project.openCount, project.totalCount)
        else -> null
    }
    val reminders = project.reminderCount
        .takeIf { it > 0 }
        ?.let { pluralStringResource(Res.plurals.projects_reminder_count, it, it) }
    return listOfNotNull(progress, reminders).takeIf { it.isNotEmpty() }?.joinToString(separator = ", ")
}

/** The open count on the project's colour, a tick when all is done; an emoji or a cover replaces both. */
@Composable
private fun ProjectTile(project: ProjectRow) {
    Box(Modifier.clearAndSetSemantics {}) {
        ProjectMark(colorIndex = project.colorIndex, emoji = project.emoji, autoKey = project.checklistId) {
            when {
                project.coverImagePath != null -> Unit
                project.isComplete -> Icon(GistiIcons.Check, contentDescription = null, tint = LocalContentColor.current, modifier = Modifier.size(28.dp))
                else -> Text(project.openCount.toString(), maxLines = 1)
            }
        }
        // Over the mark: a cover file that is gone leaves the mark in its place.
        if (project.coverImagePath != null) {
            AsyncImage(
                model = project.coverImagePath,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().clip(RoundedCornerShape(ProjectMarkDefaults.Size * ProjectMarkDefaults.CornerFraction)),
            )
        }
    }
}

@Composable
private fun TitleLine(project: ProjectRow) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm)) {
        Text(
            text = project.title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        val countInTile = project.emoji.isNullOrBlank() && project.coverImagePath == null
        if (!countInTile && project.openCount > 0) {
            Text(
                text = project.openCount.toString(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

@Composable
private fun SubtitleLine(project: ProjectRow) {
    val text = when {
        project.isEmpty -> stringResource(Res.string.projects_no_items)
        project.isComplete -> stringResource(Res.string.projects_complete)
        project.nextTitle != null -> stringResource(Res.string.projects_next, project.nextTitle)
        else -> null // folders only: nothing left to name, and not "Empty" either
    }
    if (text == null && project.reminderCount == 0) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // "All done" is on the band as its state already.
            modifier = Modifier.weight(1f).then(if (project.isComplete) Modifier.clearAndSetSemantics {} else Modifier),
        )
        if (project.reminderCount > 0) {
            Row(
                modifier = Modifier.padding(start = AppDimens.SpacingSm).clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = project.reminderCount.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun NewProjectRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal, vertical = CardHalfGap)
            .fillMaxWidth()
            .clip(AppShapeTokens.Group)
            .dashedOutline(MaterialTheme.colorScheme.outline)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 20.dp, vertical = AppDimens.SpacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        Icon(GistiIcons.Plus, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
        Text(
            text = stringResource(Res.string.projects_add_checklist),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun Modifier.dashedOutline(color: Color): Modifier = drawBehind {
    val stroke = 1.5.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2, stroke / 2),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(AppShapeTokens.GroupCorner.toPx() - stroke / 2),
        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}

/** Half of the 8dp gap between cards; each row's click band owns its half, so bands touch. */
private val CardHalfGap = AppDimens.SpacingXs
