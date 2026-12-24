package com.antonchuraev.homesearchchecklist.widget.desk

import androidx.glance.color.DynamicThemeColorProviders
import androidx.glance.color.ColorProviders
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskGlanceTrackRole
import com.antonchuraev.homesearchchecklist.widget.ui.GistiGlanceColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * The one track rule (FEATURE_SPEC §10, [DeskGlanceTrackRole]): dynamic colour → `surfaceVariant` of the
 * dynamic scheme; static warm fallback → `GistiGlanceColors.track`. It must agree with the palette
 * [GistiGlanceColors.select] picks for the same inputs, or a bar's track would come from the other theme.
 */
class DeskGlanceTrackRoleTest {

    @Test
    fun roleFollowsMatchWallpaperAndApiLevel() {
        assertEquals(DeskGlanceTrackRole.DynamicSurfaceVariant, GistiGlanceColors.trackRole(useDynamic = true, sdkInt = 31))
        assertEquals(DeskGlanceTrackRole.DynamicSurfaceVariant, GistiGlanceColors.trackRole(useDynamic = true, sdkInt = 36))
        assertEquals(DeskGlanceTrackRole.StaticTrack, GistiGlanceColors.trackRole(useDynamic = true, sdkInt = 30))
        assertEquals(DeskGlanceTrackRole.StaticTrack, GistiGlanceColors.trackRole(useDynamic = false, sdkInt = 31))
        assertEquals(DeskGlanceTrackRole.StaticTrack, GistiGlanceColors.trackRole(useDynamic = false, sdkInt = 24))
    }

    @Test
    fun roleAgreesWithThePaletteForEveryInput() {
        listOf(true, false).forEach { dynamic ->
            (24..37).forEach { sdk ->
                val palette: ColorProviders = GistiGlanceColors.select(dynamic, sdk)
                val role = GistiGlanceColors.trackRole(dynamic, sdk)
                val expected = if (palette === DynamicThemeColorProviders) {
                    DeskGlanceTrackRole.DynamicSurfaceVariant
                } else {
                    DeskGlanceTrackRole.StaticTrack
                }
                assertEquals(expected, role, "dynamic=$dynamic sdk=$sdk")
            }
        }
    }

    @Test
    fun roleMapsToItsColour() {
        assertSame(GistiGlanceColors.track, GistiGlanceColors.trackColor(DeskGlanceTrackRole.StaticTrack))
        assertSame(
            DynamicThemeColorProviders.surfaceVariant,
            GistiGlanceColors.trackColor(DeskGlanceTrackRole.DynamicSurfaceVariant),
        )
    }
}
