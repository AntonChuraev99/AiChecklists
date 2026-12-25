package com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.components

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.DarkColorScheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.Error
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LightColorScheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalIsDarkTheme

/**
 * Colour roles of the call, the same in the light and the dark app theme (design refresh, board Call).
 *
 * Everything is mixed from existing tokens: the page is the Inbox blue taken towards black, every other
 * tone on it is the page taken towards the cream ink. [Marker] is the one value with no token yet.
 */
object AppCallColors {
    /** Deep blue page. */
    val Ground: Color = lerp(GistiColors.inboxSolid, Color.Black, 0.27f)

    /** Text, icons and "loud" discs on [Ground]. */
    val Ink: Color = GistiColors.onSolid

    /** Quiet text on [Ground]: status, timer, caption author. */
    val InkVariant: Color = onGround(0.78f)

    /** A quiet dock disc and the banner card. */
    val Control: Color = onGround(0.11f)

    val End: Color = Error
    val OnEnd: Color = GistiColors.onSolid
    val LiveDot: Color = Error

    /** Light spot behind the blue mascot, which would sink into [Ground] without it. */
    val Spot: Color = LightColorScheme.primaryContainer

    /** Highlighter behind the short result of an action ("New"); ink on it is [OnMarker]. */
    val Marker: Color = Color(0xFFFFE14D)
    val OnMarker: Color = LightColorScheme.onSurface

    internal fun onGround(fraction: Float): Color = lerp(Ground, Ink, fraction)
}

/** Design-system components inside the call read these roles, so buttons and menus need no overrides. */
private val CallColorScheme: ColorScheme = DarkColorScheme.copy(
    primary = AppCallColors.Ink,
    onPrimary = AppCallColors.Ground,
    primaryContainer = AppCallColors.onGround(0.16f),
    onPrimaryContainer = AppCallColors.Ink,
    background = AppCallColors.Ground,
    onBackground = AppCallColors.Ink,
    surface = AppCallColors.Ground,
    onSurface = AppCallColors.Ink,
    surfaceVariant = AppCallColors.onGround(0.16f),
    onSurfaceVariant = AppCallColors.InkVariant,
    surfaceContainerLowest = AppCallColors.Ground,
    surfaceContainerLow = AppCallColors.Control,
    surfaceContainer = AppCallColors.Control,
    surfaceContainerHigh = AppCallColors.onGround(0.14f),
    surfaceContainerHighest = AppCallColors.onGround(0.18f),
    outline = AppCallColors.onGround(0.5f),
    outlineVariant = AppCallColors.onGround(0.2f),
)

/** The always deep-blue theme of the call overlay. */
@Composable
fun VoiceCallTheme(content: @Composable () -> Unit) = CallScheme(CallColorScheme, dark = true, content)

/** A cream card on the call page: light roles in both app themes. */
@Composable
fun CallCardTheme(content: @Composable () -> Unit) = CallScheme(LightColorScheme, dark = false, content)

@Composable
private fun CallScheme(scheme: ColorScheme, dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalIsDarkTheme provides dark) {
        MaterialTheme(
            colorScheme = scheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
            content = content,
        )
    }
}
