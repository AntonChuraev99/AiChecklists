package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuSettings
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuStep
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** The project's settings sheet over its page of the Inbox, both ends; `build/project-menu-report`, not goldens. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InboxProjectMenuShotsTest(private val shot: Shot) {

    @get:Rule
    val rule = createEmptyComposeRule()
    private val defaultLocale = Locale.getDefault()

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(module {
                single<AnalyticsTracker> { InboxAiEntryAnalyticsTest.NoOpAnalytics }
                single<AppLogger> { NoOpAppLogger }
            })
        }
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        RuntimeEnvironment.setFontScale(1f)
        stopKoin()
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun shoot() {
        Locale.setDefault(Locale.forLanguageTag(shot.qualifiers.substringBefore("-")))
        RuntimeEnvironment.setQualifiers(shot.qualifiers)
        RuntimeEnvironment.setFontScale(shot.fontScale)
        val tasks = listOf("Полить грядки" to true, "Прополоть клубнику" to false, "Купить рассаду" to false)
        val state = InboxScreenState.Content(
            pages = listOf(
                InboxPage(1L, "Inbox", isInbox = true, tasks = emptyList()),
                InboxPage(
                    checklistId = 2L,
                    title = "Дача",
                    isInbox = false,
                    tasks = tasks.map { (text, done) -> InboxTask(ChecklistFillItem(text = text, checked = done)) },
                    menu = ProjectMenuSettings(separateCompleted = true, foldersEnabled = shot.folders, hasCompleted = true),
                ),
            ),
            selectedPage = 1,
            projectMenu = ProjectMenuStep.Menu(2L),
        )
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme(darkTheme = shot.dark) {
                    InboxScreen(
                        state = state,
                        contentBottomPadding = 0.dp,
                        onIntent = {},
                        snackbarHostState = remember { SnackbarHostState() },
                        createDockOpen = false,
                        onCreateDockDismiss = {},
                        anchorChecklistId = 2L,
                    )
                }
            }
        }
        rule.waitForIdle()
        capture("top")
        repeat(6) {
            rule.onAllNodes(isRoot()).onLast().performTouchInput {
                swipe(Offset(centerX, height * 0.75f), Offset(centerX, height * 0.35f), durationMillis = 100)
            }
            rule.waitForIdle()
        }
        capture("end")
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(end: String) =
        captureScreenRoboImage("build/project-menu-report/${shot.name}_$end.png", RoborazziOptions(taskType = RoborazziTaskType.Record))

    enum class Shot(val qualifiers: String, val dark: Boolean = false, val fontScale: Float = 1f, val folders: Boolean = false) {
        W360Light("en-w360dp-h800dp-port-notnight-xhdpi"),
        W360Dark("en-w360dp-h800dp-port-night-xhdpi", dark = true),
        W320Ru13("ru-w320dp-h640dp-port-notnight-xhdpi", fontScale = 1.3f, folders = true),
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun shots(): List<Array<Any>> = Shot.entries.map { arrayOf(it) }
    }
}
