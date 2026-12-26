package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.create.presentation.create.CreateChecklistScreen
import com.antonchuraev.homesearchchecklist.feature.create.presentation.create.CreateChecklistViewModel
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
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
import java.lang.reflect.Proxy
import java.util.Locale

/**
 * "New checklist" from the text selection menu of another app. Reports only (`build/ux-report/create-from-text`).
 *
 *   ./gradlew :composeApp:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.navigation.CreateFromTextShotsTest"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CreateFromTextShotsTest(private val locale: String) {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.forLanguageTag(locale))
        RuntimeEnvironment.setQualifiers("+$locale")
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { stub<AnalyticsTracker>() }
                    single<AppLogger> { stub<AppLogger>() }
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
    fun oneLine() = shot("one_line", t("Buy a gift for mum", "Купить подарок маме"))

    @Test
    fun severalLines() = shot(
        "several_lines",
        t("For the weekend", "На выходные"),
        t("Milk", "Молоко"),
        t("Call the dentist", "Позвонить стоматологу"),
        t("Water the plants", "Полить цветы"),
    )

    @Test
    fun longFirstLine() = shot(
        "long_first_line",
        t(
            "Ask the landlord about the leaking tap, the broken blind and the new key for the gate",
            "Спросить хозяина про текущий кран, сломанную штору и новый ключ от калитки во двор",
        ),
        t("Milk", "Молоко"),
    )

    private fun shot(name: String, vararg lines: String) {
        val viewModel = CreateChecklistViewModel(
            editChecklistId = null,
            initialText = lines.joinToString("\n"),
            checklistRepository = stub(),
            appNavigator = stub(),
            analyticsTracker = stub(),
            getUserLimitsUseCase = GetUserLimitsUseCase(stub(), stub(), stub(), stub()),
            reminderScheduler = stub(),
            logger = stub(),
            useProjectForm = true,
        )
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AppTheme(darkTheme = false) { CreateChecklistScreen(useProjectForm = true, viewModel = viewModel) }
        }
        rule.mainClock.advanceTimeBy(1_000)
        rule.onRoot().captureRoboImage(
            "build/ux-report/create-from-text/${name}_$locale.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
        lines.forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        // Focus is what raises the keyboard.
        rule.onNode(isFocused()).assertDoesNotExist()
    }

    private fun t(en: String, ru: String) = if (locale == "ru") ru else en

    /** A dependency the form does not need here: flows never emit, everything else is null. */
    private inline fun <reified T : Any> stub(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            when (method.returnType) {
                StateFlow::class.java -> MutableStateFlow(UserData())
                Flow::class.java -> emptyFlow<Any>()
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 5L
                else -> null
            }
        } as T

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun locales() = listOf("en", "ru")
    }
}
