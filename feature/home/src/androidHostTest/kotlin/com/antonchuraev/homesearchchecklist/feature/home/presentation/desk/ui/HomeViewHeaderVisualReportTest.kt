package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomePane
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeSharedHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.CreditsBadge
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.CreditsBadgeProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.PremiumEntryPoint
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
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
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The Home tab's one header in its two views, stacked — over the list (with its count line) and over the
 * widgets — at the owner's device (375dp, 460dpi) and fontScale
 * 1.0 / 1.3, with a balance and at 0 credits ("Get More Credits", the widest chip).
 *
 * Since 2026-12-23 the switch sits on the title row, the credits chip on the row above.
 *
 * Not a golden test: forced Record into `build/ux-report/` (same contract as
 * `V2CreditsChipVisualReportTest`).
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*HomeViewHeaderVisualReportTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w375dp-h843dp-normal-long-notround-any-460dpi-keyshidden-nonav")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeViewHeaderVisualReportTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()
    private var badge = CreditsBadge(credits = 85, isPremium = false)

    @Before
    fun startKoinWithStubs() {
        Locale.setDefault(Locale.forLanguageTag("en-US"))
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { NoopAnalyticsTracker }
                    single<AppLogger> { NoopAppLogger }
                    single<PremiumEntryPoint> { PremiumEntryPoint { _, _ -> } }
                    single<CreditsBadgeProvider> { StubBadgeProvider { badge } }
                },
            )
        }
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        stopKoin()
    }

    @Test
    fun headers_credits_fs10() = shoot("credits_fs10", fontScale = 1.0f)

    @Test
    fun headers_credits_fs13() = shoot("credits_fs13", fontScale = 1.3f)

    @Test
    fun headers_zeroCredits_fs10() {
        badge = CreditsBadge(credits = 0, isPremium = false)
        shoot("zero_fs10", fontScale = 1.0f)
    }

    @Test
    fun headers_zeroCredits_fs13() {
        badge = CreditsBadge(credits = 0, isPremium = false)
        shoot("zero_fs13", fontScale = 1.3f)
    }

    @Test
    fun headers_credits_fs13_dark() = shoot("credits_fs13_dark", fontScale = 1.3f, dark = true)

    private fun shoot(name: String, fontScale: Float, dark: Boolean = false) {
        composeTestRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                AppTheme(darkTheme = dark) {
                    Column(Modifier.testTag(SHOT_TAG).fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                        val host = remember { HomeHeaderHost() }
                        Box(Modifier.fillMaxWidth().height(140.dp)) {
                            InboxUnderTest(host)
                            HomeSharedHeader(
                                host = host,
                                selected = HomeView.Inbox,
                                motion = remember { HomeViewMotion(HomePane(desk = false, transient = false, resolved = true)) },
                                onSelect = {},
                            )
                        }
                        HomeSharedHeader(
                            host = remember { HomeHeaderHost() },
                            selected = HomeView.Desk,
                            motion = remember { HomeViewMotion(HomePane(desk = true, transient = false, resolved = true)) },
                            onSelect = {},
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(SHOT_TAG).captureRoboImage(
            filePath = "build/ux-report/home_view_header_$name.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Composable
    private fun InboxUnderTest(host: HomeHeaderHost) {
        InboxScreen(
            state = InboxScreenState.Content(
                pages = listOf(
                    InboxPage(
                        checklistId = 1L,
                        title = "Inbox",
                        isInbox = true,
                        tasks = listOf(InboxTask(item = ChecklistFillItem(text = "Buy bread", checked = false))),
                    ),
                ),
            ),
            contentBottomPadding = 0.dp,
            onIntent = {},
            snackbarHostState = SnackbarHostState(),
            swallowRootBack = false,
            createDockOpen = false,
            onCreateDockDismiss = {},
            creditsSource = CreditsChipSource.V2_INBOX,
            sharedHeader = host,
        )
    }

    private class StubBadgeProvider(private val current: () -> CreditsBadge) : CreditsBadgeProvider {
        override fun badge(): Flow<CreditsBadge> = flowOf(current())
        override fun currentBadge(): CreditsBadge = current()
    }

    private object NoopAppLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }

    private object NoopAnalyticsTracker : AnalyticsTracker {
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {}
    }

    private companion object {
        const val SHOT_TAG = "home_view_header_shot"
    }
}
