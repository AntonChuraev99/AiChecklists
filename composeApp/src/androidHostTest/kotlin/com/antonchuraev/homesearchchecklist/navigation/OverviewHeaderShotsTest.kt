package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.CreditsBadge
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.CreditsBadgeProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.PremiumEntryPoint
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.flowOf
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

/** The "Overview" header, the other user of `AppTitleHeader`, at 360 dp. Frames into `build/ux-report/overview-header`. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OverviewHeaderShotsTest(private val fontScale: Float) {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.forLanguageTag("ru-RU"))
        RuntimeEnvironment.setQualifiers("ru-w360dp-h640dp-port-notnight-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> {
                        object : AnalyticsTracker {
                            override fun setUserId(userId: String) {}
                            override fun setUserProperties(properties: Map<String, Any>) {}
                            override fun screenView(name: String) {}
                            override fun event(name: String, params: Map<String, Any>) {}
                        }
                    }
                    single<AppLogger> {
                        object : AppLogger {
                            override fun debug(tag: String, message: String) {}
                            override fun info(tag: String, message: String) {}
                            override fun warning(tag: String, message: String) {}
                            override fun error(tag: String, message: String, throwable: Throwable?) {}
                        }
                    }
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
    fun signedOut() = shot("guest", linked = false)

    @Test
    fun signedIn() = shot("account", linked = true)

    private fun shot(name: String, linked: Boolean) {
        rule.setContent {
            AppTheme(darkTheme = false) {
                OverviewScreen(
                    contentBottomPadding = 0.dp,
                    onNavigate = {},
                    onRateApp = {},
                    onLeaveFeedback = {},
                    versionName = "1.28.0",
                    isGoogleLinked = linked,
                    googleEmail = "user@example.com".takeIf { linked },
                    googleDisplayName = "Alex".takeIf { linked },
                    onSignInClick = {},
                    onSignOutClick = {},
                    creditsSource = CreditsChipSource.V2_OVERVIEW,
                )
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(
            "build/ux-report/overview-header/overview_${name}_${(fontScale * 10).toInt()}.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun scales(): List<Array<Any>> = listOf(1f, 1.3f).map { arrayOf(it) }
    }
}
