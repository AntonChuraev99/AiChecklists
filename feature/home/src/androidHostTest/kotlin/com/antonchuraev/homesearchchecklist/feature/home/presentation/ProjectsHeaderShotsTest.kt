package com.antonchuraev.homesearchchecklist.feature.home.presentation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectsScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectsScreenState
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.CreditsBadge
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.CreditsBadgeProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.PremiumEntryPoint
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertTrue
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

/**
 * The "Projects" header at 360 dp: in one line while it fits, and with the actions at the END of a line of
 * their own when it does not. Frames into `build/projects-header-shots`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProjectsHeaderShotsTest(private val frame: Frame) {

    enum class Frame(val fontScale: Float, val wraps: Boolean) { F10(1f, false), F13(1.3f, true), F20(2f, true) }

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.forLanguageTag("ru-RU"))
        RuntimeEnvironment.setQualifiers("ru-w360dp-h640dp-port-notnight-xhdpi")
        RuntimeEnvironment.setFontScale(frame.fontScale)
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { InboxAiEntryAnalyticsTest.NoOpAnalytics }
                    single<AppLogger> { NoOpAppLogger }
                    single<PremiumEntryPoint> { PremiumEntryPoint { _, _ -> } }
                    single<CreditsBadgeProvider> {
                        object : CreditsBadgeProvider {
                            override fun badge() = flowOf(currentBadge())
                            override fun currentBadge() = CreditsBadge(credits = 100, isPremium = false)
                        }
                    }
                },
            )
        }
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        RuntimeEnvironment.setFontScale(1f)
        stopKoin()
    }

    @Test
    fun actionsStandAtTheEnd() {
        rule.setContent {
            AppTheme(darkTheme = false) {
                ProjectsScreen(
                    state = ProjectsScreenState.Content(
                        listOf(ProjectRow(1L, "Ремонт", 3, 5, 0, isComplete = false, isEmpty = false)),
                    ),
                    onIntent = {},
                    creditsSource = CreditsChipSource.V2_PROJECTS,
                )
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(
            "build/projects-header-shots/projects_${frame.name.lowercase()}.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )

        val title = rule.onNodeWithText("Проекты").getUnclippedBoundsInRoot()
        val button = rule.onNodeWithTag("projects_new").getUnclippedBoundsInRoot()
        assertTrue("the button ends at the right edge, not at ${button.right}", button.right in 348.dp..360.dp)
        assertTrue("wraps=${frame.wraps}: title $title, button $button", (button.top >= title.bottom) == frame.wraps)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> = Frame.entries.map { arrayOf(it) }
    }
}
