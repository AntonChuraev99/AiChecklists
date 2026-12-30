package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.desk_ai_place_line
import aichecklists.core.designsystem.generated.resources.desk_ai_place_title
import aichecklists.core.designsystem.generated.resources.desk_ai_row_line
import aichecklists.core.designsystem.generated.resources.desk_ai_row_title
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskRowUnit
import org.jetbrains.compose.resources.stringResource

internal const val DESK_AI_ROW_TAG = "desk_ai_row"
internal const val DESK_AI_PLACE_TAG = "desk_ai_place"

/**
 * Whether the two ways in to an own widget show: the row above Ask Gisti and the place at the end of the desk.
 * One rule for both. Neither shows in Edit Home, nor while a build, a question, a failure or a draft stands on
 * the desk. The words being typed and the lack of credits live in the sheet, so they hide nothing.
 */
internal fun DeskScreenState.Content.showsAiEntry(): Boolean {
    if (!aiWidgetAvailable || editMode != null) return false
    return when (aiStudio?.phase) {
        null, DeskAiPhase.Closed, is DeskAiPhase.Input, is DeskAiPhase.NoCredits -> true
        is DeskAiPhase.Building,
        is DeskAiPhase.NeedsDate,
        is DeskAiPhase.Draft,
        is DeskAiPhase.Editing,
        is DeskAiPhase.Cannot,
        is DeskAiPhase.Failed,
        -> false
    }
}

/** [showsAiEntry] for the desk itself: a new desk holds both places back until its fourth task or first edit. */
internal fun DeskScreenState.Content.showsAiEntryOnDesk(): Boolean = showsAiEntry() && !aiEntryHeld

/**
 * The row inside the bottom plate, above Ask Gisti: "Create your own widget". The shell hosts it
 * (`BottomChrome.Extend`), paints the chrome under it and measures it, so it has no ground of its own.
 */
@Composable
internal fun DeskAiRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
        Row(
            modifier
                .fillMaxWidth()
                .padding(start = AppDimens.SpacingSm, end = AppDimens.SpacingSm, top = AppDimens.SpacingXs)
                .clip(AppShapeTokens.Group)
                .clickable(role = Role.Button, onClick = onClick)
                .testTag(DESK_AI_ROW_TAG)
                .heightIn(min = 60.dp)
                .padding(horizontal = AppDimens.SpacingSm, vertical = AppDimens.SpacingXs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
        ) {
            Canvas(Modifier.size(52.dp)) { drawWordsBecomeWidget() }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.desk_ai_row_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Text(
                    stringResource(Res.string.desk_ai_row_line),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * The empty place at the end of the desk: a dashed cell, 4 columns × 1 row, that grows with its text. Drawn by
 * the desk after its tiles and not stored, so it cannot be moved, resized or exported.
 *
 * @param rowUnit the desk's row ([deskRowUnit]).
 */
@Composable
internal fun DeskAiPlace(rowUnit: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val outline = scheme.outline.copy(alpha = 0.75f)
    val shape = AppDeskShapes.Tile
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(DESK_AI_PLACE_TAG)
            .drawBehind {
                val line = 2.dp.toPx()
                val corner = shape.topStart.toPx(size, this) - line / 2f
                drawRoundRect(
                    color = outline,
                    topLeft = Offset(line / 2f, line / 2f),
                    size = Size(size.width - line, size.height - line),
                    cornerRadius = CornerRadius(corner),
                    style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
                )
            }
            .heightIn(min = rowUnit)
            .padding(horizontal = AppDimens.SpacingLg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        Column(
            Modifier.weight(1f).padding(vertical = AppDimens.SpacingMd),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                stringResource(Res.string.desk_ai_place_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Text(
                stringResource(Res.string.desk_ai_place_line),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        Canvas(Modifier.size(rowUnit - 16.dp)) { drawWidgetFan() }
    }
}
