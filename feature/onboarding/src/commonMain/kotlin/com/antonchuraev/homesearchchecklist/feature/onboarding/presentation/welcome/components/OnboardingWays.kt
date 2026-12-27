package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.onboarding_example_link
import aichecklists.core.designsystem.generated.resources.onboarding_showcase_attach_title
import aichecklists.core.designsystem.generated.resources.onboarding_split_ai
import aichecklists.core.designsystem.generated.resources.onboarding_split_left
import aichecklists.core.designsystem.generated.resources.onboarding_split_none
import aichecklists.core.designsystem.generated.resources.onboarding_split_title
import aichecklists.core.designsystem.generated.resources.onboarding_start_goal
import aichecklists.core.designsystem.generated.resources.onboarding_start_goal_caption
import aichecklists.core.designsystem.generated.resources.onboarding_start_sample
import aichecklists.core.designsystem.generated.resources.onboarding_terms
import aichecklists.core.designsystem.generated.resources.onboarding_terms_privacy
import aichecklists.core.designsystem.generated.resources.onboarding_terms_terms
import aichecklists.core.designsystem.generated.resources.onboarding_way_photo_caption
import aichecklists.core.designsystem.generated.resources.onboarding_way_voice
import aichecklists.core.designsystem.generated.resources.onboarding_way_voice_caption
import aichecklists.core.designsystem.generated.resources.onboarding_ways_label
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.AiBreakdowns
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingMode
import com.antonchuraev.homesearchchecklist.feature.paywall.data.PaywallConfig
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** One way to hand the work to Gisti, drawn as a tile of Home. */
private enum class Way(
    val mode: OnboardingMode,
    val colors: AppTileColors,
    val icon: ImageVector,
    val title: StringResource,
    val caption: StringResource,
) {
    Photo(
        OnboardingMode.Attach,
        AppTilePalette.Peach,
        Icons.Outlined.Image,
        Res.string.onboarding_showcase_attach_title,
        Res.string.onboarding_way_photo_caption,
    ),
    Goal(
        OnboardingMode.Write,
        AppTilePalette.Green,
        Icons.Outlined.Flag,
        Res.string.onboarding_start_goal,
        Res.string.onboarding_start_goal_caption,
    ),
    Voice(
        OnboardingMode.Talk,
        AppTilePalette.Lilac,
        Icons.Outlined.Mic,
        Res.string.onboarding_way_voice,
        Res.string.onboarding_way_voice_caption,
    ),
}

/** "Or hand it to me": the three tiles under their line, with the way to the example at its end. */
@Composable
internal fun WayTiles(captions: Boolean, enabled: Boolean, onWay: (OnboardingMode) -> Unit, onExample: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = LabelRow).padding(start = AppDimens.SpacingXs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.onboarding_ways_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(vertical = AppDimens.SpacingXs),
            )
            // The link's target is taller than the row and must not stretch it; a second line of the label does.
            Box(Modifier.height(LabelRow), contentAlignment = Alignment.Center) { ExampleLink(enabled, onExample) }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        ) {
            Way.entries.forEach { way ->
                WayTile(way, captions, enabled, Modifier.weight(1f).fillMaxHeight()) { onWay(way.mode) }
            }
        }
    }
}

/** "Example ›": the row keeps its height, the finger gets the full target. */
@Composable
private fun ExampleLink(enabled: Boolean, onClick: () -> Unit) {
    val spoken = stringResource(Res.string.onboarding_start_sample)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .requiredHeightIn(min = AppDimens.MinTouchTarget)
            .clip(AppShapeTokens.Pill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spoken }
            .testTag("onboarding_example_link")
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .padding(start = AppDimens.SpacingSm, end = AppDimens.SpacingXs),
    ) {
        Text(
            text = stringResource(Res.string.onboarding_example_link),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun WayTile(way: Way, caption: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clip(AppShapeTokens.Group)
            .background(way.colors.ground)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag("onboarding_way_${way.mode.wire}")
            .heightIn(min = TileHeight),
    ) {
        Box(Modifier.padding(start = 14.dp, top = 11.dp).height(PictureHeight)) {
            when (way) {
                Way.Photo -> SamplePrint(SampleCrop.Tile, Modifier.rotate(-5f).size(70.dp, 44.dp))
                Way.Goal -> Canvas(Modifier.padding(top = 1.dp).size(64.dp, 40.dp)) { drawSteps() }
                Way.Voice -> Canvas(Modifier.padding(top = 6.dp).size(60.dp, 34.dp)) { drawVoice() }
            }
        }
        Spacer(Modifier.weight(1f))
        Column(Modifier.padding(start = 14.dp, end = 6.dp, bottom = 10.dp)) {
            Text(text = stringResource(way.title), style = MaterialTheme.typography.labelLarge, color = AppTilePalette.Ink)
            if (caption) {
                Text(
                    text = stringResource(way.caption),
                    style = MaterialTheme.typography.bodySmall,
                    color = way.colors.soft,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** The three ways in one row, where large text or a short window leaves no place for tiles. Opens the sheet. */
@Composable
internal fun WaysRow(enabled: Boolean, onClick: () -> Unit) {
    val card = AppSurface.card()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clip(AppShapeTokens.Group)
            .background(card)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag("onboarding_ways_row")
            .heightIn(min = 56.dp)
            .padding(horizontal = AppDimens.SpacingMd, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            Way.entries.forEach { way ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .background(card, MarkRing)
                        .padding(2.dp)
                        .size(28.dp)
                        .background(way.colors.ground, MarkShape),
                ) {
                    Icon(way.icon, contentDescription = null, tint = AppTilePalette.Ink, modifier = Modifier.size(18.dp))
                }
            }
        }
        Text(
            text = stringResource(Res.string.onboarding_ways_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(start = 10.dp, end = AppDimens.SpacingXs),
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** What starting here agrees to. A screen reader gets each document as an action of its own. */
@Composable
internal fun TermsLine(onOpen: (url: String) -> Unit, modifier: Modifier = Modifier) {
    val terms = stringResource(Res.string.onboarding_terms_terms)
    val privacy = stringResource(Res.string.onboarding_terms_privacy)
    val line = stringResource(Res.string.onboarding_terms, terms, privacy)
    val links = listOf(terms to PaywallConfig.TERMS_OF_USE_URL, privacy to PaywallConfig.PRIVACY_POLICY_URL)
    val look = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold))
    val text = buildAnnotatedString {
        append(line)
        links.forEach { (words, url) ->
            val start = line.indexOf(words)
            if (start >= 0) addLink(LinkAnnotation.Clickable(url, look) { onOpen(url) }, start, start + words.length)
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .testTag("onboarding_terms")
            .semantics {
                customActions = links.map { (words, url) ->
                    CustomAccessibilityAction(words) {
                        onOpen(url)
                        true
                    }
                }
            },
    )
}

/** The offer over a text that is several tasks. It stands on the dock, above the field. */
@Composable
internal fun SplitBand(breakdowns: AiBreakdowns, enabled: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .adaptiveContentWidth(maxWidthDp = BAND_MAX_WIDTH_DP)
            .padding(horizontal = AppDimens.SpacingMd)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer, BandShape)
            .clip(BandShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag("onboarding_split")
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .heightIn(min = 60.dp)
            .padding(start = 8.dp, top = 6.dp, end = 12.dp, bottom = 6.dp),
    ) {
        GistiCloud(width = 42.dp)
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.onboarding_split_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = when (breakdowns) {
                    AiBreakdowns.Unknown, AiBreakdowns.Premium -> stringResource(Res.string.onboarding_split_ai)
                    is AiBreakdowns.Left ->
                        if (breakdowns.count > 0) {
                            stringResource(Res.string.onboarding_split_left, breakdowns.count)
                        } else {
                            stringResource(Res.string.onboarding_split_none)
                        }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Steps up to a flag, on a 64 x 40 field. */
private fun DrawScope.drawSteps() = scale(size.width / 64f, size.height / 40f, pivot = Offset.Zero) {
    val steps = Path().apply {
        moveTo(3f, 37f)
        lineTo(18f, 37f)
        lineTo(18f, 27f)
        lineTo(33f, 27f)
        lineTo(33f, 17f)
        lineTo(48f, 17f)
        lineTo(48f, 37f)
        close()
    }
    val mark = AppTilePalette.Green.mark
    drawPath(steps, mark)
    drawPath(steps, mark, style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawLine(AppTilePalette.Ink, Offset(42f, 15f), Offset(42f, 2f), strokeWidth = 2.5f, cap = StrokeCap.Round)
    val flag = Path().apply {
        moveTo(43f, 2.5f)
        lineTo(55f, 6.5f)
        lineTo(43f, 11f)
        close()
    }
    drawPath(flag, AppTilePalette.Sun)
}

/** A voice as eight bars, on a 60 x 34 field. */
private fun DrawScope.drawVoice() = scale(size.width / 60f, size.height / 34f, pivot = Offset.Zero) {
    VoiceBars.forEachIndexed { i, height ->
        drawRoundRect(
            color = AppTilePalette.Lilac.mark,
            topLeft = Offset(1f + i * 7.5f, 17f - height / 2f),
            size = Size(4f, height),
            cornerRadius = CornerRadius(2f),
        )
    }
}

private val VoiceBars = listOf(10f, 20f, 32f, 16f, 28f, 12f, 22f, 9f)

private val LabelRow = 32.dp
private val TileHeight = 112.dp
private val PictureHeight = 46.dp
private val MarkShape = RoundedCornerShape(10.dp)
private val MarkRing = RoundedCornerShape(12.dp)
private val BandShape = RoundedCornerShape(20.dp)

/** The dock's own content width. */
private const val BAND_MAX_WIDTH_DP = 664
private const val DISABLED_ALPHA = 0.5f
