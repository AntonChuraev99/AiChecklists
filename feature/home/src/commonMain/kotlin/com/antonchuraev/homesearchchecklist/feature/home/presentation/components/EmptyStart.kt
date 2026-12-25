package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.empty_ask_gisti_list
import aichecklists.core.designsystem.generated.resources.empty_first_item
import aichecklists.core.designsystem.generated.resources.empty_first_row
import aichecklists.core.designsystem.generated.resources.empty_have_file
import aichecklists.core.designsystem.generated.resources.empty_have_link
import aichecklists.core.designsystem.generated.resources.empty_have_link_row
import aichecklists.core.designsystem.generated.resources.empty_have_photo
import aichecklists.core.designsystem.generated.resources.empty_have_title
import aichecklists.core.designsystem.generated.resources.empty_have_voice
import aichecklists.core.designsystem.generated.resources.empty_project_body
import aichecklists.core.designsystem.generated.resources.empty_start_body
import aichecklists.core.designsystem.generated.resources.empty_try_1
import aichecklists.core.designsystem.generated.resources.empty_try_2
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.desingsystem.components.StartActionRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The host's ways to fill ONE project, for its empty page and its empty screen. They open the chat,
 * which is outside this module, so each is nullable: null = its row is not drawn, never a dead row.
 *
 * No photo here: both the chat and Analyze turn a file into a NEW list, and Analyze's fill mode only
 * ticks items the list already has, so on an empty project it would spend credits and add nothing.
 *
 * @property onAskGisti opens the chat about this list, asking Gisti to write it.
 * @property onVoice opens the same chat already recording; what the user says is added to this list.
 */
@Immutable
data class ProjectStartActions(
    val onAskGisti: ((checklistId: Long, name: String) -> Unit)? = null,
    val onVoice: ((checklistId: Long, name: String) -> Unit)? = null,
) {
    val isEmpty: Boolean get() = onAskGisti == null && onVoice == null
}

/** Reports a tap on a faster way to fill an empty project. [kind] is null when Gisti writes the list. */
internal fun AnalyticsTracker.projectStartTapped(kind: AnalyzeInputKind?, source: String) = event(
    AnalyticsEvents.AiEntry.TAPPED,
    buildMap {
        put(AnalyticsParams.DESTINATION, "ai_chat")
        put(AnalyticsParams.SOURCE, source)
        kind?.let { put(AnalyticsParams.INPUT_TYPE, it.wire) }
    },
)

/** These actions with [report] called before each one leaves the screen. */
internal fun ProjectStartActions.reporting(report: (AnalyzeInputKind?) -> Unit) = ProjectStartActions(
    onAskGisti = onAskGisti?.let { open ->
        { id, name ->
            report(null)
            open(id, name)
        }
    },
    onVoice = onVoice?.let { open ->
        { id, name ->
            report(AnalyzeInputKind.VOICE)
            open(id, name)
        }
    },
)

/**
 * The start of an empty page (SPEC lighter-screens-2026-12-25, "Empty Inbox"): Gisti, one question, a
 * promise, up to two pills and at most one link. The question answers a tap by opening the capture dock,
 * like the plate's "Add task", but is not drawn as a second add button.
 *
 * The block stands in the middle of [minHeight]. On a short window the cloud gives its room to the words
 * first; what is still too tall scrolls with the page.
 *
 * @param minHeight the free height of the page in px, read in the measure pass; 0 = as tall as its content.
 */
@Composable
private fun EmptyStart(
    question: String,
    promise: String,
    onAdd: (() -> Unit)?,
    modifier: Modifier,
    minHeight: () -> Int,
    ways: @Composable ColumnScope.() -> Unit,
) {
    Layout(
        contents = listOf(
            { GistiCloud(width = CloudWidth, mood = GistiCloudMood.Happy) },
            {
                Column {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (onAdd != null) {
                                    Modifier
                                        .testTag("empty_first_row")
                                        .outset(TextInset)
                                        .clip(AppShapeTokens.Group)
                                        .clickable(role = Role.Button, onClick = onAdd)
                                        .padding(horizontal = TextInset)
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        Text(
                            text = question,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                                lineBreak = LineBreak.Heading,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = promise,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp, bottom = AppDimens.SpacingXs),
                        )
                    }
                    ways()
                }
            },
        ),
        // The page's own 16dp plus 8: the text stands a step inside the cards above it.
        modifier = modifier.padding(horizontal = AppDimens.SpacingSm).padding(bottom = AppDimens.SpacingLg),
    ) { (clouds, texts), constraints ->
        val words = texts.first().measure(constraints.copy(minHeight = 0))
        val cloud = clouds.first().measure(Constraints())
        val gap = CloudGap.roundToPx()
        // The picture reaches a little past its own box, above and below.
        val over = cloud.height * CLOUD_OVERHANG
        val full = cloud.height + over * 2 + gap
        val free = minHeight() - words.height
        val scale = if (minHeight() == 0) 1f else (free / full).coerceIn(0f, 1f)
        val shown = scale >= CLOUD_MIN_SCALE
        val top = if (shown) (full * scale).roundToInt() else 0
        val height = maxOf(minHeight(), top + words.height)
        layout(constraints.maxWidth, height) {
            val start = (height - top - words.height) / 2
            if (shown) {
                cloud.placeRelativeWithLayer(-CloudOutdent.roundToPx(), start + (over * scale).roundToInt()) {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(if (layoutDirection == LayoutDirection.Rtl) 1f else 0f, 0f)
                }
            }
            words.placeRelative(0, start + top)
        }
    }
}

/** Lets the press area hang out by [by] at both sides: its round corners then miss the letters. */
private fun Modifier.outset(by: Dp): Modifier = layout { measurable, constraints ->
    val out = by.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = if (constraints.minWidth == 0) 0 else constraints.minWidth + out * 2,
            maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + out * 2 else constraints.maxWidth,
        ),
    )
    layout((placeable.width - out * 2).coerceAtLeast(0), placeable.height) { placeable.placeRelative(-out, 0) }
}

/** One way to start: a mark, and what will be written or done. */
@Composable
private fun StartPill(text: String, onClick: () -> Unit, tag: String, mark: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        shape = PillShape,
        color = AppSurface.card(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .widthIn(max = PillMaxWidth)
            .fillMaxWidth()
            .padding(top = AppDimens.SpacingSm)
            .testTag(tag)
            .semantics { role = Role.Button },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
            modifier = Modifier
                .heightIn(min = AppDensity.GroupRowMinHeight)
                .padding(horizontal = AppDensity.GroupRowPaddingHorizontal, vertical = AppDimens.SpacingSm),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(AppDensity.RoundCheckboxBox)) { mark() }
            Text(text = text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun PillIcon(icon: ImageVector) =
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))

/**
 * The empty Inbox: the question, two tasks to try, and one link for a list that already exists somewhere;
 * its four sources wait in a sheet.
 *
 * @param onAddTask opens the capture dock.
 * @param onExample puts the example's text into the capture dock. Nothing is saved until "Add".
 */
@Composable
internal fun InboxEmptyStart(
    onAddTask: (() -> Unit)?,
    onExample: (String) -> Unit,
    onSource: (AnalyzeInputKind) -> Unit,
    modifier: Modifier = Modifier,
    minHeight: () -> Int = { 0 },
) {
    var sourcesOpen by rememberSaveable { mutableStateOf(false) }
    EmptyStart(
        question = stringResource(Res.string.empty_first_row),
        promise = stringResource(Res.string.empty_start_body),
        onAdd = onAddTask,
        modifier = modifier,
        minHeight = minHeight,
    ) {
        Examples.forEachIndexed { index, example ->
            val text = stringResource(example)
            StartPill(text, onClick = { onExample(text) }, tag = "inbox_empty_example_$index") { PillIcon(Icons.Outlined.Add) }
        }
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .padding(top = AppDimens.SpacingSm)
                .testTag("inbox_empty_sources")
                .outset(TextInset)
                .clip(AppShapeTokens.Group)
                .clickable(role = Role.Button) { sourcesOpen = true }
                .heightIn(min = AppDimens.MinTouchTarget)
                .padding(horizontal = TextInset),
        ) {
            Text(
                text = stringResource(Res.string.empty_have_link_row),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    if (sourcesOpen) {
        AdaptiveSheetOrDialog(onDismiss = { sourcesOpen = false }) {
            InboxSourcesSheetContent(
                onSource = {
                    sourcesOpen = false
                    onSource(it)
                },
            )
        }
    }
}

/** "Already have it somewhere?": the four things Gisti turns into a list. */
@Composable
internal fun InboxSourcesSheetContent(onSource: (AnalyzeInputKind) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = AppDimens.SpacingSm)
            .padding(bottom = AppDimens.SpacingLg),
    ) {
        Text(
            text = stringResource(Res.string.empty_have_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .padding(horizontal = AppDensity.GroupRowPaddingHorizontal)
                .padding(bottom = AppDimens.SpacingSm)
                .semantics { heading() },
        )
        InboxSources.forEachIndexed { index, source ->
            StartActionRow(
                icon = source.icon,
                text = stringResource(source.label),
                onClick = { onSource(source.kind) },
                position = groupPositionOf(index, InboxSources.size),
                color = Color.Transparent,
                modifier = Modifier.testTag("inbox_source_${source.kind.wire}"),
            )
        }
    }
}

/** An empty project: the first item, then the faster ways the host offers. [name] is what the chat shows. */
@Composable
internal fun ProjectEmptyStart(
    checklistId: Long,
    name: String,
    onAddItem: (() -> Unit)?,
    actions: ProjectStartActions?,
    modifier: Modifier = Modifier,
    minHeight: () -> Int = { 0 },
) {
    EmptyStart(
        question = stringResource(Res.string.empty_first_item),
        promise = stringResource(Res.string.empty_project_body),
        onAdd = onAddItem,
        modifier = modifier,
        minHeight = minHeight,
    ) {
        actions?.onAskGisti?.let { ask ->
            StartPill(stringResource(Res.string.empty_ask_gisti_list), { ask(checklistId, name) }, "project_empty_ask_gisti") {
                GistiCloud(width = 28.dp)
            }
        }
        actions?.onVoice?.let { speak ->
            StartPill(stringResource(VoiceSource.label), { speak(checklistId, name) }, "project_empty_voice") { PillIcon(VoiceSource.icon) }
        }
    }
}

private class StartSource(val kind: AnalyzeInputKind, val icon: ImageVector, val label: StringResource)

private val Examples = listOf(Res.string.empty_try_1, Res.string.empty_try_2)

private val PhotoSource =
    StartSource(AnalyzeInputKind.PHOTO, Icons.Outlined.PhotoCamera, Res.string.empty_have_photo)
private val VoiceSource =
    StartSource(AnalyzeInputKind.VOICE, Icons.Outlined.Mic, Res.string.empty_have_voice)

private val InboxSources = listOf(
    PhotoSource,
    StartSource(AnalyzeInputKind.PDF, Icons.Outlined.PictureAsPdf, Res.string.empty_have_file),
    StartSource(AnalyzeInputKind.WEB_LINK, Icons.Outlined.Link, Res.string.empty_have_link),
    VoiceSource,
)

private val TextInset = 8.dp

/** Fully round on one line; a two-line text keeps the corners of one line. */
private val PillShape = RoundedCornerShape(26.dp)
private val PillMaxWidth = 480.dp
private val CloudWidth = 136.dp
private val CloudGap = 8.dp

/** The cloud's round side hangs out a little, so that it looks flush with the text below. */
private val CloudOutdent = 8.dp

/** How far the picture reaches past its box above and below, of its height (see [GistiCloud]). */
private const val CLOUD_OVERHANG = 0.15f

/** A smaller cloud says nothing: the words take its room. */
private const val CLOUD_MIN_SCALE = 0.42f
