package com.antonchuraev.homesearchchecklist.feature.voicecall.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.voice_call_action_cancel_turn
import aichecklists.core.designsystem.generated.resources.voice_call_action_get_premium
import aichecklists.core.designsystem.generated.resources.voice_call_action_resume
import aichecklists.core.designsystem.generated.resources.voice_call_banner_limit_daily
import aichecklists.core.designsystem.generated.resources.voice_call_banner_limit_free
import aichecklists.core.designsystem.generated.resources.voice_call_banner_reconnecting
import aichecklists.core.designsystem.generated.resources.voice_call_banner_reconnecting_a11y
import aichecklists.core.designsystem.generated.resources.voice_call_control_captions
import aichecklists.core.designsystem.generated.resources.voice_call_control_captions_state_off
import aichecklists.core.designsystem.generated.resources.voice_call_control_captions_state_on
import aichecklists.core.designsystem.generated.resources.voice_call_control_end
import aichecklists.core.designsystem.generated.resources.voice_call_control_end_a11y
import aichecklists.core.designsystem.generated.resources.voice_call_control_mic
import aichecklists.core.designsystem.generated.resources.voice_call_control_mic_off
import aichecklists.core.designsystem.generated.resources.voice_call_control_mic_on
import aichecklists.core.designsystem.generated.resources.voice_call_control_mic_state_off
import aichecklists.core.designsystem.generated.resources.voice_call_control_mic_state_on
import aichecklists.core.designsystem.generated.resources.voice_call_orb_finish_a11y
import aichecklists.core.designsystem.generated.resources.voice_call_orb_finish_hint_a11y
import aichecklists.core.designsystem.generated.resources.voice_call_orb_interrupt_a11y
import aichecklists.core.designsystem.generated.resources.voice_call_speed_normal
import aichecklists.core.designsystem.generated.resources.voice_call_speed_slower
import aichecklists.core.designsystem.generated.resources.voice_call_speed_title
import aichecklists.core.designsystem.generated.resources.voice_call_timer_a11y
import aichecklists.core.designsystem.generated.resources.voice_call_timer_left
import aichecklists.core.designsystem.generated.resources.voice_call_timer_of
import aichecklists.core.designsystem.generated.resources.voice_call_timer_of_free
import aichecklists.core.designsystem.generated.resources.voice_call_who_gisti
import aichecklists.core.designsystem.generated.resources.voice_call_who_you
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonSecondary
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSoftIconButton
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppElevation
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalIsDarkTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components.CallControlDock
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components.CallDockLabels
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components.CallMascot
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components.CallTimerPill
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components.ReplyCaptions
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components.StagePlan
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components.UserCaptions
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components.VoiceActionCard
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components.VoiceCallBanner
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components.VoiceCallDefaults
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components.orbDiameter
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components.planStage
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The running call (design refresh, board Call). Portrait: header (status · timer · speed) → banner →
 * stage (mascot, hint, captions, action cards) → dock. Landscape with height < 480dp: mascot column
 * (30 %) · content · vertical dock rail.
 *
 * @param compactCards `fontScale ≥ 1.5` on a < 360dp window: one-line card titles.
 * @param largeCaptions a window tall and wide enough for the 28sp captions.
 */
@Composable
internal fun InCallContent(
    state: VoiceCallUiState.InCall,
    onAction: (VoiceCallAction) -> Unit,
    micLevel: () -> Float,
    voiceLevel: () -> Float,
    landscape: Boolean,
    compactCards: Boolean,
    largeCaptions: Boolean,
    modifier: Modifier = Modifier,
) {
    // The card that was on screen when the call UI appeared does not "appear" again (rotation).
    var seenActionId by rememberSaveable { mutableStateOf(state.transcript.lastAction?.id) }
    val card: @Composable () -> Unit = {
        state.transcript.lastAction?.let { action ->
            AppearingActionCard(
                action = action,
                compact = compactCards,
                animate = action.id != seenActionId,
                onSeen = { seenActionId = it },
                onAction = onAction,
                modifier = Modifier.padding(top = AppDimens.SpacingSm),
            )
        }
    }
    val previousCard: (@Composable () -> Unit)? = state.transcript.previousAction?.let { action ->
        { ActionCard(action, compactCards, onAction) }
    }
    val captions: @Composable () -> Unit = { CallCaptions(state, largeCaptions) }
    val orb: @Composable () -> Unit = { CallOrb(state, onAction, micLevel, voiceLevel) }
    val hint = statusHint(state)
    val actions: @Composable () -> Unit = { StatusActions(state.phase, onAction) }
    val dock: @Composable (Boolean) -> Unit = { vertical ->
        CallControlDock(
            micOn = state.micOn,
            captionsOn = state.captionsOn,
            labels = dockLabels(state.micOn),
            onMic = { onAction(VoiceCallAction.MicToggled) },
            onEnd = { onAction(VoiceCallAction.EndClicked) },
            onCaptions = { onAction(VoiceCallAction.CaptionsToggled) },
            vertical = vertical,
        )
    }

    if (landscape) {
        Row(modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxWidth(LANDSCAPE_ORB_FRACTION).fillMaxHeight(), Alignment.Center) {
                val density = LocalDensity.current
                val d = with(density) {
                    orbDiameter(
                        stageHeightPx = maxHeight.roundToPx(),
                        widthPx = maxWidth.roundToPx(),
                        gapPx = AppDimens.SpacingSm.roundToPx(),
                        haloExtent = VoiceCallDefaults.HaloExtent,
                        maxPx = VoiceCallDefaults.OrbMax.roundToPx(),
                    ).toDp()
                }
                Box(Modifier.size(maxOf(d, VoiceCallDefaults.DotSize) * VoiceCallDefaults.HaloExtent)) { orb() }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                CallTopRow(state, onAction)
                BannerSlot(state.banner, onAction)
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = AppDimens.SpacingLg)) {
                    StatusBlock(hint = hint, dot = false, actions = actions)
                    Box(Modifier.weight(1f)) { captions() }
                    card()
                    Spacer(Modifier.size(AppDimens.SpacingLg))
                }
            }
            dock(true)
        }
    } else {
        Column(modifier.fillMaxSize()) {
            CallTopRow(state, onAction)
            BannerSlot(state.banner, onAction)
            CallStage(
                hasHint = hint != null,
                status = { variant ->
                    StatusBlock(
                        // "Tap to interrupt" is worth less than caption lines on a stage this short.
                        hint = hint.takeIf {
                            variant == StatusVariant.StageWithHint ||
                                (variant == StatusVariant.Dot && state.phase != VoiceCallPhaseUi.Speaking)
                        },
                        dot = variant == StatusVariant.Dot,
                        actions = actions,
                    )
                },
                captions = captions,
                card = card,
                previousCard = previousCard,
                orb = orb,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = AppDimens.SpacingLg),
            )
            dock(false)
        }
    }
}

@Composable
private fun dockLabels(micOn: Boolean) = CallDockLabels(
    mic = stringResource(Res.string.voice_call_control_mic),
    micVisible = stringResource(if (micOn) Res.string.voice_call_control_mic_on else Res.string.voice_call_control_mic_off),
    micOn = stringResource(Res.string.voice_call_control_mic_state_on),
    micOff = stringResource(Res.string.voice_call_control_mic_state_off),
    end = stringResource(Res.string.voice_call_control_end),
    endA11y = stringResource(Res.string.voice_call_control_end_a11y),
    captions = stringResource(Res.string.voice_call_control_captions),
    captionsOn = stringResource(Res.string.voice_call_control_captions_state_on),
    captionsOff = stringResource(Res.string.voice_call_control_captions_state_off),
)

// ── Z1 top row ──────────────────────────────────────────────────────────────

/**
 * «Gisti is speaking · 0:42 of 5:00 free · speed». The timer and the speed button keep their place in
 * every phase; a status too long for the rest of the line goes to its own line below.
 */
@Composable
private fun CallTopRow(state: VoiceCallUiState.InCall, onAction: (VoiceCallAction) -> Unit) {
    val timer = state.timer
    // TalkBack gets words ("1 minute 48 seconds"), not the visual clock it would read digit by digit.
    val elapsedSpoken = spokenDuration(timer.elapsedSec)
    val a11y = timer.remainingSec
        ?.let { stringResource(Res.string.voice_call_timer_a11y, elapsedSpoken, spokenDuration(it)) }
        ?: elapsedSpoken
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = AppDimens.SpacingLg, end = AppDimens.SpacingSm, top = AppDimens.SpacingSm),
        content = {
            StatusTitle(statusTitle(state.phase))
            CallTimerPill(variants = timerVariants(timer), live = timer.live, warning = timer.warning, a11y = a11y)
            SpeedMenu(state.rate, onAction)
        },
    ) { (titleM, timerM, speedM), constraints ->
        val w = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gap = AppDimens.SpacingSm.roundToPx()
        val speed = speedM.measure(loose)
        val free = w - speed.width - gap
        // Never depends on the status, so the clock does not change its form from phase to phase.
        val timerP = timerM.measure(loose.copy(maxWidth = (free * TIMER_FRACTION).toInt()))
        val left = free - timerP.width - gap
        val rowH = maxOf(speed.height, timerP.height, (VoiceCallDefaults.TopRowHeight - AppDimens.SpacingSm).roundToPx())
        val inline = titleM.maxIntrinsicWidth(constraints.maxHeight) <= left
        val title = titleM.measure(loose.copy(maxWidth = if (inline) left else w))
        layout(w, if (inline) maxOf(rowH, title.height) else rowH + title.height) {
            title.placeRelative(0, if (inline) (rowH - title.height) / 2 else rowH)
            timerP.placeRelative(w - speed.width - gap - timerP.width, (rowH - timerP.height) / 2)
            speed.placeRelative(w - speed.width, (rowH - speed.height) / 2)
        }
    }
}

/** From the fullest text to the shortest; in the last minute the rest matters more than the total. */
@Composable
private fun timerVariants(timer: CallTimerUi): List<String> {
    val elapsed = formatCallClock(timer.elapsedSec)
    val left = timer.remainingSec?.let { stringResource(Res.string.voice_call_timer_left, formatCallClock(it)) }
    val total = timer.totalSec?.let { formatCallClock(it) }
    if (left == null || total == null) return listOf(elapsed)
    if (timer.warning) return listOf("$elapsed · $left", left, formatCallClock(timer.remainingSec))
    val short = stringResource(Res.string.voice_call_timer_of, elapsed, total)
    return if (timer.free) listOf(stringResource(Res.string.voice_call_timer_of_free, elapsed, total), short, left) else listOf(short, left)
}

@Composable
private fun SpeedMenu(rate: VoiceSpeechRateUi, onAction: (VoiceCallAction) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val title = stringResource(Res.string.voice_call_speed_title)
    val normal = stringResource(Res.string.voice_call_speed_normal)
    val slower = stringResource(Res.string.voice_call_speed_slower)
    Box {
        AppSoftIconButton(
            icon = Icons.Outlined.Speed,
            contentDescription = "$title: ${if (rate == VoiceSpeechRateUi.Normal) normal else slower}",
            onClick = { open = true },
            modifier = Modifier.testTag("voicecall_speed"),
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = AppSurface.floating(),
            shadowElevation = AppElevation.shadowInLight(AppElevation.FloatingMenu),
            border = if (LocalIsDarkTheme.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        ) {
            listOf(VoiceSpeechRateUi.Normal to normal, VoiceSpeechRateUi.Slower to slower).forEach { (value, label) ->
                val selected = value == rate
                DropdownMenuItem(
                    text = { Text(label) },
                    trailingIcon = if (selected) {
                        { Icon(Icons.Filled.Check, contentDescription = null) }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        onAction(VoiceCallAction.RateSelected(value))
                    },
                    modifier = Modifier.testTag("voicecall_speed_${value.name.lowercase()}").semantics {
                        role = Role.RadioButton
                        this.selected = selected
                    },
                )
            }
        }
    }
}

// ── Z2 banner ───────────────────────────────────────────────────────────────

@Composable
private fun BannerSlot(banner: VoiceCallBannerUi?, onAction: (VoiceCallAction) -> Unit) {
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = banner,
        contentKey = { it?.let { b -> b::class } },
        transitionSpec = {
            val fade = if (reduced) tween<Float>(AppMotion.ReducedMotionMillis) else AppMotion.effectsDefaultTween()
            (fadeIn(fade) togetherWith fadeOut(fade)).using(
                // Layout animation → tween, not spring (Motion.kt KDoc); reduced → no expand at all.
                SizeTransform(clip = false) { _, _ -> if (reduced) snap() else AppMotion.spatialFastTween() },
            )
        },
        label = "banner",
    ) { b ->
        if (b != null) {
            Box(Modifier.padding(start = AppDimens.SpacingLg, end = AppDimens.SpacingLg, top = AppDimens.SpacingXs)) {
                CallBanner(b, onAction)
            }
        } else {
            Box(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CallBanner(banner: VoiceCallBannerUi, onAction: (VoiceCallAction) -> Unit) {
    when (banner) {
        is VoiceCallBannerUi.Reconnecting -> VoiceCallBanner(
            icon = Icons.Outlined.WifiOff,
            text = stringResource(Res.string.voice_call_banner_reconnecting, banner.secondsLeft),
            a11yText = stringResource(Res.string.voice_call_banner_reconnecting_a11y),
        )
        is VoiceCallBannerUi.LimitWarning -> {
            val text = when (banner.plan) {
                VoicePlanUi.Free -> pluralStringResource(
                    Res.plurals.voice_call_banner_limit_free,
                    banner.minutesLeft,
                    banner.minutesLeft,
                )
                VoicePlanUi.Premium -> pluralStringResource(
                    Res.plurals.voice_call_banner_limit_daily,
                    banner.minutesLeft,
                    banner.minutesLeft,
                )
            }
            val free = banner.plan == VoicePlanUi.Free
            VoiceCallBanner(
                icon = Icons.Outlined.HourglassBottom,
                text = text,
                a11yText = text,
                actionLabel = if (free) stringResource(Res.string.voice_call_action_get_premium) else null,
                onAction = if (free) {
                    { onAction(VoiceCallAction.BannerPremiumClicked) }
                } else {
                    null
                },
            )
        }
    }
}

// ── Z3 stage ────────────────────────────────────────────────────────────────

private enum class StatusVariant { StageWithHint, StageNoHint, Dot }

private enum class StageSlot { Dot, Captions, Card, PreviousCard, StatusHint, StatusNoHint, Orb }

/**
 * The layout budget of the stage in ONE measure pass (DESIGN_SPEC §1.1): the newest action card and the
 * captions keep their natural height (capped so the dot-mode row always fits), the hint goes first, and
 * the mascot takes whatever is left, or collapses into a 56dp dot. Top to bottom: mascot, hint,
 * captions, air, cards. An older card appears only while the mascot stays comfortably large.
 *
 * The mascot is composed once, in one slot, and only its measured box changes: a font-scale change or
 * a rotation never restarts its animations.
 */
@Suppress("LongParameterList")
@Composable
private fun CallStage(
    hasHint: Boolean,
    status: @Composable (StatusVariant) -> Unit,
    captions: @Composable () -> Unit,
    card: @Composable () -> Unit,
    previousCard: (@Composable () -> Unit)?,
    orb: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dotContent: @Composable () -> Unit = remember(status) { { status(StatusVariant.Dot) } }
    val hintContent: @Composable () -> Unit = remember(status) { { status(StatusVariant.StageWithHint) } }
    val noHintContent: @Composable () -> Unit = remember(status) { { status(StatusVariant.StageNoHint) } }
    SubcomposeLayout(modifier) { constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val loose = Constraints(maxWidth = w)
        val threshold = VoiceCallDefaults.OrbHintThreshold.roundToPx()

        val dot = subcompose(StageSlot.Dot, dotContent).first().measure(loose)
        val cardP = subcompose(StageSlot.Card, card).firstOrNull()
            ?.measure(Constraints(maxWidth = w, maxHeight = (h - dot.height).coerceAtLeast(0)))
        val cardH = cardP?.height ?: 0
        val captionsP = subcompose(StageSlot.Captions, captions).firstOrNull()
            ?.measure(Constraints(maxWidth = w, maxHeight = (h - dot.height - cardH).coerceAtLeast(0)))
        val captionsH = captionsP?.height ?: 0

        val withHint = if (hasHint) subcompose(StageSlot.StatusHint, hintContent).first().measure(loose) else null
        var noHint: Placeable? = null
        fun plan(transcriptPx: Int) = planStage(
            heightPx = h,
            widthPx = w,
            transcriptPx = transcriptPx,
            statusWithHintPx = withHint?.height,
            statusNoHintPx = {
                val p = noHint ?: subcompose(StageSlot.StatusNoHint, noHintContent).first().measure(loose)
                noHint = p
                p.height
            },
            gapPx = AppDimens.SpacingSm.roundToPx(),
            haloExtent = VoiceCallDefaults.HaloExtent,
            maxPx = VoiceCallDefaults.OrbMax.roundToPx(),
            minPx = VoiceCallDefaults.OrbMin.roundToPx(),
            hintThresholdPx = threshold,
        )

        var plan = plan(captionsH + cardH)
        var previous: Placeable? = null
        val roomy = (plan as? StagePlan.Orb)?.let { ((it.diameterPx - threshold) * VoiceCallDefaults.HaloExtent) >= cardH } == true
        if (previousCard != null && roomy) {
            val p = subcompose(StageSlot.PreviousCard, previousCard).first().measure(loose)
            val shrunk = plan(captionsH + cardH + p.height)
            if (shrunk is StagePlan.Orb) {
                plan = shrunk
                previous = p
            }
        }

        val current = plan
        val dotMode = current !is StagePlan.Orb
        val diameter = (current as? StagePlan.Orb)?.diameterPx ?: VoiceCallDefaults.DotSize.roundToPx()
        val box = (diameter * VoiceCallDefaults.HaloExtent).toInt()
        val orbP = subcompose(StageSlot.Orb, orb).first().measure(Constraints.fixed(box, box))
        val statusP = when {
            current !is StagePlan.Orb -> dot
            current.showHint -> withHint!!
            else -> noHint!!
        }
        layout(w, h) {
            val previousH = previous?.height ?: 0
            if (dotMode) {
                dot.placeRelative(0, 0)
                orbP.placeRelative(0, ((dot.height - box) / 2).coerceAtLeast(0))
                captionsP?.placeRelative(0, dot.height)
            } else {
                val spare = (h - box - statusP.height - captionsH - cardH - previousH).coerceAtLeast(0)
                val y = minOf(spare / 2, VoiceCallDefaults.StageTopGap.roundToPx())
                // The spot, not its invisible halo, lines up with the text; the halo stays on screen.
                val x = -minOf((box - diameter) / 2, AppDimens.SpacingLg.roundToPx())
                orbP.placeRelative(x, y)
                statusP.placeRelative(0, y + box)
                captionsP?.placeRelative(0, y + box + statusP.height)
            }
            previous?.placeRelative(0, h - cardH - previousH)
            cardP?.placeRelative(0, h - cardH)
        }
    }
}

@Composable
private fun CallOrb(
    state: VoiceCallUiState.InCall,
    onAction: (VoiceCallAction) -> Unit,
    micLevel: () -> Float,
    voiceLevel: () -> Float,
) {
    val phase = state.phase
    val interrupt = phase == VoiceCallPhaseUi.Speaking && state.interruptible
    val finish = phase is VoiceCallPhaseUi.Listening && state.manualEndOfTurn
    CallMascot(
        mode = orbMode(phase),
        level = when (phase) {
            VoiceCallPhaseUi.Speaking -> voiceLevel
            is VoiceCallPhaseUi.Listening -> micLevel
            else -> ZeroLevel
        },
        onClick = if (interrupt || finish) {
            { onAction(VoiceCallAction.OrbClicked) }
        } else {
            null
        },
        clickLabel = when {
            interrupt -> stringResource(Res.string.voice_call_orb_interrupt_a11y)
            finish -> stringResource(Res.string.voice_call_orb_finish_a11y)
            else -> null
        },
        clickHint = if (finish) stringResource(Res.string.voice_call_orb_finish_hint_a11y) else null,
    )
}

/**
 * What to do now (hint, and the phase's own button). In dot-mode a 73dp space on the start edge holds
 * the mascot, which [CallStage] places there.
 */
@Composable
private fun StatusBlock(hint: String?, dot: Boolean, actions: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        if (dot) Spacer(Modifier.size(VoiceCallDefaults.DotSize * VoiceCallDefaults.HaloExtent))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs)) {
            if (hint != null) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            actions()
        }
    }
}

/** The only status live region; a cross-fade on text change, no flicker when the text is the same. */
@Composable
private fun StatusTitle(title: String) {
    val reduced = LocalReducedMotion.current
    Crossfade(
        targetState = title,
        animationSpec = if (reduced) tween(AppMotion.ReducedMotionMillis) else AppMotion.effectsDefaultTween(),
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = title
            liveRegion = LiveRegionMode.Polite
        },
        label = "statusTitle",
    ) { text ->
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun StatusActions(phase: VoiceCallPhaseUi, onAction: (VoiceCallAction) -> Unit) {
    when {
        phase is VoiceCallPhaseUi.Thinking && phase.delay == VoiceThinkingDelayUi.VerySlow ->
            AppButtonSecondary(
                text = stringResource(Res.string.voice_call_action_cancel_turn),
                onClick = { onAction(VoiceCallAction.CancelTurnClicked) },
                modifier = Modifier.testTag("voicecall_cancel_turn").padding(top = AppDimens.SpacingXs),
            )
        phase is VoiceCallPhaseUi.Paused ->
            AppButton(
                text = stringResource(Res.string.voice_call_action_resume),
                onClick = { onAction(VoiceCallAction.ResumeClicked) },
                icon = Icons.Filled.PlayArrow,
                modifier = Modifier.testTag("voicecall_resume").padding(top = AppDimens.SpacingXs),
            )
    }
}

// ── captions and cards ─────────────────────────────────────────────────────

/** Gisti's reply while it speaks (captions on), or the user's words while they speak and Gisti thinks. */
@Composable
private fun CallCaptions(state: VoiceCallUiState.InCall, large: Boolean) {
    val t = state.transcript
    val phase = state.phase
    val userText = t.userText
    val reply = t.reply
    val modifier = Modifier.padding(top = AppDimens.SpacingMd, bottom = AppDimens.SpacingXs)
    when {
        userText != null && ((phase is VoiceCallPhaseUi.Listening && phase.hearing) || phase is VoiceCallPhaseUi.Thinking) ->
            UserCaptions(who = stringResource(Res.string.voice_call_who_you), text = userText, large = large, modifier = modifier)
        reply != null && state.captionsOn && phase == VoiceCallPhaseUi.Speaking -> ReplyCaptions(
            who = stringResource(Res.string.voice_call_who_gisti),
            spoken = reply.spokenPart,
            pending = reply.pendingPart,
            large = large,
            modifier = modifier,
        )
    }
}

/** The newest action card: fade + scale 0.96→1 and one Confirm haptic when it is new. */
@Composable
private fun AppearingActionCard(
    action: VoiceActionUi,
    compact: Boolean,
    animate: Boolean,
    onSeen: (String) -> Unit,
    onAction: (VoiceCallAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val appear = remember(action.id) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(action.id) {
        if (appear.value < 1f) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            appear.animateTo(1f, if (reduced) tween(AppMotion.ReducedMotionMillis) else AppMotion.spatialDefault)
        }
        onSeen(action.id)
    }
    ActionCard(
        action = action,
        compact = compact,
        onAction = onAction,
        modifier = modifier.graphicsLayer {
            val p = appear.value
            alpha = p.coerceIn(0f, 1f)
            if (!reduced) {
                val s = CARD_START_SCALE + (1f - CARD_START_SCALE) * p
                scaleX = s
                scaleY = s
            }
        },
    )
}

/** An action card wired to [VoiceCallAction.ActionCardClicked]. */
@Composable
private fun ActionCard(
    action: VoiceActionUi,
    compact: Boolean,
    onAction: (VoiceCallAction) -> Unit,
    modifier: Modifier = Modifier,
) = VoiceActionCard(
    title = action.title,
    mark = actionMark(action),
    a11yLabel = actionA11yLabel(action, actionKindLabel(action)),
    compact = compact,
    onClick = action.checklistId?.let { { onAction(VoiceCallAction.ActionCardClicked(action.id)) } },
    modifier = modifier,
)

private val ZeroLevel: () -> Float = { 0f }
private const val CARD_START_SCALE = 0.96f
private const val LANDSCAPE_ORB_FRACTION = 0.3f

/** The clock never takes more than this share of the header line next to the speed button. */
private const val TIMER_FRACTION = 0.6f
