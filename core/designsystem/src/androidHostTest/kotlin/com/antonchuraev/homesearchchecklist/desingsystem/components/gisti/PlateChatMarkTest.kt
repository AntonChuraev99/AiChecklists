package com.antonchuraev.homesearchchecklist.desingsystem.components.gisti

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlateChatMarkTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(defaultLocale)

    @Test fun marks_360_ru() = shoot("ru-rRU-w360dp-h400dp", Locale("ru", "RU"))
    @Test fun marks_320_ru_font13() = shoot("ru-rRU-w320dp-h400dp", Locale("ru", "RU"), fontScale = 1.3f)
    @Test fun marks_412_hi() = shoot("hi-rIN-w412dp-h400dp", Locale("hi", "IN"))
    @Test fun marks_360_ru_dark() = shoot("ru-rRU-w360dp-h400dp", Locale("ru", "RU"), dark = true)

    /** Every control keeps the row's height, and the word is whole or absent. */
    @Test
    fun word_isWholeOrAbsent_andTheRowKeepsItsHeight() {
        var scale by mutableFloatStateOf(1f)
        Locale.setDefault(Locale.ENGLISH)
        RuntimeEnvironment.setQualifiers("w360dp-h400dp-xhdpi")
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, scale)) {
                AppTheme { PlateActionRow(onAdd = {}, onChat = {}, chatDescription = "Chat with Gisti", onCall = {}) }
            }
        }
        listOf(1f to 1, 1.15f to 1, 1.3f to 1, 1.5f to 0, 2f to 0).forEach { (font, words) ->
            rule.runOnIdle { scale = font }
            rule.waitForIdle()
            assertEquals("font $font", words, rule.onAllNodesWithText("Chat", useUnmergedTree = true).fetchSemanticsNodes().size)
            rule.onNodeWithTag("ask_pill_cloud").assertHeightIsEqualTo(PlateRowDefaults.Height).assertWidthIsEqualTo(48.dp)
        }
        rule.onNodeWithContentDescription("Chat with Gisti").assertHasClickAction()
    }

    private fun shoot(qualifiers: String, locale: Locale, fontScale: Float = 1f, dark: Boolean = false) {
        Locale.setDefault(locale)
        RuntimeEnvironment.setQualifiers("$qualifiers-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        rule.setContent {
            AppTheme(darkTheme = dark) {
                Box(Modifier.background(AppSurface.bottomChrome()).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    PlateActionRow(onAdd = {}, onChat = {}, chatDescription = "Chat with Gisti", onCall = {})
                }
            }
        }
        rule.onRoot().captureRoboImage()
    }
}
