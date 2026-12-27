package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens

/** Two 48dp rows at every font scale, the same as the Home tab's header, so tabs do not jump. */
val AppLargeHeaderHeight: Dp = 96.dp

/**
 * The large header of a top-level tab. Row 1: [overline] and [actions]. Row 2: [title], then
 * [titleTrailing] right after it. A long title first shrinks a little, then ends in an ellipsis;
 * semantics keep it whole. The system bar inset belongs to the caller.
 *
 * @param overline null keeps the row empty, so the title stays where it is while a count loads.
 * @param onTitleClick makes the title together with [titleTrailing] one button.
 */
@Composable
fun AppLargeHeader(
    overline: String?,
    title: String,
    modifier: Modifier = Modifier,
    onTitleClick: (() -> Unit)? = null,
    titleTrailing: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(HeaderRowHeight).padding(start = HeaderStartPadding, end = AppDimens.SpacingXs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = overline.orEmpty(),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = AppDimens.SpacingSm),
            )
            actions()
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(HeaderRowHeight).padding(end = AppDimens.ScreenPaddingHorizontal),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    // The ripple starts before the text, the text itself stays on the 20dp edge.
                    .padding(start = HeaderStartPadding - TitleInset)
                    .clip(AppShapeTokens.Pill)
                    .then(if (onTitleClick != null) Modifier.clickable(role = Role.Button, onClick = onTitleClick) else Modifier)
                    .height(HeaderRowHeight)
                    .padding(horizontal = TitleInset),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
            ) {
                LargeTitle(title, Modifier.weight(1f, fill = false))
                if (titleTrailing != null) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { titleTrailing() }
                }
            }
        }
    }
}

/**
 * The header of a tab in one line: the [title], then its [actions] at the end. Where the two do not fit
 * (a narrow window, large letters) the actions take a line of their own, at its end as well.
 *
 * @param navigationIcon the way back of a page that is not a tab, before the title.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppTitleHeader(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(top = AppDimens.SpacingSm, end = AppDimens.SpacingXs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.heightIn(min = HeaderRowHeight).padding(start = if (navigationIcon == null) HeaderStartPadding else AppDimens.SpacingXs),
        ) {
            navigationIcon?.invoke()
            LargeTitle(title, Modifier)
        }
        // The rest of the line, whichever line it is. The max intrinsic width makes FlowRow move the actions
        // down whole: by default it would keep them beside the title and break a button's label into words.
        Row(
            modifier = Modifier.weight(1f).width(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

@Composable
private fun LargeTitle(text: String, modifier: Modifier) {
    val density = LocalDensity.current
    val style = MaterialTheme.typography.headlineLarge
    CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, TITLE_FONT_SCALE_CAP))) {
        BasicText(
            text = text,
            style = style.copy(color = MaterialTheme.colorScheme.onSurface),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * TITLE_MIN_SCALE, maxFontSize = style.fontSize, stepSize = 0.5.sp),
            modifier = modifier.semantics { heading() },
        )
    }
}

private val HeaderRowHeight = 48.dp
private val HeaderStartPadding = 20.dp
private val TitleInset = 8.dp
private const val TITLE_FONT_SCALE_CAP = 1.3f
private const val TITLE_MIN_SCALE = 0.75f
