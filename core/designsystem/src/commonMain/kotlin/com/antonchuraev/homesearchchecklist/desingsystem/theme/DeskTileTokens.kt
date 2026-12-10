package com.antonchuraev.homesearchchecklist.desingsystem.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * The six desk accents of the Home Deck tiles (DESIGN_SPEC R4.2). The ORDER is the avatar palette's
 * order in [GistiColors] (0 green · 1 blue · 2 peach · 3 lilac · 4 pink · 5 amber), so a list that is
 * green as an Inbox avatar is green on the desk too — see [AppDeskColors.accentFor].
 */
enum class AppAccent { Green, Blue, Peach, Lilac, Pink, Amber }

/**
 * One accent, resolved for the current theme.
 *
 * @property ink fills and strokes: progress, the done tick, day circles, the capture glyph's ground.
 * @property text text and icons on the tile or on [tint] — AA on white in light.
 * @property tint [ink] mixed into the tile at [AppDeskColors.TINT_SHARE]: icon plates, chip grounds,
 *   ring and bar tracks, capture buttons, the tonal Done.
 * @property onText content drawn ON a solid [text] fill (the "in 25 min" chip).
 */
@Immutable
data class AppAccentColors(val ink: Color, val text: Color, val tint: Color, val onText: Color)

/**
 * Surfaces and accents of the Home Deck tiles (DESIGN_SPEC R4, owner-approved 2026-12-07). Scope is the
 * desk TILES only — the page ground, the bottom chrome and the header keep their own tokens.
 *
 * The tints are not hand-typed pastels: each is [ink] mixed into the tile surface by ONE share,
 * [TINT_SHARE] — the canvas's «Цветность» slider. Re-tuning the whole desk is one number.
 */
object AppDeskColors {

    /** Share of the accent ink in its tint (`mix(ink, tile, 0.16)`). */
    const val TINT_SHARE: Float = 0.16f

    private val TileLight = Color(0xFFFFFFFF)
    private val TileBorderLight = Color(0xFFDDD6CA)
    private val TileDividerLight = Color(0xFFEFEAE2)
    private val TileMetaLight = Color(0xFF5A5560)
    private val OverdueRingLight = Color(0xFFC0392B)
    private val UncheckedRingLight = Color(0xFF8F8A94)

    // Light: R4.2 table. Dark: the avatar palette's dark content colours (already tuned for the dark
    // card), one value for ink and text — dark is kept legible, not polished (owner, project memory).
    private val InkLight = listOf(0xFF2E9E5B, 0xFF1565C0, 0xFFE8833A, 0xFF7E5BD0, 0xFFD24B7E, 0xFFD9A21E).map(::Color)
    private val TextLight = listOf(0xFF1F7A45, 0xFF1565C0, 0xFFB4561A, 0xFF6B46C1, 0xFFB83268, 0xFF8A6100).map(::Color)
    private val InkDark = listOf(0xFF7FD3A2, 0xFF73B7F5, 0xFFE3A877, 0xFFB9A2EC, 0xFFE69BB6, 0xFFE6C76E).map(::Color)
    private val OnTextDark = Color(0xFF1D1B20)

    /**
     * `mix(ink, base, share)` per sRGB channel — the canvas formula (`255 + (c − 255)·k` on white),
     * NOT `androidx.compose.ui.graphics.lerp`, which interpolates in Oklab and lands on other values.
     */
    fun mix(base: Color, ink: Color, share: Float = TINT_SHARE): Color = Color(
        red = base.red + (ink.red - base.red) * share,
        green = base.green + (ink.green - base.green) * share,
        blue = base.blue + (ink.blue - base.blue) * share,
        alpha = 1f,
    )

    /** The accent a list keeps on every tile — same id, same hue as its avatar ([GistiColors.paletteIndex]). */
    fun accentFor(key: Long): AppAccent = AppAccent.entries[GistiColors.paletteIndex(key, AppAccent.entries.size)]

    /** Light-theme values, pure — for tests and the Glance step (R4.5) that has no composition. */
    fun lightAccent(accent: AppAccent): AppAccentColors {
        val ink = InkLight[accent.ordinal]
        return AppAccentColors(ink = ink, text = TextLight[accent.ordinal], tint = mix(TileLight, ink), onText = Color.White)
    }

    @Composable
    @ReadOnlyComposable
    fun accent(accent: AppAccent): AppAccentColors = if (LocalIsDarkTheme.current) {
        val ink = InkDark[accent.ordinal]
        AppAccentColors(ink = ink, text = ink, tint = mix(tile(), ink), onText = OnTextDark)
    } else {
        lightAccent(accent)
    }

    /** The tile itself: white in light (R4.1), the dark card in dark. */
    @Composable
    @ReadOnlyComposable
    fun tile(): Color = if (LocalIsDarkTheme.current) AppSurface.card() else TileLight

    /** The tile's 1dp border — the separator from the page now that the ground stays as it is. */
    @Composable
    @ReadOnlyComposable
    fun tileBorder(): Color = if (LocalIsDarkTheme.current) MaterialTheme.colorScheme.outlineVariant else TileBorderLight

    /** Dividers between rows inside a tile. */
    @Composable
    @ReadOnlyComposable
    fun tileDivider(): Color = if (LocalIsDarkTheme.current) MaterialTheme.colorScheme.surfaceContainerHigh else TileDividerLight

    /** Meta text on a tile (list name, repeat line, "7 open"). */
    @Composable
    @ReadOnlyComposable
    fun tileMeta(): Color = if (LocalIsDarkTheme.current) MaterialTheme.colorScheme.onSurfaceVariant else TileMetaLight

    /** Ring of an overdue task's checkbox; its meta text is `colorScheme.error`. */
    @Composable
    @ReadOnlyComposable
    fun overdueRing(): Color = if (LocalIsDarkTheme.current) MaterialTheme.colorScheme.error else OverdueRingLight

    /**
     * The missed reminder's chip: the `error` family in the accent shape, so the reminder tile swaps
     * peach for it as one set (the word "Missed" carries the meaning too — colour is never the only
     * signal).
     */
    @Composable
    @ReadOnlyComposable
    fun missedAccent(): AppAccentColors = AppAccentColors(
        ink = MaterialTheme.colorScheme.error,
        text = MaterialTheme.colorScheme.error,
        tint = MaterialTheme.colorScheme.errorContainer,
        onText = MaterialTheme.colorScheme.onError,
    )

    /** Ring of an ordinary unchecked task on a tile. */
    @Composable
    @ReadOnlyComposable
    fun uncheckedRing(): Color = if (LocalIsDarkTheme.current) MaterialTheme.colorScheme.outline else UncheckedRingLight

    /** Struck-through done rows: muted, not gone. */
    @Composable
    @ReadOnlyComposable
    fun doneText(): Color = uncheckedRing()
}

/** Shapes of the Home Deck tiles (DESIGN_SPEC R4.1 / R4.3). */
object AppDeskShapes {
    /** The Today tile — the desk's hero. */
    val TodayTile: CornerBasedShape = RoundedCornerShape(24.dp)

    /** Every other tile. */
    val Tile: CornerBasedShape = RoundedCornerShape(20.dp)

    /** The accent plate behind a tile-header icon (32dp on every tile, Today
     *  included: a 36dp plate would push the Today header past the 40dp budget and cost Wide its row). */
    val IconPlate: CornerBasedShape = RoundedCornerShape(10.dp)

    /** Capture buttons and the tonal Done. */
    val Control: CornerBasedShape = RoundedCornerShape(12.dp)
}
