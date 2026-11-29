package com.antonchuraev.homesearchchecklist.widget.ui

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider
import androidx.glance.color.ColorProviders
import androidx.glance.color.DynamicThemeColorProviders
import androidx.glance.color.colorProviders
import androidx.glance.unit.ColorProvider
import com.antonchuraev.homesearchchecklist.desingsystem.theme.DarkColorScheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LightColorScheme
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskGlanceTrackRole

/**
 * The single colour source for every Gisti home-screen (Glance) widget — Home Deck spec §5.4.
 *
 * - **Dynamic** (default on API 31+): [DynamicThemeColorProviders], i.e. the wallpaper palette.
 * - **Warm fallback** (below API 31, or the user turned "Match wallpaper" off): [warm], a static
 *   day/night palette built from the redesign-B tokens in `core/designsystem` `Color.kt`.
 *
 * Every role is taken from [LightColorScheme] / [DarkColorScheme] — no hex is typed here, so the
 * widget palette cannot drift from the app. Widgets read colours only through
 * `GlanceTheme(colors = GistiGlanceColors.select(...))` / `GlanceTheme.colors`; never pick a
 * colour per widget. `GistiGlanceColorsTest` pins the role mapping and the spec hexes.
 *
 * Role mapping that is NOT one-to-one with the app scheme (deliberate, spec §5.4):
 * - `background`, `widgetBackground`, `surface` = the **card** tone, not the app page tone. A widget
 *   is a card on the wallpaper: light `surfaceContainerLowest` (#FFFDF9), dark
 *   `surfaceContainerLow` — the same split as `AppSurface.card()` (the dark ladder runs up, so the
 *   dark card is `Low`, not `Lowest`).
 * - [track] has no Glance role; it is the **recessed** tone: light `surfaceContainer` (#EFE9DF),
 *   dark `surfaceContainerHigh` — the same split as `AppSurface.recessed()`.
 */
object GistiGlanceColors {

    // Declared before `warm`: object properties initialise top to bottom.
    private val card: ColorProvider =
        dayNight(LightColorScheme.surfaceContainerLowest, DarkColorScheme.surfaceContainerLow)

    /** Static warm palette (day = light scheme, night = dark scheme). */
    val warm: ColorProviders = colorProviders(
        primary = dayNight { primary },
        onPrimary = dayNight { onPrimary },
        primaryContainer = dayNight { primaryContainer },
        onPrimaryContainer = dayNight { onPrimaryContainer },
        secondary = dayNight { secondary },
        onSecondary = dayNight { onSecondary },
        secondaryContainer = dayNight { secondaryContainer },
        onSecondaryContainer = dayNight { onSecondaryContainer },
        tertiary = dayNight { tertiary },
        onTertiary = dayNight { onTertiary },
        tertiaryContainer = dayNight { tertiaryContainer },
        onTertiaryContainer = dayNight { onTertiaryContainer },
        error = dayNight { error },
        errorContainer = dayNight { errorContainer },
        onError = dayNight { onError },
        onErrorContainer = dayNight { onErrorContainer },
        background = card,
        onBackground = dayNight { onBackground },
        surface = card,
        onSurface = dayNight { onSurface },
        surfaceVariant = dayNight { surfaceVariant },
        onSurfaceVariant = dayNight { onSurfaceVariant },
        outline = dayNight { outline },
        inverseOnSurface = dayNight { inverseOnSurface },
        inverseSurface = dayNight { inverseSurface },
        inversePrimary = dayNight { inversePrimary },
        widgetBackground = card,
    )

    /**
     * Progress / ring track of the warm palette. Glance's [ColorProviders] has no
     * `surfaceContainer*` role, so it lives beside [warm] instead of inside it.
     */
    val track: ColorProvider =
        dayNight(LightColorScheme.surfaceContainer, DarkColorScheme.surfaceContainerHigh)

    /**
     * Picks the palette for `GlanceTheme(colors = ...)`.
     *
     * @param useDynamic the user's "Match wallpaper" choice; ignored below API 31, where the
     *   platform has no wallpaper palette and [warm] is always used.
     */
    fun select(useDynamic: Boolean): ColorProviders = select(useDynamic, Build.VERSION.SDK_INT)

    internal fun select(useDynamic: Boolean, sdkInt: Int): ColorProviders =
        if (isDynamic(useDynamic, sdkInt)) DynamicThemeColorProviders else warm

    /**
     * THE track rule ([DeskGlanceTrackRole], FEATURE_SPEC §10): every progress bar on the launcher asks
     * this, with the same inputs as [select], so a bar's track can never come from the other palette.
     */
    fun trackRole(useDynamic: Boolean): DeskGlanceTrackRole = trackRole(useDynamic, Build.VERSION.SDK_INT)

    internal fun trackRole(useDynamic: Boolean, sdkInt: Int): DeskGlanceTrackRole =
        if (isDynamic(useDynamic, sdkInt)) DeskGlanceTrackRole.DynamicSurfaceVariant else DeskGlanceTrackRole.StaticTrack

    /** The colour a [DeskGlanceTrackRole] paints: dynamic `surfaceVariant`, or the warm [track]. */
    fun trackColor(role: DeskGlanceTrackRole): ColorProvider = when (role) {
        DeskGlanceTrackRole.DynamicSurfaceVariant -> DynamicThemeColorProviders.surfaceVariant
        DeskGlanceTrackRole.StaticTrack -> track
    }

    private fun isDynamic(useDynamic: Boolean, sdkInt: Int): Boolean =
        useDynamic && sdkInt >= Build.VERSION_CODES.S

    private inline fun dayNight(role: ColorScheme.() -> Color): ColorProvider =
        dayNight(LightColorScheme.role(), DarkColorScheme.role())

    private fun dayNight(day: Color, night: Color): ColorProvider = ColorProvider(day = day, night = night)
}
