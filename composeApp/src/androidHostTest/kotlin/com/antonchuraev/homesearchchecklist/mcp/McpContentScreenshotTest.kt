package com.antonchuraev.homesearchchecklist.mcp

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.test.assertEquals

/**
 * "Claude and other apps" ([McpScreen]): how it looks, and that the address gets into the clipboard from
 * both places that offer it.
 *
 *   ./gradlew :composeApp:recordRoborazziAndroidHostTest --tests "*McpContentScreenshotTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class McpContentScreenshotTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale = Locale.getDefault()

    @Before
    fun setUp() {
        stopKoin()
        startKoin { modules(module { single<AppLogger> { NoopLogger } }) }
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        RuntimeEnvironment.setFontScale(1f)
        stopKoin()
    }

    @Test fun mcpContent_411_light() = shoot("mcp_content_411_light")
    @Test fun mcpContent_360_ru_light() = shoot("mcp_content_360_ru_light", "ru-rRU-w360dp-h780dp-xhdpi")
    @Test fun mcpContent_360_dark() = shoot("mcp_content_360_dark", "w360dp-h780dp-xhdpi", dark = true)
    @Test fun mcpContent_412_hi_light() = shoot("mcp_content_412_hi_light", "hi-rIN-w412dp-h915dp-xhdpi")
    @Test fun mcpContent_320_ru_fs13() = shoot("mcp_content_320_ru_fs1.3", "ru-rRU-w320dp-h1000dp-xhdpi", 1.3f)
    @Test fun mcpContent_320_fs20() = shoot("mcp_content_320_fs2.0", "w320dp-h1400dp-xhdpi", 2f)
    @Test fun mcpContent_720_light() = shoot("mcp_content_720_light", "w720dp-h900dp-mdpi")

    @Test fun theAddressCopiesItself() = copies("mcp_address")
    @Test fun theButtonCopiesTheAddress() = copies("mcp_copy_address")

    private fun copies(tag: String) {
        show()
        composeTestRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeTestRule.waitForIdle()
        val clipboard = composeTestRule.activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        // The line break is for the eye only.
        assertEquals(McpConfig.MCP_ENDPOINT_URL, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        composeTestRule.onNodeWithText("Copied").assertIsDisplayed()
    }

    private fun shoot(name: String, qualifiers: String? = null, fontScale: Float = 1f, dark: Boolean = false) {
        if (qualifiers != null) RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        // Compose Resources read the JVM locale, not the qualifier.
        Locale.setDefault(Locale(qualifiers?.substringBefore('-')?.takeIf { it.length == 2 } ?: "en"))
        show(dark)
        composeTestRule.onRoot().captureRoboImage("src/androidHostTest/roborazzi/mcp/$name.png")
    }

    private fun show(dark: Boolean = false) {
        composeTestRule.setContent { AppTheme(darkTheme = dark) { McpScreen(onBack = {}) } }
        composeTestRule.waitForIdle()
    }

    private object NoopLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }
}
