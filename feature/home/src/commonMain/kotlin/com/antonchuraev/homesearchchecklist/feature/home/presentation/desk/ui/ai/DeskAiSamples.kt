package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAccent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDrawing
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiExample
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiMeasure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSheetData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSource
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.CappedFontScale
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileEnv
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.InertCover
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// Made-up widgets for the example strip and the gallery card, drawn by the real tile.

/** The words an example puts into the field. */
internal val DeskAiExample.wishRes: StringResource
    get() = when (this) {
        DeskAiExample.Trip -> Res.string.desk_ai_wish_trip
        DeskAiExample.Books -> Res.string.desk_ai_wish_books
        DeskAiExample.Workouts -> Res.string.desk_ai_wish_workouts
        DeskAiExample.Groceries -> Res.string.desk_ai_wish_groceries
        DeskAiExample.Renovation -> Res.string.desk_ai_wish_renovation
    }

@Composable
internal fun DeskAiExample.sample(today: Long): DeskTileData.Ai = when (this) {
    DeskAiExample.Trip -> sample(
        Res.string.desk_ai_label_trip, DeskAiMeasure.Countdown, DeskAiAccent.Blue, DeskAiObject.Calendar,
        number = 17, DeskAiDrawing(done = 0), targetEpochDay = today + 17,
    )
    DeskAiExample.Books -> sample(Res.string.desk_ai_label_books, DeskAiMeasure.Done, DeskAiAccent.Lilac, DeskAiObject.Shelf, number = 14, DeskAiDrawing(done = 14))
    DeskAiExample.Workouts -> sample(
        Res.string.desk_ai_label_workouts, DeskAiMeasure.Done, DeskAiAccent.Pink, DeskAiObject.Barbell,
        number = 3, DeskAiDrawing(done = 3, ahead = 1, share = 0.75f), goal = 4,
    )
    DeskAiExample.Groceries -> sample(Res.string.desk_sample_groceries, DeskAiMeasure.Left, DeskAiAccent.Peach, DeskAiObject.Basket, number = 5, DeskAiDrawing(done = 5), total = 9)
    DeskAiExample.Renovation -> sample(
        Res.string.desk_ai_label_renovation, DeskAiMeasure.Progress, DeskAiAccent.Amber, DeskAiObject.Roller,
        number = 12, DeskAiDrawing(done = 12, ahead = 6, share = 12f / 18f), total = 18,
    )
}

@Composable
private fun sample(
    title: StringResource,
    measure: DeskAiMeasure,
    accent: DeskAiAccent,
    tileObject: DeskAiObject,
    number: Int,
    drawing: DeskAiDrawing,
    total: Int? = null,
    goal: Int? = null,
    targetEpochDay: Long? = null,
): DeskTileData.Ai {
    val label = stringResource(title)
    return DeskTileData.Ai(
        recipe = DeskAiRecipe(id = "sample", title = label, measure = measure, accent = accent, tileObject = tileObject, source = DeskAiSource.List, goal = goal),
        content = DeskAiContent.Ready(
            number = number,
            drawing = drawing,
            sheet = DeskAiSheetData.Rows(emptyList()),
            total = total,
            goal = goal,
            targetEpochDay = targetEpochDay,
            sourceTitle = label,
        ),
    )
}

/** A picture of a Square tile at [scale]: the real tile, deaf to touches and silent for a screen reader. */
@Composable
internal fun DeskAiStillTile(data: DeskTileData.Ai, env: DeskTileEnv, scale: Float, modifier: Modifier = Modifier) {
    Box(modifier.size(StillWidth * scale, StillHeight * scale).clipToBounds().clearAndSetSemantics {}) {
        CappedFontScale(1f) {
            DeskAiTile(
                data,
                DeskTileSize.Square,
                env,
                Modifier
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = scale
                        scaleY = scale
                    }
                    .requiredSize(StillWidth, StillHeight),
            )
        }
        InertCover()
    }
}

internal val StillWidth: Dp = 186.dp
internal val StillHeight: Dp = 208.dp
