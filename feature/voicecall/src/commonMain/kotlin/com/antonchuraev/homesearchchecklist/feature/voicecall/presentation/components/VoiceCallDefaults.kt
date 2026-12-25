package com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiOrbHaloExtent

/**
 * Sizes of the voice call overlay. A component-level Defaults object like `AppSoftIconButtonDefaults`:
 * none of these has a counterpart in `AppDimens` by meaning. Spacing stays on `AppDimens.Spacing*`,
 * colours are in [AppCallColors].
 */
object VoiceCallDefaults {
    /** Ceiling of the light spot behind the mascot. */
    val OrbMax: Dp = 208.dp

    /** Below this diameter the stage collapses and the mascot becomes [DotSize]. */
    val OrbMin: Dp = 96.dp

    /** Below this diameter the status hint is dropped first (layout budget, step 5). */
    val OrbHintThreshold: Dp = 140.dp

    /** Spot size in dot-mode. */
    val DotSize: Dp = 56.dp

    /** How far the speaking halo reaches past the spot: the layout reserves `D × HaloExtent`. */
    const val HaloExtent: Float = GistiOrbHaloExtent

    /** Air above the mascot when the stage has height to spare. */
    val StageTopGap: Dp = 24.dp

    /** Height of every dock button. */
    val ControlDisc: Dp = 64.dp
    val EndWidth: Dp = 96.dp

    /** Width of the vertical dock rail in landscape. */
    val RailWidth: Dp = 104.dp

    val ContentMaxWidth: Dp = 480.dp

    /** An action card in the call, and a row of the result card. */
    val ActionCardMinHeight: Dp = 60.dp
    val ActionRowMinHeight: Dp = 48.dp

    /** Height of the top row, and of the spacer that replaces it on full-screen states. */
    val TopRowHeight: Dp = 56.dp

    /** Full-screen state icon disc. */
    val IconDisc: Dp = 64.dp

    /** Mascot in the header of the result card, and on the "minutes are used up" screen. */
    val SummaryMascot: Dp = 56.dp
    val LimitMascot: Dp = 96.dp

    /** fontScale ceiling for the timer and the dock labels (RU labels break mid-word above it). */
    const val LabelFontScaleCap: Float = 1.3f

    /** fontScale ceiling for the captions, which are 22–28sp to begin with. */
    const val CaptionFontScaleCap: Float = 1.5f

    /** Fade mask over the top of a bottom-anchored transcript text when older lines are cut off. */
    val TranscriptFade: Dp = 16.dp

    /** Dot «on air» by the timer. */
    val LiveDot: Dp = 8.dp
}
