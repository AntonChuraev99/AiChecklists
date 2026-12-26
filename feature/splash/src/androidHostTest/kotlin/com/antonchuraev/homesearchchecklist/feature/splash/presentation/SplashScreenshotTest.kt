package com.antonchuraev.homesearchchecklist.feature.splash.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** ./gradlew :feature:splash:recordRoborazziAndroidHostTest */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SplashScreenshotTest {

    @Test
    fun usualStart() = shoot("splash_360x800_light", "w360dp-h800dp-port-xhdpi") { SplashContent(slow = false) }

    @Test
    fun slowStart() = shoot("splash_slow_360x800_light_ru_fs15", "w360dp-h800dp-port-xhdpi", "ru", 1.5f) { SplashContent(slow = true) }

    @Test
    fun dark() = shoot("splash_360x800_dark", "w360dp-h800dp-port-xhdpi", dark = true) { SplashContent(slow = false) }

    @Test
    fun landscape() = shoot("splash_slow_800x360_light", "w800dp-h360dp-land-xhdpi") { SplashContent(slow = true) }

    private fun shoot(
        name: String,
        qualifiers: String,
        lang: String = "en",
        fontScale: Float = 1f,
        dark: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(lang))
        try {
            captureRoboImage("src/androidHostTest/roborazzi/$name.png") {
                AppTheme(darkTheme = dark) {
                    CompositionLocalProvider(LocalReducedMotion provides true) { content() }
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }
}
