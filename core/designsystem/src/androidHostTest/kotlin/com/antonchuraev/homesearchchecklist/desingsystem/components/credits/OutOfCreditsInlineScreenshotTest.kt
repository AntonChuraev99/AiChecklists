package com.antonchuraev.homesearchchecklist.desingsystem.components.credits

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * [OutOfCreditsBannerStyle.Inline] — the Home desk no-credits row (home-desk DESIGN_SPEC §5.6).
 *
 * Each frame stacks every state on a desk tile surface: Free (balance 0), Free with a long subject,
 * Free without numbers (config not loaded), Premium (refill time, no button), Guest (sign-in).
 * Matrix: 360 / 412 dp × fontScale 1.0 / 1.5 × EN / RU.
 *
 *   ./gradlew :core:designsystem:recordRoborazziAndroidHostTest --tests "*OutOfCreditsInlineScreenshotTest*"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OutOfCreditsInlineScreenshotTest(private val frame: Frame) {

    data class Frame(val widthDp: Int, val fontScale: Float, val ru: Boolean) {
        val name = "${widthDp}_${if (ru) "ru" else "en"}_fs${(fontScale * 10).toInt()}"
        override fun toString() = name
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> = listOf(360, 412).flatMap { w ->
            listOf(1f, 1.5f).flatMap { fs -> listOf(false, true).map { ru -> arrayOf<Any>(Frame(w, fs, ru)) } }
        }
    }

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()

    @After
    fun restoreLocale() {
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun inline() {
        Locale.setDefault(if (frame.ru) Locale("ru", "RU") else Locale.ENGLISH)
        RuntimeEnvironment.setQualifiers("${if (frame.ru) "ru-rRU-" else ""}w${frame.widthDp}dp-h900dp")
        val subject = if (frame.ru) "Виджет «Спорт»" else "Gym widget"
        val longSubject = if (frame.ru) "Виджет «Покупки на неделю для всей семьи»" else "Weekly groceries for the whole family widget"
        composeTestRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, frame.fontScale)) {
                AppTheme(darkTheme = false) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(AppSurface.ground())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Tile(OutOfCreditsBannerState.Free(premiumDailyCredits = 300), OutOfCreditsBannerStyle.Inline(subject, 20, 0))
                        Tile(OutOfCreditsBannerState.Free(premiumDailyCredits = 300), OutOfCreditsBannerStyle.Inline(longSubject, 1, 0))
                        Tile(OutOfCreditsBannerState.Free(premiumDailyCredits = null), OutOfCreditsBannerStyle.Inline(subject, null, null))
                        Tile(OutOfCreditsBannerState.Premium(), OutOfCreditsBannerStyle.Inline(subject, 20, 2))
                        Tile(OutOfCreditsBannerState.Guest, OutOfCreditsBannerStyle.Inline(subject, 20, 0))
                    }
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage(
            "src/androidHostTest/roborazzi/OutOfCreditsInline_${frame.name}.png",
        )
    }
}

/** A desk tile stand-in: card surface, 1dp outlineVariant, tile padding 16 h / 4 bottom (48dp row). */
@Composable
private fun Tile(state: OutOfCreditsBannerState, style: OutOfCreditsBannerStyle.Inline) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(AppSurface.card(), AppShapes.medium)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, AppShapes.medium)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    ) {
        OutOfCreditsBanner(state = state, nudgeKey = 0, onCtaClick = {}, style = style)
    }
}
