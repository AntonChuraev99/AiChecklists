package com.antonchuraev.homesearchchecklist.desingsystem.illustrations

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp

/** The golden tick of Gisti's cloud, on its own: the seal under an agreement. Decoration, has no description. */
val GistiSeal: ImageVector by lazy {
    fun ImageVector.Builder.tick(color: Color, width: Float, draw: PathBuilder.() -> Unit) = apply {
        addPath(
            pathData = PathBuilder().apply(draw).nodes,
            stroke = SolidColor(color),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    ImageVector.Builder("GistiSeal", 72.dp, 72.dp, 72f, 72f)
        .tick(Color(0xFFD98E04), 17f) { moveTo(12f, 47f); lineTo(27f, 61f); lineTo(60f, 15f) }
        .tick(Color(0xFFFFB81F), 17f) { moveTo(12f, 44f); lineTo(27f, 58f); lineTo(60f, 12f) }
        .tick(Color(0xFFFFD566), 4f) { moveTo(12f, 41f); lineTo(26f, 53f); lineTo(57f, 11f) }
        .build()
}
