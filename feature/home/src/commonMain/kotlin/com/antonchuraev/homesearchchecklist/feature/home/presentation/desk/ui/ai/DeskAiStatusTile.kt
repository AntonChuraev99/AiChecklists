package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiFailure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.CappedFontScale
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskRoundButton
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTallScale
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileField
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileIcons
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskWordSafeText
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

internal const val DESK_AI_STATUS_TAG = "desk_ai_status"

/** The states without a widget to show: graphite, because colour means data (DESIGN_SPEC §3). */
internal fun DeskAiPhase.hasStatusTile(): Boolean =
    this is DeskAiPhase.Building || this is DeskAiPhase.NeedsDate || this is DeskAiPhase.Failed || this is DeskAiPhase.Cannot

/**
 * The place on the desk while there is no widget yet: building, one question, a failure or "can't". Four columns, at
 * least [minHeight] high, taller when the words need it.
 *
 * @param buildMillis the clock of the build picture, kept by the caller for the reveal.
 */
@Composable
internal fun DeskAiStatusTile(
    phase: DeskAiPhase,
    minHeight: Dp,
    buildMillis: MutableFloatState,
    onAction: (DeskAiAction) -> Unit,
    onPickDate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val field = modifier.fillMaxWidth().testTag(DESK_AI_STATUS_TAG)
    when (phase) {
        is DeskAiPhase.Building -> BuildingTile(phase.isSlow, minHeight, buildMillis, { onAction(DeskAiAction.Discard) }, field)
        is DeskAiPhase.NeedsDate -> MessageTile(
            title = stringResource(Res.string.desk_ai_date_title, phase.title),
            line = phase.listTitle?.let { stringResource(Res.string.desk_ai_date_line, it) } ?: stringResource(Res.string.desk_ai_date_line_any),
            main = stringResource(Res.string.desk_ai_pick_date) to onPickDate,
            second = null,
            onClose = { onAction(DeskAiAction.Discard) },
            minHeight = minHeight,
            modifier = field,
        )
        is DeskAiPhase.Failed -> {
            val saved = stringResource(Res.string.desk_ai_words_saved)
            MessageTile(
                title = stringResource(
                    when (phase.cause) {
                        DeskAiFailure.Offline -> Res.string.desk_ai_offline_title
                        DeskAiFailure.Server -> Res.string.desk_ai_failed_title
                        DeskAiFailure.Disabled -> Res.string.desk_ai_disabled_title
                    },
                ),
                line = when (phase.cause) {
                    // The build may have finished on the server, so nothing is said about credits.
                    DeskAiFailure.Offline -> stringResource(Res.string.desk_ai_offline_line)
                    DeskAiFailure.Server -> listOfNotNull(deskAiCreditsBack(phase.creditsReturned), saved).joinToString(" ")
                    DeskAiFailure.Disabled -> listOfNotNull(stringResource(Res.string.desk_ai_disabled_line), deskAiCreditsBack(phase.creditsReturned)).joinToString(" ")
                },
                main = stringResource(Res.string.desk_tile_retry) to { onAction(DeskAiAction.Retry) },
                second = stringResource(Res.string.desk_ai_edit_words) to { onAction(DeskAiAction.EditRequest) },
                onClose = { onAction(DeskAiAction.Discard) },
                minHeight = minHeight,
                modifier = field,
            )
        }
        is DeskAiPhase.Cannot -> MessageTile(
            title = stringResource(phase.reason.titleRes()),
            line = listOfNotNull(stringResource(phase.reason.lineRes()), deskAiCreditsBack(phase.creditsReturned)).joinToString(" "),
            main = stringResource(Res.string.desk_ai_edit_request) to { onAction(DeskAiAction.EditRequest) },
            second = null,
            onClose = { onAction(DeskAiAction.Discard) },
            minHeight = minHeight,
            modifier = field,
        )
        DeskAiPhase.Closed, is DeskAiPhase.Input, is DeskAiPhase.NoCredits, is DeskAiPhase.Draft, is DeskAiPhase.Editing -> Unit
    }
}

@Composable
private fun BuildingTile(isSlow: Boolean, minHeight: Dp, buildMillis: MutableFloatState, onCancel: () -> Unit, modifier: Modifier) {
    val steps = listOf(
        stringResource(Res.string.desk_ai_step_lists),
        stringResource(Res.string.desk_ai_step_object),
        stringResource(Res.string.desk_ai_step_together),
    )
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        // The last one stays until the answer comes: no percent, no "almost done".
        while (step < steps.lastIndex) {
            delay(STEP_MILLIS)
            step++
        }
    }
    val spoken = stringResource(Res.string.desk_ai_building_a11y)
    val slow = stringResource(Res.string.desk_ai_slow)
    val colors = AppTilePalette.Graphite
    DeskTileField(colors, modifier) {
        CappedFontScale(DeskTallScale) {
            Row(Modifier.fillMaxWidth().heightIn(min = minHeight).padding(vertical = PictureInset), verticalAlignment = Alignment.CenterVertically) {
                // The left half, exactly where the object of the finished tile will stand.
                DeskAiBuildPicture(buildMillis, Modifier.weight(1f).height(minHeight - PictureInset * 2).padding(start = PictureStart, end = PictureInset))
                Column(Modifier.weight(1f).padding(start = 8.dp, end = 12.dp)) {
                    Column(
                        Modifier.clearAndSetSemantics {
                            contentDescription = if (isSlow) "$spoken. $slow" else spoken
                            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                        },
                    ) {
                        DeskWordSafeText(steps[step], MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), 3, Modifier, AppTilePalette.Ink)
                        if (isSlow) DeskWordSafeText(slow, MaterialTheme.typography.bodyMedium, 6, Modifier.padding(top = 6.dp), colors.soft)
                    }
                    TextAction(stringResource(Res.string.cancel), onCancel, AppTilePalette.Ink, Modifier.testTag("desk_ai_cancel"))
                }
            }
        }
    }
}

@Composable
private fun MessageTile(
    title: String,
    line: String,
    main: Pair<String, () -> Unit>,
    second: Pair<String, () -> Unit>?,
    onClose: () -> Unit,
    minHeight: Dp,
    modifier: Modifier,
) {
    val colors = AppTilePalette.Graphite
    DeskTileField(colors, modifier) {
        CappedFontScale(DeskTallScale) {
            Column(Modifier.fillMaxWidth().heightIn(min = minHeight).padding(start = 16.dp, top = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(top = 2.dp)
                            // Said once when it appears: the user may be anywhere on the desk by then.
                            .semantics(mergeDescendants = true) {
                                heading()
                                liveRegion = LiveRegionMode.Polite
                            },
                    ) {
                        DeskWordSafeText(title, MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), 3, Modifier, AppTilePalette.Ink)
                        DeskWordSafeText(line, MaterialTheme.typography.bodyMedium, 5, Modifier.padding(top = 4.dp), colors.soft)
                    }
                    DeskRoundButton(
                        DeskTileIcons.Close,
                        stringResource(Res.string.desk_ai_discard),
                        colors,
                        onClose,
                        Modifier.padding(start = 8.dp, end = 12.dp).testTag("desk_ai_close"),
                        disc = 28.dp,
                        ground = colors.box,
                        tint = AppTilePalette.Ink,
                    )
                }
                FlowRow(
                    Modifier.padding(end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .clip(AppShapeTokens.Button)
                            .background(AppTilePalette.Paper)
                            .clickable(role = Role.Button, onClick = main.second)
                            .testTag("desk_ai_main")
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(main.first, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.onPaper)
                    }
                    if (second != null) TextAction(second.first, second.second, AppTilePalette.Ink, Modifier.testTag("desk_ai_second"), inset = 12.dp)
                }
            }
        }
    }
}

@Composable
private fun TextAction(text: String, onClick: () -> Unit, ink: Color, modifier: Modifier = Modifier, inset: Dp = 0.dp) {
    Box(
        modifier
            .clip(AppShapeTokens.Button)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = inset),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = ink, modifier = Modifier.padding(end = if (inset == 0.dp) 16.dp else 0.dp))
    }
}

private const val STEP_MILLIS = 2_600L
