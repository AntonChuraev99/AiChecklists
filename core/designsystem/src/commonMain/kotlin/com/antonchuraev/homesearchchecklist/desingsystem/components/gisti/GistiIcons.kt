package com.antonchuraev.homesearchchecklist.desingsystem.components.gisti

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Gisti's glyph family (WAVE2-NEW 4.2): 24 x 24, stroke 2, round caps and joins, no fill (except
 * [Stop]). Draw through `Icon`, which tints them.
 */
object GistiIcons {
    val Plus: ImageVector by lazy { stroked("Plus", "M12 5V19M5 12H19") }
    val Mic: ImageVector by lazy {
        stroked(
            "Mic",
            "M12 3.5A3 3 0 0 1 15 6.5V11.5A3 3 0 0 1 9 11.5V6.5A3 3 0 0 1 12 3.5Z" +
                "M5.5 11.5A6.5 6.5 0 0 0 18.5 11.5M12 18V21",
        )
    }
    val Call: ImageVector by lazy {
        stroked(
            "Call",
            "M5 4H9L10.5 8.5L8 10.5A12 12 0 0 0 13.5 16L15.5 13.5L20 15V19" +
                "A1.5 1.5 0 0 1 18.4 20.5A15.5 15.5 0 0 1 3.5 5.6A1.5 1.5 0 0 1 5 4Z",
        )
    }
    val Send: ImageVector by lazy { stroked("Send", "M12 19.5V5M5.5 11.5L12 5L18.5 11.5") }
    val Check: ImageVector by lazy { stroked("Check", "M5 12.5L9.5 17L19 7.5") }
    val Close: ImageVector by lazy { stroked("Close", "M6 6L18 18M18 6L6 18") }
    val Stop: ImageVector by lazy {
        builder("Stop").addPath(
            pathData = addPathNodes(
                "M9 6H15A3 3 0 0 1 18 9V15A3 3 0 0 1 15 18H9A3 3 0 0 1 6 15V9A3 3 0 0 1 9 6Z",
            ),
            fill = SolidColor(Color.Black),
        ).build()
    }
    val Photo: ImageVector by lazy {
        stroked(
            "Photo",
            "M6.5 4.5H17.5A2 2 0 0 1 19.5 6.5V17.5A2 2 0 0 1 17.5 19.5H6.5A2 2 0 0 1 4.5 17.5V6.5" +
                "A2 2 0 0 1 6.5 4.5ZM9 9.2H9.01M5 16.5L9 12.5L12 15.5L15.5 11.5L19.5 16",
        )
    }
    val File: ImageVector by lazy {
        stroked(
            "File",
            "M13.5 3.5H7A1.5 1.5 0 0 0 5.5 5V19A1.5 1.5 0 0 0 7 20.5H17A1.5 1.5 0 0 0 18.5 19V8.5Z" +
                "M13.5 3.5V8.5H18.5M9 13H15M9 16.5H13",
        )
    }
    val Link: ImageVector by lazy {
        stroked(
            "Link",
            "M10 14A4 4 0 0 0 15.7 14L18.7 11A4 4 0 0 0 13 5.3L12 6.3" +
                "M14 10A4 4 0 0 0 8.3 10L5.3 13A4 4 0 0 0 11 18.7L12 17.7",
        )
    }
    val Text: ImageVector by lazy { stroked("Text", "M5 7H19M5 12H19M5 17H13") }
    val Audio: ImageVector by lazy { stroked("Audio", "M5 10V14M8.5 7V17M12 4.5V19.5M15.5 7V17M19 10V14") }

    private fun builder(name: String) = ImageVector.Builder(
        name = "Gisti$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )

    private fun stroked(name: String, data: String): ImageVector = builder(name).addPath(
        pathData = addPathNodes(data),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}
