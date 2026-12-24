package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The line icons of the Home tiles: one weight, round ends, drawn for 18dp captions and 22dp buttons. */
internal object DeskTileIcons {
    val Today by icon("M7 5h10a3 3 0 0 1 3 3v9a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3zM4 10h16M8 3v4M16 3v4M9 15l2.2 2 4-4")
    val Bell by icon("M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15zM10 21h4")
    val List by icon("M3 6l1.6 1.6L7.5 4.7M3 13l1.6 1.6 2.9-2.9M11 7h10M11 14h10M11 20h7M3.5 20h3")
    val Progress by icon("M4 4v16M20 4v16M4 9h16M4 16h16M8 6.5v5M11 6.5v5M8 13.5v5M16 13.5v5")
    val Week by icon("M4 20h16M6 16v-4M11 16V6M16 16v-7")
    val Folder by icon("M3 7a2 2 0 0 1 2-2h4l2.5 3H19a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    val Camera by icon("M4 8h3.5L9 5.5h6L16.5 8H20a1.5 1.5 0 0 1 1.5 1.5v8A1.5 1.5 0 0 1 20 19H4a1.5 1.5 0 0 1-1.5-1.5v-8A1.5 1.5 0 0 1 4 8zM15.5 13a3.5 3.5 0 1 1-7 0 3.5 3.5 0 0 1 7 0z")

    val Plus by icon("M12 5v14M5 12h14", BUTTON_WEIGHT)
    val Check by icon("M5 12.5l4.5 4.5L19 7", BUTTON_WEIGHT)
    val Refresh by icon("M19 8a8 8 0 1 0 1 6M20 4v5h-5", BUTTON_WEIGHT)
    val Close by icon("M6 6l12 12M18 6L6 18", BUTTON_WEIGHT)
    val Link by icon("M10 14a4 4 0 0 0 5.7 0l3-3A4 4 0 0 0 13 5.3l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3A4 4 0 0 0 11 18.7l1-1", BUTTON_WEIGHT)

    private const val CAPTION_WEIGHT = 1.9f
    private const val BUTTON_WEIGHT = 2.2f

    private fun icon(path: String, weight: Float = CAPTION_WEIGHT): Lazy<ImageVector> = lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = weight,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()
    }
}
