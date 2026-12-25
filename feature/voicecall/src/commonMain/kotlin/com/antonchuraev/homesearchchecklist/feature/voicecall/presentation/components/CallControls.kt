package com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ClosedCaptionDisabled
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion

/**
 * Caps the font scale of [content] at [cap] (DESIGN_SPEC §7: the timer pill and the dock labels,
 * whose RU words break mid-word above 1.3 in a 90dp slot). Text inside still scales up to the cap;
 * TalkBack reads the full label from the control's semantics.
 */
@Composable
fun FontScaleCap(cap: Float = VoiceCallDefaults.LabelFontScaleCap, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (density.fontScale <= cap) {
        content()
    } else {
        CompositionLocalProvider(LocalDensity provides Density(density.density, cap), content = content)
    }
}

/** Text labels of the three dock controls and their TalkBack states. */
class CallDockLabels(
    val mic: String,
    /** Visible label under the mic button: it names the state ("Mic on" / "Mic off"). */
    val micVisible: String,
    val micOn: String,
    val micOff: String,
    val end: String,
    val endA11y: String,
    val captions: String,
    val captionsOn: String,
    val captionsOff: String,
)

/**
 * The call dock: Mic · End · Captions. Horizontal in portrait (End hugs its pill, the other two share
 * the rest), a vertical rail in landscape. Never shrinks: the content above gives way instead.
 */
@Composable
fun CallControlDock(
    micOn: Boolean,
    captionsOn: Boolean,
    labels: CallDockLabels,
    onMic: () -> Unit,
    onEnd: () -> Unit,
    onCaptions: () -> Unit,
    vertical: Boolean,
    modifier: Modifier = Modifier,
) {
    val mic: @Composable (Modifier) -> Unit = { m ->
        CallToggleButton(
            checked = micOn,
            label = labels.micVisible,
            a11yLabel = labels.mic,
            stateOn = labels.micOn,
            stateOff = labels.micOff,
            iconOn = Icons.Outlined.Mic,
            iconOff = Icons.Outlined.MicOff,
            // Mic OFF is the deviating state and gets the loud disc.
            loud = !micOn,
            onToggle = onMic,
            tag = "voicecall_mic",
            modifier = m,
        )
    }
    val end: @Composable (Modifier) -> Unit = { m ->
        CallEndButton(label = labels.end, a11yLabel = labels.endA11y, onClick = onEnd, modifier = m)
    }
    val captions: @Composable (Modifier) -> Unit = { m ->
        CallToggleButton(
            checked = captionsOn,
            label = labels.captions,
            a11yLabel = labels.captions,
            stateOn = labels.captionsOn,
            stateOff = labels.captionsOff,
            iconOn = Icons.Outlined.ClosedCaption,
            iconOff = Icons.Outlined.ClosedCaptionDisabled,
            loud = captionsOn,
            onToggle = onCaptions,
            tag = "voicecall_captions",
            modifier = m,
        )
    }
    if (vertical) {
        Column(
            modifier = modifier.width(VoiceCallDefaults.RailWidth).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            mic(Modifier.fillMaxWidth())
            end(Modifier.fillMaxWidth())
            captions(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingSm)
                .padding(top = AppDimens.SpacingLg, bottom = AppDimens.SpacingSm),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
            verticalAlignment = Alignment.Top,
        ) {
            mic(Modifier.weight(1f))
            end(Modifier.widthIn(min = VoiceCallDefaults.EndWidth))
            captions(Modifier.weight(1f))
        }
    }
}

@Suppress("LongParameterList")
@Composable
private fun CallToggleButton(
    checked: Boolean,
    label: String,
    a11yLabel: String,
    stateOn: String,
    stateOff: String,
    iconOn: ImageVector,
    iconOff: ImageVector,
    loud: Boolean,
    onToggle: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedMotion.current
    val spec = if (reduced) tween<Color>(AppMotion.ReducedMotionMillis) else AppMotion.effectsFastAs()
    val disc by animateColorAsState(if (loud) AppCallColors.Ink else AppCallColors.Control, spec, label = "toggleDisc")
    val icon by animateColorAsState(if (loud) AppCallColors.Ground else AppCallColors.Ink, spec, label = "toggleIcon")
    ControlSlot(
        label = label,
        width = VoiceCallDefaults.ControlDisc,
        color = disc,
        icon = if (checked) iconOn else iconOff,
        iconTint = icon,
        modifier = modifier,
        action = Modifier
            .testTag(tag)
            .toggleable(value = checked, role = Role.Switch, onValueChange = { onToggle() })
            .semantics {
                contentDescription = a11yLabel
                stateDescription = if (checked) stateOn else stateOff
            },
    )
}

@Composable
private fun CallEndButton(label: String, a11yLabel: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ControlSlot(
        label = label,
        width = VoiceCallDefaults.EndWidth,
        color = AppCallColors.End,
        icon = Icons.Filled.CallEnd,
        iconTint = AppCallColors.OnEnd,
        modifier = modifier,
        action = Modifier
            .testTag("voicecall_end")
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = a11yLabel },
    )
}

/**
 * A 64dp-high pill (a circle when [width] is 64dp) and a one-line label below (font scale capped). The
 * label is decoration for TalkBack: the button carries its own name and state.
 */
@Suppress("LongParameterList")
@Composable
private fun ControlSlot(
    label: String,
    width: Dp,
    color: Color,
    icon: ImageVector,
    iconTint: Color,
    modifier: Modifier,
    action: Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(width, VoiceCallDefaults.ControlDisc)
                .clip(AppShapeTokens.Pill)
                .background(color)
                .then(action),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(28.dp))
        }
        FontScaleCap {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp).clearAndSetSemantics {},
            )
        }
    }
}
