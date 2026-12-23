package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskOpSource
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiFrame
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.CappedFontScale
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskFirstFitText
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskGutter
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskLowScale
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskMessageTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskQuietHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTallScale
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileEnv
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileIcons
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.LocalDeskTileEditing
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskCappedSp
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskText
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.label
import org.jetbrains.compose.resources.stringResource
import kotlin.math.hypot

/**
 * An AI widget (DESIGN_SPEC ai-widget-2026-12-23 §3): its label, the big answer and an object that counts. The Large
 * size adds a sheet of paper beside them and moves nothing.
 *
 * @param tileId the kept tile, null for a draft.
 * @param squareWidth the width of the Square size when the caller animates the width; null = half of the tile.
 * @param newList the source list does not exist yet: the sheet says so and has no button that would need it.
 */
@Composable
internal fun DeskAiTile(
    data: DeskTileData.Ai,
    size: DeskTileSize,
    env: DeskTileEnv,
    modifier: Modifier = Modifier,
    tileId: Long? = null,
    squareWidth: Dp? = null,
    newList: Boolean = false,
    reveal: DeskAiReveal? = null,
    buildHeight: Float = 0f,
) {
    val recipe = data.recipe
    val content = data.content
    when {
        recipe == null || content is DeskAiContent.Unsupported -> DeskMessageTile(
            kind = DeskTileKind.AiWidget,
            colors = AppTilePalette.Graphite,
            size = size,
            title = stringResource(Res.string.desk_ai_update_title),
            body = stringResource(Res.string.desk_ai_update_line),
            action = stringResource(Res.string.desk_checklist_remove),
            icon = DeskTileIcons.Close,
            onAction = { if (tileId != null) env.onIntent(DeskIntent.RemoveTile(tileId, DeskOpSource.TileMenu)) },
            modifier = modifier,
        )
        content is DeskAiContent.TargetGone -> DeskMessageTile(
            kind = DeskTileKind.AiWidget,
            colors = recipe.accent.colors,
            size = size,
            title = stringResource(Res.string.desk_ai_date_gone),
            body = recipe.title,
            action = stringResource(Res.string.desk_ai_pick_date),
            icon = DeskTileIcons.Today,
            onAction = { env.onIntent(DeskIntent.Ai(DeskAiAction.Open(DeskAiEntry.TileMenu, tileId))) },
            modifier = modifier,
        )
        content is DeskAiContent.SourceGone -> DeskMessageTile(
            kind = DeskTileKind.AiWidget,
            colors = AppTilePalette.Graphite,
            size = size,
            title = content.lastKnownTitle?.let { stringResource(Res.string.desk_tile_gone_title, it) } ?: stringResource(Res.string.desk_tile_gone_unknown),
            body = stringResource(Res.string.desk_tile_gone_pick),
            action = stringResource(Res.string.desk_tile_choose_list),
            icon = DeskTileIcons.List,
            onAction = { if (tileId != null) env.actions.onChooseList(tileId) else env.onIntent(DeskIntent.Ai(DeskAiAction.OpenLists)) },
            modifier = modifier,
            onRemove = tileId?.let { id -> { env.onIntent(DeskIntent.RemoveTile(id, DeskOpSource.TileMenu)) } },
        )
        content is DeskAiContent.Ready -> CountingTile(recipe, content, size, env, modifier, squareWidth, newList, reveal, buildHeight)
    }
}

@Composable
private fun CountingTile(
    recipe: DeskAiRecipe,
    content: DeskAiContent.Ready,
    size: DeskTileSize,
    env: DeskTileEnv,
    modifier: Modifier,
    squareWidth: Dp?,
    newList: Boolean,
    reveal: DeskAiReveal?,
    buildHeight: Float,
) {
    val colors = recipe.accent.colors
    val frame = DeskAiFrame.of(size.cols, size.rows)
    val phrase = deskAiPhrase(recipe, content)
    val drawn = recipe.tileObject.drawnFor(recipe.measure, content.drawing, hasTotal = content.total != null || content.goal != null)
    val epochDay = content.targetEpochDay
    val open = Modifier.openSource(content, env, enabled = !newList)

    AiField(colors, modifier, reveal) {
        if (frame == DeskAiFrame.Line) {
            CappedFontScale(DeskLowScale) {
                BoxWithConstraints(open.fillMaxSize()) {
                    Row(Modifier.fillMaxSize().padding(start = PictureStart, end = PictureInset, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Words(recipe.title, phrase, colors, 25f, null) }
                        if (this@BoxWithConstraints.maxWidth >= LineObjectFrom) {
                            DeskAiObjectPicture(
                                drawn,
                                content.drawing,
                                epochDay,
                                colors,
                                Modifier.padding(start = 8.dp, end = if (LocalDeskTileEditing.current) 36.dp else 0.dp).width(118.dp).fillMaxHeight(),
                            )
                        }
                    }
                }
            }
            return@AiField
        }
        CappedFontScale(DeskTallScale) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val large = frame == DeskAiFrame.Large
                val half = squareWidth ?: if (large) (maxWidth - DeskGutter) / 2 else maxWidth
                val sheetWidth = half + DeskGutter - SheetInset
                Row(Modifier.fillMaxSize()) {
                    Column(open.width(half).fillMaxHeight().padding(start = PictureStart, end = PictureInset, top = PictureInset, bottom = PictureInset)) {
                        Words(recipe.title, phrase, colors, 28f, reveal)
                        DeskAiObjectPicture(
                            drawn,
                            content.drawing,
                            epochDay,
                            colors,
                            Modifier.padding(top = 8.dp).fillMaxWidth().weight(1f),
                            reveal,
                            buildHeight,
                        )
                    }
                    if (large) {
                        // At its full width whatever the tile's: a tile that grows uncovers the sheet, never squeezes it.
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .wrapContentWidth(Alignment.Start, unbounded = true)
                                .width(sheetWidth)
                                .padding(vertical = SheetInset)
                                .then(if (reveal == null) Modifier else Modifier.graphicsLayer { translationX = (1f - reveal.sheet()) * (this.size.width + SheetInset.toPx()) })
                                .clip(AppDeskShapes.Inset)
                                .drawBehind { drawRect(AppTilePalette.Paper) },
                        ) {
                            CompositionLocalProvider(LocalContentColor provides colors.onPaper) { DeskAiPaper(recipe, content, colors, env, newList) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Words(title: String, phrase: List<String>, colors: AppTileColors, size: Float, reveal: DeskAiReveal?) {
    DeskQuietHeader(icon = null, title = title, modifier = Modifier.revealLine(reveal, 0), colors = colors)
    DeskFirstFitText(phrase, deskText(deskCappedSp(size), FontWeight.Bold, 1.18f), AppTilePalette.Ink, Modifier.fillMaxWidth().revealLine(reveal, 1))
}

/** Tap on the words or the object: the list behind the number, or the Inbox when the widget counts every list. */
@Composable
private fun Modifier.openSource(content: DeskAiContent.Ready, env: DeskTileEnv, enabled: Boolean): Modifier =
    if (!enabled) this else clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button) {
        val list = content.checklistId
        env.onIntent(if (list != null) DeskIntent.OpenChecklist(list, null) else DeskIntent.OpenOverflow(DeskHeroDay.Today))
    }

/** The tile's field; a new colour fades in, and the reveal floods it over the graphite of the build. */
@Composable
private fun AiField(colors: AppTileColors, modifier: Modifier, reveal: DeskAiReveal?, content: @Composable BoxScope.() -> Unit) {
    val ground by animateColorAsState(colors.ground, if (LocalReducedMotion.current) snap() else tween(GROUND_MILLIS, easing = AppMotion.EffectsEasing), label = "ground")
    Box(
        modifier
            .clip(AppDeskShapes.Tile)
            .drawBehind {
                if (reveal == null) {
                    drawRect(ground)
                    return@drawBehind
                }
                drawRect(AppTilePalette.Graphite.ground)
                // From the middle of the picture, which stands in the start half.
                val center = Offset(minOf(size.width / 2, size.height / 2 * 0.95f), size.height * 0.62f)
                drawCircle(colors.ground, radius = hypot(size.width, size.height) * reveal.flood(), center = center)
            },
    ) {
        CompositionLocalProvider(LocalContentColor provides AppTilePalette.Ink) { content() }
    }
}

private const val GROUND_MILLIS = 200
private val SheetInset = 10.dp

/** A one-row tile shows its object only when the words keep enough room beside it. */
private val LineObjectFrom = 180.dp
