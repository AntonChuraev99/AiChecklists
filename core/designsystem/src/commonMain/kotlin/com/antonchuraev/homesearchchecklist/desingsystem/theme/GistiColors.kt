package com.antonchuraev.homesearchchecklist.desingsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor

/**
 * Gisti "variant D" accent tokens that live on top of the Material 3
 * [androidx.compose.material3.ColorScheme] but are intentionally **not** part of
 * the standard Material role set:
 *
 *  - the **AI gradient** (blue → indigo sheen) used for sparkle moments,
 *  - per-checklist **avatar tints** for the list cards,
 *  - the priority **star** gold,
 *  - a **calm completion green** for 100%-done states.
 *
 * Every accessor reads [LocalIsDarkTheme] (the *user-selected* theme, which may
 * differ from the system theme) so tokens follow the app theme correctly.
 *
 * Usage:
 * ```kotlin
 * Box(Modifier.background(GistiColors.aiGradient, RoundedCornerShape(9.dp)))
 * Icon(Icons.Filled.Star, null, tint = GistiColors.star)
 * val tint = GistiColors.avatarTint(checklist.id)
 * ```
 */
object GistiColors {

    // ── AI gradient endpoints (light vs dark per design spec) ──
    // Redesign B (2026-10-16): one step deeper so the WHITE glyph/label on the gradient clears AA.
    // Light: white on start 3.12 → 4.67:1, on end 4.86 → 5.96:1 (was #2196F3 → #5C6BC0).
    // Dark:  white on start 3.35 → 4.84:1, on end 3.72 → 5.34:1 (was #3E8DF0 → #6E7CE2).
    private val AiFromLight = Color(0xFF1A73D9)
    private val AiToLight = Color(0xFF4F5BB8)
    private val AiFromDark = Color(0xFF2A6FD6)
    private val AiToDark = Color(0xFF5562C4)

    /** Diagonal AI sheen for sparkle tiles, "Create/Fill with AI" buttons, the FAB. */
    val aiGradient: Brush
        @Composable @ReadOnlyComposable
        get() = if (LocalIsDarkTheme.current) {
            Brush.linearGradient(listOf(AiFromDark, AiToDark))
        } else {
            Brush.linearGradient(listOf(AiFromLight, AiToLight))
        }

    /**
     * The accent run of a two-tone headline ("Turn anything into **a checklist**").
     *
     * Light = [aiGradient]. Dark = solid `colorScheme.primary`: the dark gradient (`#2A6FD6`→`#5562C4`)
     * on the `#161412` page is only ~3.3–3.8:1 and reads dim next to the light lead text, while the
     * dark `primary` clears ~10:1 (onboarding refresh DESIGN_SPEC §5, 2026-11-04).
     */
    val aiHeadlineBrush: Brush
        @Composable @ReadOnlyComposable
        get() = if (LocalIsDarkTheme.current) {
            SolidColor(MaterialTheme.colorScheme.primary)
        } else {
            Brush.linearGradient(listOf(AiFromLight, AiToLight))
        }

    /** Solid first AI color — for tints/borders where a gradient is too heavy. */
    val aiStart: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalIsDarkTheme.current) AiFromDark else AiFromLight

    val aiEnd: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalIsDarkTheme.current) AiToDark else AiToLight

    // ── Priority star amber ──
    /**
     * Priority star glyph. Redesign B makes the inline star a SOLE-channel indicator on the grouped
     * task row (the priority bar is not drawn there), so the light value is the same darkened amber
     * as [priorityIndicator]: `#A86400` is 4.61:1 on the cream card (the old `#F4A923` was 1.96:1).
     * Dark keeps `#F5B544`.
     */
    val star: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalIsDarkTheme.current) Color(0xFFF5B544) else Color(0xFFA86400)

    /**
     * Priority indicator when the shape carrying it is the ONLY channel — the 3dp bar along a task
     * row's leading edge, where [star] would fail contrast.
     *
     * [star] is tuned as a *glyph* colour: a star icon reads at 16dp because its silhouette carries
     * the meaning, and the surrounding text says the rest. A 3dp bar has no silhouette and no label —
     * it is a non-text UI element that must clear WCAG 1.4.11 (3:1) on its own, and `#F4A923` gives
     * only ~2:1 against the white card. Redesign B (2026-10-16) takes the light value to `#A86400`
     * (4.61:1 on the cream card, was `#C67C00` at 3.29:1) — the SAME value as [star]: one signal,
     * one colour. It also rings the round checkbox of an important task.
     *
     * Dark keeps [star] unchanged: `#F5B544` on the warm dark card is already far past the bar.
     */
    val priorityIndicator: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalIsDarkTheme.current) Color(0xFFF5B544) else Color(0xFFA86400)

    // ── Calm completion green (100% banners, done progress) ──
    val success: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalIsDarkTheme.current) Color(0xFF5FD08A) else Color(0xFF2E9E5B)

    val successContainer: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalIsDarkTheme.current) Color(0xFF152A1E) else Color(0xFFE7F4EC)

    val onSuccessContainer: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalIsDarkTheme.current) Color(0xFF7FD3A2) else Color(0xFF1B5E37)

    // ── Per-checklist avatar tints (deterministic palette) ──
    // The domain model has no emoji/color field, so the list card derives a stable
    // tint + content color from the checklist id. 6 calm hues, light & dark variants.
    private val tintsLight = listOf(
        Color(0xFFE7F4EC), // green
        Color(0xFFE3F2FD), // blue
        Color(0xFFFFF1E6), // peach
        Color(0xFFF0EAFB), // lilac
        Color(0xFFFDEBF0), // pink
        Color(0xFFFFF8E1), // amber
        Color(0xFFDFF1F2), // teal
        Color(0xFFE8EBEE), // slate
    )
    private val tintsDark = listOf(
        Color(0xFF1B2A20),
        Color(0xFF15304A),
        Color(0xFF2E2317),
        Color(0xFF241E34),
        Color(0xFF34202A),
        Color(0xFF332B16),
        Color(0xFF122E30),
        Color(0xFF282D33),
    )
    // Redesign B (2026-10-16): darkened so the monogram (which is TEXT) clears AA on its own tint —
    // 5.03–6.10:1, was 2.16–4.16:1. Same six hues in the same order.
    private val tintContentLight = listOf(
        Color(0xFF1D6B40),
        Color(0xFF1565C0),
        Color(0xFFA04A12),
        Color(0xFF6340B5),
        Color(0xFFA52F5C),
        Color(0xFF7E5800),
        Color(0xFF0E6068),
        Color(0xFF47535F),
    )
    private val tintContentDark = listOf(
        Color(0xFF7FD3A2),
        Color(0xFF73B7F5),
        Color(0xFFE3A877),
        Color(0xFFB9A2EC),
        Color(0xFFE69BB6),
        Color(0xFFE6C76E),
        Color(0xFF7CCBD2),
        Color(0xFFB6C1CC),
    )

    /** Stable pale background tint for a checklist avatar tile, derived from [key]. */
    @Composable
    @ReadOnlyComposable
    fun avatarTint(key: Long): Color {
        val list = if (LocalIsDarkTheme.current) tintsDark else tintsLight
        return list[paletteIndex(key, AutoPaletteSize)]
    }

    /** Stable saturated content color (icon/monogram) matching [avatarTint] for the same [key]. */
    @Composable
    @ReadOnlyComposable
    fun avatarContent(key: Long): Color {
        val list = if (LocalIsDarkTheme.current) tintContentDark else tintContentLight
        return list[paletteIndex(key, AutoPaletteSize)]
    }

    // ── Deep project fills (next-task card, 2026-12-24) ──
    // White text on top: 6.6:1 or more on every fill, so one set serves both themes. Same six hues in
    // the same order as the avatar palette above.
    private val solids = listOf(
        Color(0xFF14663A), // green
        Color(0xFF0B4F9E), // blue
        Color(0xFF9A3F0B), // terracotta (the palette's peach)
        Color(0xFF54309C), // violet
        Color(0xFFA3224F), // pink
        Color(0xFF6B4A00), // amber
        Color(0xFF0B5C63), // teal
        Color(0xFF46515C), // slate
    )

    /** Text, icons and the button plate on top of [projectSolid] / [inboxSolid]. */
    val onSolid: Color = Color(0xFFFFFDF9)

    /** Deep fill of the system Inbox, which has no hue of its own: the brand blue. */
    val inboxSolid: Color = solids[1]

    /** Deep fill of a project, the same hue as [avatarContent] for the same [key]. */
    fun projectSolid(key: Long): Color = solids[paletteIndex(key, AutoPaletteSize)]

    // ── The user's project colour ──
    // `colorIndex` is a position in the palette above and is STORED: never reorder. null = not chosen,
    // the colour follows the id over the first [AutoPaletteSize] hues only.

    /** Automatic colours stay on the six original hues, so no existing project changes colour. */
    private const val AutoPaletteSize = 6

    /** How many colours a colour picker offers: indices `0 until ProjectColorCount`. */
    const val ProjectColorCount: Int = 8

    /** Palette position of a project. A chosen index wins over the id and wraps if out of range. */
    fun projectColorIndex(checklistId: Long, colorIndex: Int?): Int =
        colorIndex?.mod(ProjectColorCount) ?: paletteIndex(checklistId, AutoPaletteSize)

    /** Deep fill of a project; [onSolid] goes on top. */
    fun projectSolid(checklistId: Long, colorIndex: Int?): Color =
        solids[projectColorIndex(checklistId, colorIndex)]

    /** Pale fill of a project (event card, emoji tile). */
    @Composable
    @ReadOnlyComposable
    fun projectTint(checklistId: Long, colorIndex: Int?): Color =
        paletteTint(projectColorIndex(checklistId, colorIndex))

    /** Theme-aware saturated hue of a project: dots, bars, progress on the page. */
    @Composable
    @ReadOnlyComposable
    fun projectContent(checklistId: Long, colorIndex: Int?): Color =
        paletteContent(projectColorIndex(checklistId, colorIndex))

    /**
     * Palette tint by POSITION (0 green · 1 blue · 2 peach · 3 lilac · 4 pink · 5 amber), for UI that
     * needs a specific hue rather than one derived from a checklist id — e.g. the Inbox section-header
     * icon tiles. [index] wraps with `mod`, so any Int is safe.
     */
    @Composable
    @ReadOnlyComposable
    fun paletteTint(index: Int): Color {
        val list = if (LocalIsDarkTheme.current) tintsDark else tintsLight
        return list[index.mod(list.size)]
    }

    /** Content colour (icon / monogram) matching [paletteTint] for the same [index]. */
    @Composable
    @ReadOnlyComposable
    fun paletteContent(index: Int): Color {
        val list = if (LocalIsDarkTheme.current) tintContentDark else tintContentLight
        return list[index.mod(list.size)]
    }

    /** Pure, testable index mapping — same checklist id always maps to the same hue. */
    fun paletteIndex(key: Long, size: Int): Int {
        val mixed = key xor (key ushr 32)
        val mod = (mixed % size).toInt()
        return if (mod < 0) mod + size else mod
    }
}
