package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.CreditsBadge
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The Home tab, both views (the credits chip is on the desk only), over widths, font scales, languages and balances.
 * Not goldens: forced Record into `build/ux-report/`.
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*InboxCreditsShotsTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h700dp-normal-long-notround-any-xhdpi-keyshidden-nonav")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InboxCreditsShotsTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val scene = HomeHeaderScene()
    private val defaultLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        scene.startKoinStubs()
        scene.reducedMotion = true
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        stopKoin()
    }

    @Test fun ru320fs13() = shoot("ru320_13", "ru", 320, 1.3f)

    @Test fun ru320fs20() = shoot("ru320_20", "ru", 320, 2.0f)

    @Test fun ru360fs13() = shoot("ru360_13", "ru", 360, 1.3f)

    @Test fun ru360() = shoot("ru360", "ru", 360, 1f)

    @Test fun en360() = shoot("en360", "en", 360, 1f)

    @Test fun hi412() = shoot("hi412", "hi", 412, 1f)

    @Test fun ru720() = shoot("ru720", "ru", 720, 1f)

    @Test fun dark360() = shoot("dark360", "ru", 360, 1f, dark = true)

    private fun shoot(name: String, language: String, width: Int, fontScale: Float, dark: Boolean = false) {
        Locale.setDefault(Locale.forLanguageTag(language))
        scene.widthDp = width
        scene.fontScale = fontScale
        scene.dark = dark
        if (language != "en") scene.desk = HomeHeaderScene.deskContentRu()
        rule.setContent { scene.Content() }
        // "unknown" draws nothing in the chip's room, so nothing moves when the number arrives.
        val balances = listOf(
            "unknown" to CreditsBadge(0, false, isBalanceKnown = false),
            "free80" to CreditsBadge(80, false),
            "free0" to CreditsBadge(0, false),
            "pro300" to CreditsBadge(300, true),
        )
        for ((pane, view) in listOf(HomeHeaderScene.LIST to "list", HomeHeaderScene.DESK to "desk")) {
            scene.pane = pane
            for ((label, badge) in balances) {
                scene.credits.value = badge
                rule.waitForIdle()
                rule.onNodeWithTag(HomeHeaderScene.TAG).captureRoboImage(
                    filePath = "build/ux-report/inbox_credits_${name}_${view}_$label.png",
                    roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
                )
            }
        }
    }
}
