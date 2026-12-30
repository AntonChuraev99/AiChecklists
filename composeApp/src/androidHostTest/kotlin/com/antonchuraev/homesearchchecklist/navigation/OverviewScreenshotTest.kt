package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppLanguage
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppThemeMode
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.CreditsBadge
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.CreditsBadgeProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.PremiumEntryPoint
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsToolbarAction
import com.antonchuraev.homesearchchecklist.settings.ui.SettingsScreenContent
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetData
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Report shots of the Overview tab in the real v2 shell, of its sheets and of Settings: pictures to look
 * at in `build/overview-shots/`, not goldens.
 *
 * Run: ./gradlew :composeApp:testAndroidHostTest --tests "*OverviewScreenshotTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OverviewScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()
    private var credits = CreditsBadge(credits = 80, isPremium = false)

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { NoopAnalytics }
                    single<AppLogger> { StrictLogger }
                    single<PremiumEntryPoint> { PremiumEntryPoint { _, _ -> } }
                    single<CreditsBadgeProvider> {
                        object : CreditsBadgeProvider {
                            override fun badge(): Flow<CreditsBadge> = flowOf(credits)
                            override fun currentBadge(): CreditsBadge = credits
                        }
                    }
                },
            )
        }
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        stopKoin()
    }

    @Test fun free_360_light() = overview("free_360_light", Phone360, Free)
    @Test fun free_360_dark() = overview("free_360_dark", Phone360, Free, dark = true)
    @Test fun free_320_ru13() = overview("free_320_ru13", Phone320, Free, fontScale = 1.3f, locale = RU)
    @Test fun free_412_hi() = overview("free_412_hi", Phone412, Free, locale = HI)
    @Test fun free_360_ru() = overview("free_360_ru", Phone360, Free, locale = RU)
    @Test fun free_320_ru13_end() = overview("free_320_ru13_end", Phone320, Free, fontScale = 1.3f, locale = RU, scrollTo = "Помощь и отзывы")
    @Test fun free_320_20() = overview("free_320_20", Phone320, Free, fontScale = 2f)
    @Test fun free_320_20_end() = overview("free_320_20_end", Phone320, Free, fontScale = 2f, scrollTo = "Help and feedback")
    @Test fun failed_360_ru() = overview("failed_360_ru", Phone360, Free.copy(sync = OverviewSync.Failed), locale = RU)
    @Test fun failed_320_20() = overview("failed_320_20", Phone320, Free.copy(sync = OverviewSync.Failed), fontScale = 2f)
    @Test fun retrying_360_light() = overview("retrying_360_light", Phone360, Free.copy(sync = OverviewSync.Syncing), retrying = true)
    @Test fun guest_360_light() = overview("guest_360_light", Phone360, Guest)
    @Test fun guest_360_dark() = overview("guest_360_dark", Phone360, Guest, dark = true)
    @Test fun guest_320_ru13() = overview("guest_320_ru13", Phone320, Guest, fontScale = 1.3f, locale = RU)
    @Test fun guest_412_hi() = overview("guest_412_hi", Phone412, Guest, locale = HI)
    @Test fun premium_360_light() {
        credits = CreditsBadge(credits = 300, isPremium = true)
        overview("premium_360_light", Phone360, Free.copy(plan = OverviewPlan.Premium))
    }
    @Test fun guest_320_20() = overview("guest_320_20", Phone320, Guest, fontScale = 2f)
    @Test fun wide_720_light() = overview("wide_720_light", "w720dp-h1000dp-xhdpi", Free)

    @Test fun account_360_light() = sheet("account_360_light", Phone360) { AccountSheetContent(Free.account!!, OverviewSync.Synced) {} }
    @Test fun account_360_dark() = sheet("account_360_dark", Phone360, dark = true) { AccountSheetContent(Free.account!!, OverviewSync.Failed) {} }
    @Test fun account_320_ru20() = sheet("account_320_ru20", Phone320, fontScale = 2f, locale = RU) { AccountSheetContent(Free.account!!, OverviewSync.Synced) {} }
    @Test fun apps_360_light() = sheet("apps_360_light", Phone360) { AppsSheetContent {} }
    @Test fun apps_320_ru13() = sheet("apps_320_ru13", Phone320, fontScale = 1.3f, locale = RU) { AppsSheetContent {} }
    @Test fun help_360_light() = sheet("help_360_light", Phone360) { HelpSheetContent("1.28.0") {} }
    @Test fun help_360_dark() = sheet("help_360_dark", Phone360, dark = true) { HelpSheetContent("1.28.0") {} }
    @Test fun help_320_ru13() = sheet("help_320_ru13", Phone320, fontScale = 1.3f, locale = RU) { HelpSheetContent("1.28.0") {} }
    @Test fun help_412_hi() = sheet("help_412_hi", Phone412, locale = HI) { HelpSheetContent("1.28.0") {} }

    @Test fun wide_1280_light() = overview("wide_1280_light", "w1280dp-h900dp-mdpi", Free)

    @Test fun morning_360_light() = morning("morning_360_light", Phone360, on = 480)
    @Test fun morning_360_dark() = morning("morning_360_dark", Phone360, on = 480, dark = true)
    @Test fun morning_320_ru13() = morning("morning_320_ru13", Phone320, on = 480, fontScale = 1.3f, locale = RU)
    @Test fun morning_412_hi() = morning("morning_412_hi", Phone412, on = 480, locale = HI)
    @Test fun morning_360_off() = morning("morning_360_off", Phone360, on = null)
    @Test fun morning_360_denied() = morning("morning_360_denied", Phone360, on = null, problem = MorningProblem.NotificationsOff)
    @Test fun morning_360_other() = morning("morning_360_other", Phone360, on = 6 * 60 + 45)

    @Test fun widget_360_light() = widget("widget_360_light", Phone360)
    @Test fun widget_360_dark() = widget("widget_360_dark", Phone360, dark = true)
    @Test fun widget_320_ru13() = widget("widget_320_ru13", Phone320, fontScale = 1.3f, locale = RU)
    @Test fun widget_412_hi() = widget("widget_412_hi", Phone412, locale = HI)
    @Test fun widget_360_byHand() = widget("widget_360_byHand", Phone360, byHand = true)

    // What the onboarding shows of it: one thing on the widget, no blank under it.
    @Test fun widget_one_timed_ru() = widget("widget_one_timed_ru", Phone360, locale = RU, tasks = tasks().take(1))
    @Test fun widget_one_undated_ru() = widget("widget_one_undated_ru", Phone360, locale = RU, tasks = listOf(undated()))
    @Test fun widget_one_undated_ru13() = widget("widget_one_undated_ru13", Phone320, fontScale = 1.3f, locale = RU, tasks = listOf(undated()))
    @Test fun widget_two_360() = widget("widget_two_360", Phone360, tasks = tasks().take(2))
    @Test fun widget_none_360() = widget("widget_none_360", Phone360, tasks = emptyList())

    @Test fun settings_360_light() = settings("settings_360_light", Phone360)
    @Test fun settings_360_dark() = settings("settings_360_dark", Phone360, dark = true)
    @Test fun settings_320_ru13() = settings("settings_320_ru13", Phone320, fontScale = 1.3f, locale = RU)
    @Test fun settings_360_ru_end() = settings("settings_360_ru_end", Phone360, locale = RU, scrollTo = "Голос Gisti")
    @Test fun settings_320_20() = settings("settings_320_20", Phone320, fontScale = 2f)
    @Test fun settings_720_light() = settings("settings_720_light", "w720dp-h1000dp-xhdpi")
    @Test fun settings_412_hi() = settings("settings_412_hi", Phone412, locale = HI)

    // ── Harness ──────────────────────────────────────────────────────────────

    private fun overview(name: String, qualifiers: String, state: OverviewState, dark: Boolean = false, fontScale: Float = 1f, locale: Locale = Locale.ENGLISH, scrollTo: String? = null, retrying: Boolean = false) =
        shoot(name, qualifiers, dark, fontScale, locale, scrollTo) {
            V2NavigationShell(
                selectedTab = V2Destination.Overview,
                onNavigate = {},
                onOpenChat = {},
                onOpenSettings = {},
                onOpenUpdates = {},
                captureOpen = false,
                onOpenChatVoice = {},
            ) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    OverviewContent(
                        state = state,
                        bottomPadding = if ("w1280" in qualifiers) 0.dp else V2ShellMetrics.FabBandPadding,
                        onAction = {},
                        retryingSync = retrying,
                        headerActions = { CreditsToolbarAction(source = CreditsChipSource.V2_OVERVIEW, quiet = true) },
                    )
                }
            }
        }

    private fun sheet(name: String, qualifiers: String, dark: Boolean = false, fontScale: Float = 1f, locale: Locale = Locale.ENGLISH, content: @Composable () -> Unit) =
        shoot(name, qualifiers, dark, fontScale, locale) { AsSheet(content) }

    private fun morning(name: String, qualifiers: String, on: Int?, dark: Boolean = false, fontScale: Float = 1f, locale: Locale = Locale.ENGLISH, problem: MorningProblem? = null) =
        shoot(name, qualifiers, dark, fontScale, locale) {
            AsSheet { MorningSummaryContent(OverviewMorning(on, on ?: 480), problem, onSwitch = {}, onTime = {}, onAllowNotifications = {}) }
        }

    private fun widget(name: String, qualifiers: String, dark: Boolean = false, fontScale: Float = 1f, locale: Locale = Locale.ENGLISH, byHand: Boolean = false, tasks: List<DeskTask> = tasks()) =
        shoot(name, qualifiers, dark, fontScale, locale) {
            AsSheet {
                AddWidgetContent(
                    byHand = byHand,
                    asking = false,
                    onAdd = {},
                    onDone = {},
                    preview = { TodayWidgetView(flowOf(DeskWidgetData.Tasks(tasks)), flowOf(locale.asAppLanguage()), StrictLogger, it, clock = { NOON }) },
                )
            }
        }

    private fun settings(name: String, qualifiers: String, dark: Boolean = false, fontScale: Float = 1f, locale: Locale = Locale.ENGLISH, scrollTo: String? = null) =
        shoot(name, qualifiers, dark, fontScale, locale, scrollTo) {
            SettingsScreenContent(
                selectedTheme = AppThemeMode.Light,
                onThemeChange = {},
                dynamicColorEnabled = true,
                dynamicColorSupported = true,
                onDynamicColorChange = {},
                selectedLanguage = AppLanguage.System,
                onLanguageChange = {},
                onBackClick = {},
                voiceSlower = false,
            )
        }

    /** A sheet is a window of its own, which a root capture does not see: the same surface, in place. */
    @Composable
    private fun AsSheet(content: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim), contentAlignment = Alignment.BottomCenter) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.extraLarge) {
                Box(Modifier.padding(top = 36.dp)) { content() }
            }
        }
    }

    private fun shoot(name: String, qualifiers: String, dark: Boolean, fontScale: Float, locale: Locale, scrollTo: String? = null, content: @Composable () -> Unit) {
        // Both: the qualifiers move Android's configuration, Compose Resources read the JVM locale.
        Locale.setDefault(locale)
        val language = if (locale == Locale.ENGLISH) "" else "${locale.language}-r${locale.country}-"
        RuntimeEnvironment.setQualifiers(language + qualifiers)
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                AppTheme(darkTheme = dark, content = content)
            }
        }
        compose.waitForIdle()
        if (scrollTo != null) compose.onNodeWithText(scrollTo).performScrollTo()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/overview-shots/$name.png", roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private fun Locale.asAppLanguage() = AppLanguage.entries.firstOrNull { it.tag == language } ?: AppLanguage.English

    private fun tasks(): List<DeskTask> = listOf("Call the plumber" to 17, "Pick up the cake" to 18, "Water the plants" to 20).map { (text, hour) ->
        DeskTask(ChecklistFillItem(text = text, checked = false).withReminderAt(NOON + (hour - 12) * HOUR), checklistId = 1L, listTitle = "Home")
    }

    private fun undated() = DeskTask(ChecklistFillItem(text = "Купить батарейки", checked = false), checklistId = 1L, listTitle = "Входящие")

    /** A swallowed failure would leave a picture without its widget: fail instead. */
    private object StrictLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?): Unit = throw AssertionError("$tag: $message", throwable)
    }

    private object NoopAnalytics : AnalyticsTracker {
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {}
    }

    private companion object {
        const val Phone360 = "w360dp-h780dp-xhdpi"
        const val Phone320 = "w320dp-h640dp-xhdpi"
        const val Phone412 = "w412dp-h915dp-xhdpi"
        const val HOUR = 3_600_000L
        val NOON: Long = java.time.LocalDate.of(2026, 12, 24).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val RU: Locale = Locale.forLanguageTag("ru-RU")
        val HI: Locale = Locale.forLanguageTag("hi-IN")

        val Free = OverviewState(
            sync = OverviewSync.Synced,
            account = OverviewAccount("anna@example.com", "Anna"),
            plan = OverviewPlan.Free(PlanUsage(5, 5), PlanUsage(1, 5), credits = 80),
            morning = OverviewMorning(480, 480),
            widgets = true,
            telegramConnected = true,
            versionName = "1.28.0",
        )
        val Guest = Free.copy(
            sync = OverviewSync.SignedOut,
            account = null,
            plan = OverviewPlan.Free(PlanUsage(0, 5), PlanUsage(0, 5), credits = 100),
            morning = OverviewMorning(null, 480),
            telegramConnected = false,
        )
    }
}
