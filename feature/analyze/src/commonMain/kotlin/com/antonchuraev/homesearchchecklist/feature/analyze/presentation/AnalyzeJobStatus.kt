package com.antonchuraev.homesearchchecklist.feature.analyze.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.analyze_change_input
import aichecklists.core.designsystem.generated.resources.analyze_continue_in_background
import aichecklists.core.designsystem.generated.resources.analyze_error_analysis_failed
import aichecklists.core.designsystem.generated.resources.analyze_jobs_in_progress
import aichecklists.core.designsystem.generated.resources.analyze_loading
import aichecklists.core.designsystem.generated.resources.analyze_loading_description
import aichecklists.core.designsystem.generated.resources.analyze_loading_slow
import aichecklists.core.designsystem.generated.resources.analyze_reading_file
import aichecklists.core.designsystem.generated.resources.analyze_reading_page
import aichecklists.core.designsystem.generated.resources.analyze_reading_photo
import aichecklists.core.designsystem.generated.resources.analyze_reading_text
import aichecklists.core.designsystem.generated.resources.analyze_reading_voice
import aichecklists.core.designsystem.generated.resources.analyze_try_again
import aichecklists.core.designsystem.generated.resources.analyze_waiting_leave_hint
import aichecklists.core.designsystem.generated.resources.analyze_waiting_network_description
import aichecklists.core.designsystem.generated.resources.analyze_waiting_network_title
import aichecklists.core.designsystem.generated.resources.analyze_waiting_notify_rationale
import aichecklists.core.designsystem.generated.resources.cancel
import aichecklists.core.designsystem.generated.resources.credits_get_more
import aichecklists.core.designsystem.generated.resources.ok
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonTonal
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppPlanNudgeDefaults
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.containers.plateContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.InputDataType
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Gisti while a job runs, waits for the network, or did not work out. */
private val StatusCloudWidth = 132.dp

/** At the largest fonts the cloud gives its height to the words and to the action under them. */
private val StatusCloudSmallWidth = 72.dp

/** Gisti beside "1 list on the way". */
private val InProgressCloudWidth = 32.dp

/** The title says what is being read; the source is named by the form, or by a job opened from the list. */
@Composable
private fun readingTitle(state: AnalyzeScreenState): String = stringResource(
    when (state.jobInputType ?: state.selectedInputType) {
        InputDataType.PHOTO -> Res.string.analyze_reading_photo
        InputDataType.PDF, InputDataType.TEXT_FILE -> Res.string.analyze_reading_file
        InputDataType.WEB_LINK -> Res.string.analyze_reading_page
        InputDataType.RAW_TEXT -> Res.string.analyze_reading_text
        InputDataType.VOICE -> Res.string.analyze_reading_voice
        null -> Res.string.analyze_loading
    },
)

/**
 * Centered body of a running or failed analysis: Gisti and two sentences. Scrolls instead of sliding
 * under the dock at a large font, and still centres when it fits — `heightIn(min = maxHeight)` after
 * `verticalScroll` (a plain fillMaxSize does not centre inside a scroll).
 *
 * [slowHint] swaps the Waiting subtitle for "Large files can take up to a minute" (decided by the
 * caller's 15 s timer).
 */
@Composable
internal fun JobStatusBody(
    state: AnalyzeScreenState,
    slowHint: Boolean,
    onIntent: (AnalyzeScreenIntent) -> Unit,
) {
    val phase = state.jobPhase
    val failed = phase as? AnalyzeJobPhase.Failed
    val waiting = phase as? AnalyzeJobPhase.Waiting
    val networkWait = waiting?.waitingForNetwork == true

    val title: String
    val body: String?
    when {
        failed != null -> {
            title = stringResource(Res.string.analyze_error_analysis_failed)
            body = failed.message.takeUnless { it == title }
        }
        networkWait -> {
            title = stringResource(Res.string.analyze_waiting_network_title)
            body = stringResource(Res.string.analyze_waiting_network_description)
        }
        else -> {
            title = readingTitle(state)
            body = stringResource(
                if (slowHint) Res.string.analyze_loading_slow else Res.string.analyze_loading_description,
            )
        }
    }

    val hugeFont = LocalDensity.current.fontScale >= ONLY_BUTTON_PINNED_FONT_SCALE
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .plateContentWidth()
                .padding(horizontal = AppDimens.ScreenPaddingHorizontal, vertical = AppDimens.SpacingLg),
            verticalArrangement = Arrangement.spacedBy(if (hugeFont) AppDimens.SpacingMd else AppDimens.SpacingXl, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GistiCloud(
                width = if (hugeFont) StatusCloudSmallWidth else StatusCloudWidth,
                mood = when {
                    failed != null -> GistiCloudMood.Idle
                    networkWait -> GistiCloudMood.Sleep
                    else -> GistiCloudMood.Think
                },
                animated = true,
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(lineBreak = LineBreak.Heading),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    // Announced once per phase change; the 15 s subtitle swap is not announced.
                    modifier = Modifier.semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
                )
                if (body != null) StatusText(body)
                if (waiting != null) {
                    val hint = waitingHint(state)
                    if (!staysPinned(listOf(hint))) StatusText(hint)
                }
            }

            if (hugeFont) {
                StatusTextButton(state, onIntent)
            }
        }
    }
}

@Composable
private fun StatusText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** The promise that leaving is safe, or why the notification question is on screen. */
@Composable
private fun waitingHint(state: AnalyzeScreenState): String = stringResource(
    if (state.askNotificationPermission) {
        Res.string.analyze_waiting_notify_rationale
    } else {
        Res.string.analyze_waiting_leave_hint
    },
)

/** Bottom dock shared by every phase, as wide as the page over it. The Scaffold brings the system insets. */
@Composable
internal fun AnalyzeDock(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .plateContentWidth()
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
            .padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingLg),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** Waiting dock: the promise (or the notification rationale), "Continue in background", "Cancel". */
@Composable
internal fun WaitingDockContent(state: AnalyzeScreenState, onIntent: (AnalyzeScreenIntent) -> Unit) {
    val hint = waitingHint(state)
    if (staysPinned(listOf(hint))) StatusText(hint)
    AppButtonTonal(
        text = stringResource(Res.string.analyze_continue_in_background),
        onClick = { onIntent(AnalyzeJobIntent.OnContinueInBackgroundClick) },
        modifier = Modifier.fillMaxWidth().testTag("analyze_continue_in_background"),
    )
    PinnedTextButton(state, onIntent)
}

/** Failed dock: the way on for this reason and, where there is a second one, its text button. */
@Composable
internal fun FailedDockContent(state: AnalyzeScreenState, onIntent: (AnalyzeScreenIntent) -> Unit) {
    val cta = (state.jobPhase as? AnalyzeJobPhase.Failed)?.cta ?: return
    val fill = Modifier.fillMaxWidth()
    when (cta) {
        FailedCta.Retry -> AppButton(
            text = stringResource(Res.string.analyze_try_again),
            onClick = { onIntent(AnalyzeJobIntent.OnRetryClick) },
            modifier = fill.testTag("analyze_retry"),
        )
        FailedCta.ChangeInput -> AppButton(
            text = stringResource(Res.string.analyze_change_input),
            onClick = { onIntent(AnalyzeScreenIntent.OnChooseOtherClick) },
            modifier = fill.testTag("analyze_change_input"),
        )
        FailedCta.Dismiss -> AppButton(
            text = stringResource(Res.string.ok),
            onClick = { onIntent(AnalyzeJobIntent.OnBackToEditingClick) },
            modifier = fill.testTag("analyze_failed_ok"),
        )
        FailedCta.Upgrade -> AppButton(
            text = stringResource(Res.string.credits_get_more),
            onClick = { onIntent(AnalyzeJobIntent.OnUpgradeClick) },
            modifier = fill.testTag("analyze_failed_upgrade"),
        )
    }
    PinnedTextButton(state, onIntent)
}

/** The second action, pinned unless the font is so large that only the main button may be. */
@Composable
private fun PinnedTextButton(state: AnalyzeScreenState, onIntent: (AnalyzeScreenIntent) -> Unit) {
    if (LocalDensity.current.fontScale < ONLY_BUTTON_PINNED_FONT_SCALE) StatusTextButton(state, onIntent)
}

/** The quieter action of a job on screen; null phases of it draw nothing. */
@Composable
private fun StatusTextButton(state: AnalyzeScreenState, onIntent: (AnalyzeScreenIntent) -> Unit) {
    when (val phase = state.jobPhase) {
        is AnalyzeJobPhase.Waiting -> if (phase.canCancel) {
            AppButtonText(
                text = stringResource(Res.string.cancel),
                onClick = { onIntent(AnalyzeJobIntent.OnCancelWaitingClick) },
                modifier = Modifier.testTag("analyze_cancel_waiting"),
            )
        }
        is AnalyzeJobPhase.Failed -> when (phase.cta) {
            FailedCta.Retry -> AppButtonText(
                text = stringResource(Res.string.analyze_change_input),
                onClick = { onIntent(AnalyzeScreenIntent.OnChooseOtherClick) },
                modifier = Modifier.testTag("analyze_change_input"),
            )
            FailedCta.Upgrade -> AppButtonText(
                text = stringResource(Res.string.ok),
                onClick = { onIntent(AnalyzeJobIntent.OnBackToEditingClick) },
                modifier = Modifier.testTag("analyze_failed_ok"),
            )
            FailedCta.ChangeInput, FailedCta.Dismiss -> Unit
        }
        AnalyzeJobPhase.Editing, AnalyzeJobPhase.Delivering -> Unit
    }
}

/** "1 list on the way": the other jobs still running; a tap opens the newest one. No live region, it would chatter. */
@Composable
internal fun JobsInProgressRow(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Keep the last positive count so the fade-out does not flash "0 lists on the way".
    var shownCount by remember { mutableIntStateOf(count) }
    if (count > 0) shownCount = count

    AnimatedVisibility(
        visible = count > 0,
        modifier = modifier,
        enter = AppPlanNudgeDefaults.Enter,
        exit = AppPlanNudgeDefaults.Exit,
    ) {
        Row(
            modifier = Modifier
                .padding(bottom = AppDimens.SpacingSm)
                .fillMaxWidth()
                .clip(AppShapeTokens.Group)
                .clickable(role = Role.Button, onClick = onClick)
                .testTag("analyze_running_job")
                .heightIn(min = AppDimens.MinTouchTarget)
                .padding(horizontal = AppDensity.GroupRowPaddingHorizontal),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GistiCloud(width = InProgressCloudWidth, mood = GistiCloudMood.Think, animated = true)
            Text(
                text = pluralStringResource(Res.plurals.analyze_jobs_in_progress, shownCount, shownCount),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(AppDimens.IconSizeMd),
            )
        }
    }
}
