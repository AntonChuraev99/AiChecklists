package com.antonchuraev.homesearchchecklist.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Row glyphs of the Overview tab, one line family with `GistiIcons`. Draw through `Icon`, which tints them.
 * Circles spell every arc out: the path parser loses a second arc written without its own `a`.
 */
internal object OverviewIcons {
    val Bell by lazy { line("Bell", "M12 4a6 6 0 016 6v4l1.5 3h-15L6 14v-4a6 6 0 016-6zM10 20h4") }
    val Widgets by lazy { line("Widgets", "M4 4h7v9H4zM13 4h7v5h-7zM13 12h7v8h-7zM4 16h7v4H4z") }
    val Globe by lazy {
        line(
            "Globe",
            "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 0 0 0 -17zM3.5 12h17M12 3.5c5 5 5 12 0 17M12 3.5c-5 5-5 12 0 17",
        )
    }
    val Theme by lazy { line("Theme", "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 0 0 0 -17zM12 3.5v17M12 8l5.8-2M12 12.5h8.3M12 17l5.5 1.2") }
    val Plug by lazy { line("Plug", "M9 3.5v5M15 3.5v5M6.5 8.5h11V12a5.5 5.5 0 01-11 0zM12 17.5v3") }
    val Message by lazy { line("Message", "M4 5.5h16v11h-8l-4.5 3.5v-3.5H4z") }
    val Star by lazy { line("Star", "M12 4l2.5 5.2 5.7.8-4.1 4 1 5.7L12 17l-5.1 2.7 1-5.7-4.1-4 5.7-.8z") }
    val SignOut by lazy { line("SignOut", "M10 4.5H5.5v15H10M14 8l4 4-4 4M18 12H9.5") }
    val News by lazy { line("News", "M4 10v4h3l8 4.5V5.5L7 10zM18.5 9.5a4 4 0 010 5M7.5 14l1.2 5h2.5l-1-4") }
    val Chat by lazy { line("Chat", "M12 4.5c4.7 0 8.5 3.1 8.5 7s-3.8 7-8.5 7c-1 0-2-.1-2.9-.4L4.5 20l1.3-3.6c-1.4-1.3-2.3-3-2.3-4.9 0-3.9 3.8-7 8.5-7z") }
    val Mail by lazy { line("Mail", "M3.5 6h17v12.5h-17zM3.5 7l8.5 6.5L20.5 7") }
    val Settings by lazy { line("Settings", "M4 8h9M18 8h2M4 16h2M11 16h9M15.5 5.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 0 0 0 -5zM8.5 13.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 0 0 0 -5z") }
    val Lock by lazy { line("Lock", "M5.5 10.5h13V20h-13zM8 10.5V8a4 4 0 018 0v2.5") }
    val Document by lazy { line("Document", "M6 3.5h12v17H6zM9 8.5h6M9 12h6M9 15.5h3.5") }

    private fun line(name: String, data: String): ImageVector = ImageVector.Builder(
        name = "Overview$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(data),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.9f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}

/** Google's own mark for the sign-in button; brand colours, never tinted. */
internal val GoogleLogo: ImageVector by lazy {
    fun ImageVector.Builder.part(argb: Long, data: String) = addPath(addPathNodes(data), fill = SolidColor(Color(argb)))
    ImageVector.Builder("GoogleLogo", 20.dp, 20.dp, 48f, 48f)
        .part(0xFFEA4335, "M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z")
        .part(0xFF4285F4, "M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z")
        .part(0xFFFBBC05, "M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z")
        .part(0xFF34A853, "M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z")
        .build()
}
