package com.antonchuraev.homesearchchecklist.widget.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProviders
import androidx.glance.color.DayNightColorProvider
import androidx.glance.color.DynamicThemeColorProviders
import androidx.glance.unit.ColorProvider
import com.antonchuraev.homesearchchecklist.desingsystem.theme.DarkColorScheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LightColorScheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

/**
 * Pins the Glance widget palette (Home Deck spec §5.4) to `core/designsystem` `Color.kt`.
 *
 * Three ways this silently regresses, one test each:
 * 1. a role is remapped (or a new hand-picked colour appears) — [everyRoleMirrorsColorKt];
 * 2. Color.kt drifts from the hexes the spec signed off — [specHexesHold];
 * 3. a Glance bump adds a role we never set, so it falls back to Glance's default theme —
 *    [mappingCoversEveryGlanceRole].
 */
class GistiGlanceColorsTest {

    private class Role(
        val name: String,
        val glance: ColorProviders.() -> ColorProvider,
        val light: ColorScheme.() -> Color,
        val dark: ColorScheme.() -> Color = light,
    )

    // Card tone: AppSurface.card() — light Lowest, dark Low (the dark ladder runs up).
    private val card: ColorScheme.() -> Color = { surfaceContainerLowest }
    private val cardDark: ColorScheme.() -> Color = { surfaceContainerLow }

    private val roles = listOf(
        Role("primary", { primary }, { primary }),
        Role("onPrimary", { onPrimary }, { onPrimary }),
        Role("primaryContainer", { primaryContainer }, { primaryContainer }),
        Role("onPrimaryContainer", { onPrimaryContainer }, { onPrimaryContainer }),
        Role("secondary", { secondary }, { secondary }),
        Role("onSecondary", { onSecondary }, { onSecondary }),
        Role("secondaryContainer", { secondaryContainer }, { secondaryContainer }),
        Role("onSecondaryContainer", { onSecondaryContainer }, { onSecondaryContainer }),
        Role("tertiary", { tertiary }, { tertiary }),
        Role("onTertiary", { onTertiary }, { onTertiary }),
        Role("tertiaryContainer", { tertiaryContainer }, { tertiaryContainer }),
        Role("onTertiaryContainer", { onTertiaryContainer }, { onTertiaryContainer }),
        Role("error", { error }, { error }),
        Role("errorContainer", { errorContainer }, { errorContainer }),
        Role("onError", { onError }, { onError }),
        Role("onErrorContainer", { onErrorContainer }, { onErrorContainer }),
        Role("background", { background }, card, cardDark),
        Role("onBackground", { onBackground }, { onBackground }),
        Role("surface", { surface }, card, cardDark),
        Role("onSurface", { onSurface }, { onSurface }),
        Role("surfaceVariant", { surfaceVariant }, { surfaceVariant }),
        Role("onSurfaceVariant", { onSurfaceVariant }, { onSurfaceVariant }),
        Role("outline", { outline }, { outline }),
        Role("inverseOnSurface", { inverseOnSurface }, { inverseOnSurface }),
        Role("inverseSurface", { inverseSurface }, { inverseSurface }),
        Role("inversePrimary", { inversePrimary }, { inversePrimary }),
        Role("widgetBackground", { widgetBackground }, card, cardDark),
    )

    private fun ColorProvider.dayNight(name: String): DayNightColorProvider =
        assertIs<DayNightColorProvider>(this, "$name must be a static day/night provider")

    @Test
    fun everyRoleMirrorsColorKt() {
        roles.forEach { role ->
            val provider = GistiGlanceColors.warm.(role.glance)().dayNight(role.name)
            assertEquals(LightColorScheme.(role.light)(), provider.day, "${role.name} day")
            assertEquals(DarkColorScheme.(role.dark)(), provider.night, "${role.name} night")
        }
        val track = GistiGlanceColors.track.dayNight("track")
        // Track tone: AppSurface.recessed() — light Container, dark High.
        assertEquals(LightColorScheme.surfaceContainer, track.day, "track day")
        assertEquals(DarkColorScheme.surfaceContainerHigh, track.night, "track night")
    }

    @Test
    fun specHexesHold() {
        val warm = GistiGlanceColors.warm
        assertEquals(Color(0xFFFFFDF9), warm.background.dayNight("background").day, "background")
        assertEquals(Color(0xFFFFFDF9), warm.widgetBackground.dayNight("widgetBackground").day, "widgetBackground")
        assertEquals(Color(0xFF24211C), warm.onBackground.dayNight("onBackground").day, "onBackground")
        assertEquals(Color(0xFF5B554C), warm.onSurfaceVariant.dayNight("onSurfaceVariant").day, "secondary text")
        assertEquals(Color(0xFF1565C0), warm.primary.dayNight("primary").day, "primary")
        assertEquals(Color(0xFFE3F2FD), warm.primaryContainer.dayNight("primaryContainer").day, "primaryContainer")
        assertEquals(Color(0xFF7A7266), warm.outline.dayNight("outline").day, "outline")
        assertEquals(Color(0xFFEFE9DF), GistiGlanceColors.track.dayNight("track").day, "track")
    }

    @Test
    fun mappingCoversEveryGlanceRole() {
        val glanceRoles = ColorProviders::class.java.methods
            .filter { it.parameterCount == 0 && it.returnType == ColorProvider::class.java }
            .map { it.name.removePrefix("get").replaceFirstChar(Char::lowercaseChar) }
            .toSet()
        assertEquals(glanceRoles, roles.map { it.name }.toSet(), "Glance roles vs mapped roles")
    }

    @Test
    fun selectFallsBackToWarmBelowApi31OrWhenDynamicIsOff() {
        assertSame(GistiGlanceColors.warm, GistiGlanceColors.select(useDynamic = true, sdkInt = 30))
        assertSame(GistiGlanceColors.warm, GistiGlanceColors.select(useDynamic = false, sdkInt = 31))
        assertSame(GistiGlanceColors.warm, GistiGlanceColors.select(useDynamic = false, sdkInt = 36))
        assertSame<ColorProviders>(
            DynamicThemeColorProviders,
            GistiGlanceColors.select(useDynamic = true, sdkInt = 31),
        )
    }
}
