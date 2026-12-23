package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface

internal const val HOME_HINT_TAG = "home_hint"

/** Between the card and the bottom plate. */
internal val HomeHintGap: Dp = 12.dp

/**
 * The card above the bottom plate that offers one thing: picture, a thought, a text button, × (DESIGN_SPEC
 * home-hints-2026-12-23 §6). Used by the hints and by the desk's pin offer.
 *
 * Its words are never cut: the card grows instead. From [ART_FONT_SCALE_LIMIT] on the picture gives its room to
 * them, or the longest words would break in the middle on a narrow phone.
 *
 * @param announce spoken once when the card appears; focus stays where it is.
 */
@Composable
internal fun HomeHint(
    art: HomeHintId,
    text: String,
    action: String,
    closeLabel: String,
    onAction: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    announce: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier
            .fillMaxWidth()
            .testTag(HOME_HINT_TAG)
            .clip(shape)
            .background(AppSurface.card())
            .border(1.dp, scheme.outlineVariant, shape)
            .heightIn(min = 64.dp)
            .padding(start = AppDimens.SpacingMd, end = AppDimens.SpacingXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (LocalDensity.current.fontScale < ART_FONT_SCALE_LIMIT) {
            HomeHintArt(art, Modifier.size(48.dp))
            Spacer(Modifier.width(AppDimens.SpacingMd))
        }
        Column(Modifier.weight(1f).padding(top = AppDimens.SpacingMd)) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                modifier = if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
            )
            AppButtonText(action, onAction, Modifier.outdentStart(TextButtonPadding))
        }
        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, closeLabel, tint = scheme.onSurfaceVariant) }
    }
}

/** Lets a text button's own [padding] hang out at the start, so that its label lines up with the text above it. */
private fun Modifier.outdentStart(padding: Dp): Modifier = layout { measurable, constraints ->
    val out = padding.roundToPx()
    val max = if (constraints.hasBoundedWidth) constraints.maxWidth + out else Constraints.Infinity
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = max))
    layout((placeable.width - out).coerceAtLeast(constraints.minWidth), placeable.height) { placeable.placeRelative(-out, 0) }
}

/** [AppButtonText]'s horizontal content padding. */
private val TextButtonPadding = 16.dp
private const val ART_FONT_SCALE_LIMIT = 1.8f
