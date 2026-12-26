package com.antonchuraev.homesearchchecklist.feature.home.presentation.projects

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.main_error_retry
import aichecklists.core.designsystem.generated.resources.project_look_title
import aichecklists.core.designsystem.generated.resources.projects_add_checklist
import aichecklists.core.designsystem.generated.resources.projects_complete
import aichecklists.core.designsystem.generated.resources.projects_empty_description
import aichecklists.core.designsystem.generated.resources.projects_error_description
import aichecklists.core.designsystem.generated.resources.projects_error_title
import aichecklists.core.designsystem.generated.resources.projects_next
import aichecklists.core.designsystem.generated.resources.projects_no_items
import aichecklists.core.designsystem.generated.resources.projects_progress
import aichecklists.core.designsystem.generated.resources.projects_reminder_count
import aichecklists.core.designsystem.generated.resources.projects_title
import aichecklists.core.designsystem.generated.resources.templates_title
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsScreens
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTitleHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.EmptyState
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectLookSheet
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMark
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMarkDefaults
import com.antonchuraev.homesearchchecklist.desingsystem.components.StartActionRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupEdgePadding
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AppScaffold
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.ListSkeleton
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.WordCutText
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsToolbarAction
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * The v2 "Projects" tab: one light card with a row per project (mark, name, how many tasks are left), then
 * the templates. "New project" is the one button of the header.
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
                    title = stringResource(Res.string.projects_error_title),
                    description = stringResource(Res.string.projects_error_description),
                    // At a large font the button is below the fold.
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = contentBottomPadding),
                    action = {
                        AppButton(
                            text = stringResource(Res.string.main_error_retry),
                            onClick = { onIntent(ProjectsIntent.OnRetry) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                )

                content == null -> ListSkeleton(rowMinHeight = RowMinHeight)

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
    AppTitleHeader(stringResource(Res.string.projects_title)) {
        // Unconditional, unlike the button: a new user's small wallet runs out first.
        if (creditsSource != null) CreditsToolbarAction(source = creditsSource)
        // The empty state has its own create row.
        if (!content?.projects.isNullOrEmpty()) {
            AppButtonText(
                text = stringResource(Res.string.projects_add_checklist),
                onClick = { onIntent(ProjectsIntent.OnCreateChecklistClick) },
                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget).testTag("projects_new"),
            )
        }
    }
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
            // The SAME id the header's button uses: one action, one name.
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
        // A stack of sheets: the tab bar's own "Projects" glyph would promise more projects.
        icon = Icons.Outlined.AutoAwesomeMotion,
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
        contentPadding = PaddingValues(
            start = AppDimens.ScreenPaddingHorizontal,
            end = AppDimens.ScreenPaddingHorizontal,
            top = AppDimens.SpacingSm,
            bottom = AppDimens.SpacingXl + contentBottomPadding,
        ),
    ) {
        itemsIndexed(projects, key = { _, project -> project.checklistId }, contentType = { _, _ -> "project" }) { index, project ->
            ProjectListRow(
                project = project,
                position = groupPositionOf(index, projects.size),
                onClick = { onIntent(ProjectsIntent.OnProjectClick(project.checklistId)) },
                onLook = { onIntent(ProjectsIntent.OnProjectLookClick(project.checklistId)) },
            )
        }
        item(key = "templates") { TemplatesRow(onIntent) }
    }
}

/**
 * One project, a segment of the common card. TalkBack reads the name, then `stateDescription` with what
 * the row leaves out: the progress, the reminders and the next task.
 */
@Composable
private fun ProjectListRow(project: ProjectRow, position: GroupPosition, onClick: () -> Unit, onLook: () -> Unit) {
    val lookLabel = stringResource(Res.string.project_look_title)
    val rowState = projectState(project)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .groupSegment(position)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = lookLabel,
                onLongClick = onLook,
                onClick = onClick,
            )
            .semantics {
                rowState?.let { stateDescription = it }
                customActions = listOf(CustomAccessibilityAction(lookLabel) { onLook(); true })
            }
            .testTag("projects_row_${project.checklistId}")
            .groupEdgePadding(position)
            .heightIn(min = RowMinHeight)
            .padding(horizontal = AppDensity.GroupRowPaddingHorizontal, vertical = AppDensity.GroupRowPaddingVertical),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MarkGap),
    ) {
        ProjectTile(project)
        WordCutText(
            text = project.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        ProjectLeft(project)
    }
}

/** Progress, reminders and the next task in words; null when there is nothing to say. */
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
    val next = project.nextTitle?.let { stringResource(Res.string.projects_next, it) }
    return listOfNotNull(progress, reminders, next).takeIf { it.isNotEmpty() }?.joinToString(separator = ", ")
}

/** The emoji, else the first letter of the name on the project's colour; a cover replaces both. */
@Composable
private fun ProjectTile(project: ProjectRow) {
    Box(Modifier.clearAndSetSemantics {}) {
        ProjectMark(
            colorIndex = project.colorIndex,
            emoji = project.emoji,
            autoKey = project.checklistId,
            size = MarkSize,
            plainWhenUnset = true,
        ) {
            if (project.coverImagePath == null) Text(projectLetter(project.title), maxLines = 1)
        }
        // Over the mark: a cover file that is gone leaves the mark in its place.
        if (project.coverImagePath != null) {
            AsyncImage(
                model = project.coverImagePath,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().clip(RoundedCornerShape(MarkSize * ProjectMarkDefaults.CornerFraction)),
            )
        }
    }
}

/** What stands for a project without an emoji: the first letter or digit of its name. */
internal fun projectLetter(title: String): String = title.firstOrNull { it.isLetterOrDigit() }?.uppercase().orEmpty()

/** How much is left: a number, a tick when all is done, "Empty"; nothing for a list of folders only. */
@Composable
private fun ProjectLeft(project: ProjectRow) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    if (project.isComplete) {
        // The row's state says "All done".
        Icon(GistiIcons.Check, contentDescription = null, tint = quiet, modifier = Modifier.size(20.dp))
        return
    }
    val text = when {
        project.isEmpty -> stringResource(Res.string.projects_no_items)
        project.openCount > 0 -> project.openCount.toString()
        else -> return
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = quiet,
        maxLines = 1,
        softWrap = false,
        modifier = if (project.isEmpty) Modifier else Modifier.clearAndSetSemantics {},
    )
}

private val MarkSize = 44.dp
private val MarkGap = 14.dp
private val RowMinHeight = 68.dp
