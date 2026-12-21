package com.antonchuraev.homesearchchecklist.navigation

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.material3.DrawerState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavRoute
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.rememberAppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * Screen state across a rotation that also changes the window size class.
 *
 * A phone is Compact in portrait and Expanded in landscape, so the recreated Activity mounts the
 * NavDisplay from ANOTHER branch of the shell. Saved state is keyed by position in the composition:
 * the Analyze entry's "picker already opened" latch was saved under the portrait position, not found
 * under the landscape one, and the system picker opened again (Android 16 emulator, 2026-12-21).
 *
 * Real shells, real NavDisplay, the scene strategy and the wrapper App.kt uses. The Analyze entry
 * carries a copy of `EntryMaterialPickerOneShot`'s latch, which is internal to feature/analyze.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class ShellHostedNavStateTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private var pickerLaunches = 0
    private var sizeClass: AppWindowSizeClass? = null

    // The classic shell's drawer content injects a logger.
    @Before
    fun startKoinWithLogger() {
        stopKoin()
        startKoin { modules(module { single<AppLogger> { NoopAppLogger } }) }
    }

    @After
    fun stopKoinAfterTest() {
        stopKoin()
    }

    @Test
    fun v2Shell_rotatingToAnotherSizeClass_doesNotReopenThePicker() =
        assertPickerOpensOnceAcrossRotation { V2Shell(it) }

    @Test
    fun classicShell_rotatingToAnotherSizeClass_doesNotReopenThePicker() =
        assertPickerOpensOnceAcrossRotation { ClassicShell(it) }

    /** The control: with the size class unchanged the state always survived. */
    @Test
    fun v2Shell_recreatingAtTheSameSize_doesNotReopenThePicker() =
        assertPickerOpensOnceAcrossRotation(rotatedWidthDp = PORTRAIT_WIDTH_DP) { V2Shell(it) }

    /** A window resized in place (web, foldable, split screen) moves the screens, never remounts them. */
    @Test
    fun v2Shell_resizingInPlace_keepsTheScreenMounted() {
        var widthDp by mutableIntStateOf(PORTRAIT_WIDTH_DP)
        composeTestRule.setContent { Window(widthDp) { V2Shell(rememberShellHostedNav { AnalyzeNav() }) } }
        composeTestRule.waitForIdle()

        for (width in listOf(MEDIUM_WIDTH_DP, LANDSCAPE_WIDTH_DP, PORTRAIT_WIDTH_DP)) {
            composeTestRule.runOnIdle { widthDp = width }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText(ANALYZE_MARKER).assertIsDisplayed()
            assertEquals(1, pickerLaunches, "resized to ${width}dp")
        }
    }

    /** Two panes at once and a tab switch, both inside the movable node, after the shell changes branch. */
    @Test
    @Config(qualifiers = "w891dp-h411dp-land-420dpi")
    fun v2Shell_twoPaneAndTabSwitch_workAfterTheShellSwapsItsLayout() {
        backStack.clear()
        backStack.addAll(listOf(AppNavRoute.Main, AppNavRoute.ChecklistDetail(checklistId = 1L)))
        var widthDp by mutableIntStateOf(LANDSCAPE_WIDTH_DP)
        composeTestRule.setContent { Window(widthDp) { V2Shell(rememberShellHostedNav { AnalyzeNav() }) } }

        for (width in listOf(LANDSCAPE_WIDTH_DP, MEDIUM_WIDTH_DP, LANDSCAPE_WIDTH_DP)) {
            composeTestRule.runOnIdle { widthDp = width }
            composeTestRule.onNodeWithText("main").assertIsDisplayed()
            composeTestRule.onNodeWithText("detail 1").assertIsDisplayed()
        }

        composeTestRule.runOnIdle {
            backStack.removeAt(1)
            backStack[0] = AppNavRoute.Inbox
        }
        composeTestRule.onNodeWithText("inbox").assertIsDisplayed()
        composeTestRule.onNodeWithText("main").assertDoesNotExist()
    }

    /** The wrapper outlives recompositions, so it must call the newest content, not the first one. */
    @Test
    fun hostedNav_rendersTheLatestContent() {
        var label by mutableStateOf("first")
        composeTestRule.setContent {
            val captured = label
            rememberShellHostedNav { Text(captured) }(null)
        }
        composeTestRule.onNodeWithText("first").assertIsDisplayed()

        composeTestRule.runOnIdle { label = "second" }
        composeTestRule.onNodeWithText("second").assertIsDisplayed()
    }

    private fun assertPickerOpensOnceAcrossRotation(
        rotatedWidthDp: Int = LANDSCAPE_WIDTH_DP,
        shell: @Composable (@Composable (DrawerState?) -> Unit) -> Unit,
    ) {
        // Plain, not snapshot state: the new width must first be seen by the RECREATED composition. A
        // snapshot write would resize the old one in place before its state is saved.
        val widthDp = intArrayOf(PORTRAIT_WIDTH_DP)
        val restorationTester = StateRestorationTester(composeTestRule)
        restorationTester.setContent {
            Window(widthDp[0]) { shell(rememberShellHostedNav { AnalyzeNav() }) }
        }
        composeTestRule.waitForIdle()
        assertEquals(AppWindowSizeClass.Compact, sizeClass)
        assertEquals(1, pickerLaunches, "opens once on entry")

        widthDp[0] = rotatedWidthDp
        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        val expectedClass =
            if (rotatedWidthDp == PORTRAIT_WIDTH_DP) AppWindowSizeClass.Compact else AppWindowSizeClass.Expanded
        assertEquals(expectedClass, sizeClass, "the recreated composition must see the rotated window")
        composeTestRule.onNodeWithText(ANALYZE_MARKER).assertIsDisplayed()
        assertEquals(1, pickerLaunches, "the rotation must not open the system picker again")
    }

    @Composable
    private fun Window(widthDp: Int, content: @Composable () -> Unit) {
        val configuration = Configuration(LocalConfiguration.current).apply { screenWidthDp = widthDp }
        CompositionLocalProvider(LocalConfiguration provides configuration) {
            sizeClass = rememberAppWindowSizeClass()
            AppTheme { content() }
        }
    }

    @Composable
    private fun V2Shell(hostedNav: @Composable (DrawerState?) -> Unit) {
        V2NavigationShell(
            selectedTab = V2Destination.Inbox,
            onNavigate = {},
            onOpenChat = {},
            onOpenSettings = {},
            onOpenUpdates = {},
            barVisible = false,
            content = hostedNav,
        )
    }

    @Composable
    private fun ClassicShell(hostedNav: @Composable (DrawerState?) -> Unit) {
        AdaptiveNavigationShell(
            selectedDestination = DrawerDestination.Main,
            onNavigate = {},
            onRateApp = {},
            onLeaveFeedback = {},
            versionName = "test",
            content = hostedNav,
        )
    }

    // The navigator is a singleton: its stack outlives the Activity, so it lives outside composition.
    private val backStack = mutableStateListOf<NavKey>(
        AppNavRoute.Inbox,
        AppNavRoute.Analyze(initialInputKind = AnalyzeInputKind.PHOTO),
    )

    @Composable
    private fun AnalyzeNav() {
        val sceneStrategy = rememberListDetailSceneStrategy<NavKey>()
        NavDisplay(
            backStack = backStack,
            onBack = {},
            sceneStrategies = remember(sceneStrategy) { listOf(sceneStrategy) },
            entryProvider = entryProvider {
                entry<AppNavRoute.Inbox> { Text("inbox") }
                entry<AppNavRoute.Main>(metadata = ListDetailSceneStrategy.listPane()) { Text("main") }
                entry<AppNavRoute.ChecklistDetail>(metadata = ListDetailSceneStrategy.detailPane()) { route ->
                    Text("detail ${route.checklistId}")
                }
                entry<AppNavRoute.Analyze> {
                    var pending by rememberSaveable { mutableStateOf(true) }
                    LaunchedEffect(Unit) {
                        if (pending) {
                            pending = false
                            pickerLaunches++
                        }
                    }
                    Text(ANALYZE_MARKER)
                }
            },
        )
    }

    private object NoopAppLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }

    private companion object {
        const val ANALYZE_MARKER = "analyze screen"
        const val PORTRAIT_WIDTH_DP = 411
        const val MEDIUM_WIDTH_DP = 700
        const val LANDSCAPE_WIDTH_DP = 891
    }
}
