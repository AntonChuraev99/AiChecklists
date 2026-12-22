package com.antonchuraev.homesearchchecklist.desingsystem.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * The six list accents of the Home Deck. The ORDER is the avatar palette's order in [GistiColors]
 * (0 green · 1 blue · 2 peach · 3 lilac · 4 pink · 5 amber), so a list that is green as an Inbox avatar
 * is green on the desk too — see [AppDeskColors.accentFor].
 */
enum class AppAccent { Green, Blue, Peach, Lilac, Pink, Amber }

/** One accent in its pre-R6 pastel form: [ink] fills, [text] on white, [tint] ground, [onText] on a solid fill. */
@Immutable
data class AppAccentColors(val ink: Color, val text: Color, val tint: Color, val onText: Color)

/** Which accent a list has, and the pastel form of an accent (pure, no composition). */
object AppDeskColors {

    /** Share of the accent ink in its tint (`mix(ink, white, 0.16)`). */
    const val TINT_SHARE: Float = 0.16f

    private val InkLight = listOf(0xFF2E9E5B, 0xFF1565C0, 0xFFE8833A, 0xFF7E5BD0, 0xFFD24B7E, 0xFFD9A21E).map(::Color)
    private val TextLight = listOf(0xFF1F7A45, 0xFF1565C0, 0xFFB4561A, 0xFF6B46C1, 0xFFB83268, 0xFF8A6100).map(::Color)

    /**
     * `mix(ink, base, share)` per sRGB channel, NOT `androidx.compose.ui.graphics.lerp`, which
     * interpolates in Oklab and lands on other values.
     */
    fun mix(base: Color, ink: Color, share: Float = TINT_SHARE): Color = Color(
        red = base.red + (ink.red - base.red) * share,
        green = base.green + (ink.green - base.green) * share,
        blue = base.blue + (ink.blue - base.blue) * share,
        alpha = 1f,
    )

    /** The accent a list keeps on every tile — same id, same hue as its avatar ([GistiColors.paletteIndex]). */
    fun accentFor(key: Long): AppAccent = AppAccent.entries[GistiColors.paletteIndex(key, AppAccent.entries.size)]

    fun lightAccent(accent: AppAccent): AppAccentColors {
        val ink = InkLight[accent.ordinal]
        return AppAccentColors(ink = ink, text = TextLight[accent.ordinal], tint = mix(Color.White, ink), onText = Color.White)
    }
}

/**
 * The roles of one Home tile (R6 colour tiles, owner-approved 2026-12-21): a saturated field in one hue,
 * and everything on it from the same hue. The big phrase is always [AppTilePalette.Ink]. The same values
 * in light and dark theme — the field is its own ground.
 *
 * @property ground the field.
 * @property box a recess in the field: the nearest-task row, a clock face, an open bead.
 * @property dim quiet marks and outlines: the rest of the day's path, an open bead's edge.
 * @property mark filled marks: done beads, the path already walked, the time left on a dial.
 * @property soft captions on the field.
 * @property onPaper text on [AppTilePalette.Paper].
 * @property onPaperSoft captions and empty check rings on paper.
 * @property tick actions and done checks on paper.
 */
@Immutable
data class AppTileColors(
    val ground: Color,
    val box: Color,
    val dim: Color,
    val mark: Color,
    val soft: Color,
    val onPaper: Color,
    val onPaperSoft: Color,
    val tick: Color,
)

/** Field colours of the Home tiles and the few colours every tile shares. */
object AppTilePalette {

    /** The phrase on any field. */
    val Ink: Color = Color.White

    /** The one paper of every tile: pads, pills, today's bricks. */
    val Paper: Color = Color(0xFFFFF4E1)
    val PaperLine: Color = Color(0xFFEBDCC2)

    /** "Now" on the day arc, and nothing else on a tile but the photo's own sun. */
    val Sun: Color = Color(0xFFFFC24B)

    /** The same sun from 18:00 on, low over [BlueEvening]. */
    val SunEvening: Color = Color(0xFFFFA45C)

    /** The unlit side of the moon over [BlueNight]; its lit side is [Paper]. */
    val MoonDark: Color = Color(0xFF31508F)

    /** Missed and overdue. Always beside a word. */
    val Alert: Color = Color(0xFFA11D16)
    val AlertGround: Color = Color(0xFFFFDCD2)

    /** A project folder: the done share and the rest. */
    val FolderDone: Color = Color(0xFFF7AE36)
    val FolderRest: Color = Color(0xFFFFE3AE)

    /** The snapshot on the capture tile. */
    val PhotoSky: Color = Color(0xFFF0955B)
    val PhotoHills: Color = Color(0xFF923B01)

    val Blue = tile(0xFF004C9A, 0xFF003A78, 0xFF5CA0F8, 0xFF9DC7FE, 0xFFCCE0FA, 0xFF132741, 0xFF3D597F, 0xFF0A59AD)

    /** [Blue] after 18:00 and after 22:00. The Today tile's own: a list with a blue accent stays [Blue]. */
    val BlueEvening = tile(0xFF33408F, 0xFF27327A, 0xFF8E9BEA, 0xFFBCC6FF, 0xFFDCE1FC, 0xFF132741, 0xFF3D597F, 0xFF0A59AD)
    val BlueNight = tile(0xFF10244F, 0xFF0A1939, 0xFF5F7FC4, 0xFF9DB8EE, 0xFFC9D6F2, 0xFF132741, 0xFF3D597F, 0xFF0A59AD)

    val Green = tile(0xFF0F5B30, 0xFF024621, 0xFF67AE7D, 0xFF7BEDA1, 0xFFCAE7D1, 0xFF0D2E19, 0xFF376345, 0xFF1F6B3D)
    val Peach = tile(0xFF923B01, 0xFF752D00, 0xFFF48B5A, 0xFFFFC1A5, 0xFFF7D6C8, 0xFF3C1D0E, 0xFF794B36, 0xFF943C02)
    val Lilac = tile(0xFF543098, 0xFF421783, 0xFFA587F9, 0xFFC7B8FE, 0xFFDFD9F8, 0xFF28213F, 0xFF5A507B, 0xFF633FAE)
    val Pink = tile(0xFF871C49, 0xFF6F0037, 0xFFEA769D, 0xFFFEB1C7, 0xFFF7D3DC, 0xFF3C1A25, 0xFF784756, 0xFF9A2957)
    val Amber = tile(0xFF573B06, 0xFF412A01, 0xFFB08F5F, 0xFFFEBD53, 0xFFEEDBC0, 0xFF352201, 0xFF6E5327, 0xFF745422)

    /** No list, no kind of its own: quick capture and a tile whose list is gone. */
    val Graphite = tile(0xFF33302A, 0xFF47433B, 0xFF8C857A, 0xFFF2E6D2, 0xFFDDD5C8, 0xFF2A2620, 0xFF625A4E, 0xFF4A453C)

    fun of(accent: AppAccent): AppTileColors = when (accent) {
        AppAccent.Green -> Green
        AppAccent.Blue -> Blue
        AppAccent.Peach -> Peach
        AppAccent.Lilac -> Lilac
        AppAccent.Pink -> Pink
        AppAccent.Amber -> Amber
    }

    /** The field of a list's own tile ([AppDeskColors.accentFor]). */
    fun ofList(key: Long): AppTileColors = of(AppDeskColors.accentFor(key))

    private fun tile(ground: Long, box: Long, dim: Long, mark: Long, soft: Long, onPaper: Long, onPaperSoft: Long, tick: Long) =
        AppTileColors(Color(ground), Color(box), Color(dim), Color(mark), Color(soft), Color(onPaper), Color(onPaperSoft), Color(tick))
}

/** Shapes of the Home tiles. */
object AppDeskShapes {
    val Tile: CornerBasedShape = RoundedCornerShape(24.dp)

    /** A paper panel or a recessed row inside a tile. */
    val Inset: CornerBasedShape = RoundedCornerShape(15.dp)

    /** The "Missed" chip. */
    val Chip: CornerBasedShape = RoundedCornerShape(9.dp)
}
