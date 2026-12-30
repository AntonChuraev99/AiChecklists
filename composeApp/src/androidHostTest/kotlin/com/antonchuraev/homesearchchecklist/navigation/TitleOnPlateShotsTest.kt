package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.AnalyzeScreenContent
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.AnalyzeScreenState
import com.antonchuraev.homesearchchecklist.mcp.McpScreen
import com.antonchuraev.homesearchchecklist.telegram.TelegramScreenLayout
import com.antonchuraev.homesearchchecklist.telegram.TelegramScreenState
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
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

/**
 * The bar title of the pages that stand in the plate column starts on the same line as their cards.
 * Not goldens: forced Record into `build/ux-report/`.
 *   ./gradlew :composeApp:testAndroidHostTest --tests "*TitleOnPlateShotsTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TitleOnPlateShotsTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        stopKoin()
        startKoin { modules(module { single<AppLogger> { NoopLogger } }) }
        Locale.setDefault(Locale("ru"))
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        stopKoin()
    }

    @Test fun telegram360() = shoot("telegram", 360) { Telegram() }

    @Test fun telegram720() = shoot("telegram", 720) { Telegram() }

    @Test fun telegram1280() = shoot("telegram", 1280) { Telegram() }

    @Test fun mcp360() = shoot("mcp", 360) { McpScreen(onBack = {}) }

    @Test fun mcp720() = shoot("mcp", 720) { McpScreen(onBack = {}) }

    @Test fun mcp1280() = shoot("mcp", 1280) { McpScreen(onBack = {}) }

    @Test fun analyze360() = shoot("analyze", 360) { Analyze() }

    @Test fun analyze720() = shoot("analyze", 720) { Analyze() }

    @Test fun analyze1280() = shoot("analyze", 1280) { Analyze() }

    @Composable
    private fun Telegram() = TelegramScreenLayout(
        state = TelegramScreenState.NotLinked(),
        snackbarHostState = remember { SnackbarHostState() },
        onBack = {},
        onAction = {},
        showDisconnectDialog = false,
        onDisconnectDialogChange = {},
    )

    @Composable
    private fun Analyze() = AnalyzeScreenContent(screenState = AnalyzeScreenState(aiCredits = 60, aiActionCost = 20), onIntent = {})

    private fun shoot(screen: String, width: Int, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("ru-rRU-w${width}dp-h800dp-mdpi")
        rule.setContent { AppTheme(darkTheme = false) { content() } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(
            filePath = "build/ux-report/title_plate_${screen}_$width.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    private object NoopLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }
}
