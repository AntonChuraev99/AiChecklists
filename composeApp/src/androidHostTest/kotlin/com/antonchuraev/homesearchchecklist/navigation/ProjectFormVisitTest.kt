package com.antonchuraev.homesearchchecklist.navigation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.create_submit
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavRoute
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.create.di.createFeatureModule
import com.antonchuraev.homesearchchecklist.feature.create.presentation.create.CreateChecklistScreen
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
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
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import kotlin.test.assertEquals

/**
 * Each opening of the project form starts from what is stored, not from what the last visit left typed.
 *
 * The navigation host keeps ViewModels in the Activity, so the form's own key decides whether a visit is new.
 * Real NavDisplay, real screen, the ViewModel out of the feature's Koin module, as in App.kt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-420dpi")
class ProjectFormVisitTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val backStack = mutableStateListOf<NavKey>(AppNavRoute.Inbox)
    private val added = mutableListOf<Checklist>()
    private val restoration by lazy { StateRestorationTester(rule) }

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(
                createFeatureModule,
                module {
                    single<AnalyticsTracker> { stub<AnalyticsTracker>() }
                    single<AppLogger> { stub<AppLogger>() }
                    single<ActivationCoordinator> { ActivationCoordinator.NoOp }
                    single<ChecklistReminderScheduler> { stub<ChecklistReminderScheduler>() }
                    single<ChecklistRepository> {
                        stub<ChecklistRepository> { method, args ->
                            when (method.name) {
                                "getChecklistById" -> Checklist(id = 7L, name = STORED_NAME, items = emptyList())
                                "addChecklist" -> 5L.also { added += args[0] as Checklist }
                                else -> null
                            }
                        }
                    }
                    // Landing in the new project takes the form off the stack.
                    single<AppNavigator> {
                        stub<AppNavigator> { method, _ -> null.also { if (method.name == "navigateToChecklistDetail") leave() } }
                    }
                    single { ReminderCoordinator(get(), get()) }
                    single { GetUserLimitsUseCase(stub(), stub(), stub(), stub()) }
                },
            )
        }
    }

    @After
    fun tearDown() = stopKoin()

    @Test
    fun aNewProjectAfterASavedOne_startsEmpty() {
        start()
        open(CREATE)
        type("Trip to Rome")
        rule.onAllNodesWithText(runBlocking { getString(Res.string.create_submit) }).onLast().performClick()
        rule.waitForIdle()
        assertEquals(listOf("Trip to Rome"), added.map { it.name }, "the first project is saved")

        open(CREATE)

        assertEquals("", name())
    }

    @Test
    fun aNewProjectAfterAnAbandonedOne_startsEmpty() {
        start()
        open(CREATE)
        type("Trip to Rome")
        close()

        open(CREATE)

        assertEquals("", name())
    }

    @Test
    fun theSameListOpenedAgain_showsWhatIsStored() {
        start()
        open(EDIT)
        assertEquals(STORED_NAME, name())
        type("Not saved")
        close()

        open(EDIT)

        assertEquals(STORED_NAME, name())
    }

    @Test
    fun aRotationKeepsWhatIsTyped() {
        start()
        open(CREATE)
        type("Trip to Rome")

        restoration.emulateSavedInstanceStateRestore()
        rule.waitForIdle()

        assertEquals("Trip to Rome", name())
    }

    /** The templates or the paywall over the form: back shows the same draft. */
    @Test
    fun aScreenOverTheForm_keepsWhatIsTyped() {
        start()
        open(CREATE)
        type("Trip to Rome")
        rule.runOnIdle { backStack.add(AppNavRoute.CreateChecklistRoute.Templates) }
        rule.onNodeWithText("templates").assertExists()

        close()

        assertEquals("Trip to Rome", name())
    }

    private fun start() {
        restoration.setContent {
            AppTheme(darkTheme = false) {
                NavDisplay(
                    backStack = backStack,
                    onBack = {},
                    entryProvider = entryProvider {
                        entry<AppNavRoute.Inbox> { Text("inbox") }
                        entry<AppNavRoute.CreateChecklistRoute.Templates> { Text("templates") }
                        entry<AppNavRoute.CreateChecklistRoute.CreateChecklist> { route ->
                            CreateChecklistScreen(
                                editChecklistId = route.editChecklistId,
                                templateId = route.templateId,
                                initialText = route.initialText,
                                useProjectForm = true,
                            )
                        }
                    },
                )
            }
        }
        rule.waitForIdle()
    }

    private fun open(route: NavKey) {
        rule.runOnIdle { backStack.add(route) }
        rule.waitForIdle()
    }

    private fun close() {
        rule.runOnIdle { leave() }
        rule.waitForIdle()
    }

    private fun leave() {
        backStack.removeAt(backStack.lastIndex)
    }

    private fun nameField() = rule.onAllNodes(hasSetTextAction()).onFirst()

    private fun type(text: String) {
        nameField().performTextReplacement(text)
        rule.waitForIdle()
        assertEquals(text, name())
    }

    private fun name(): String? = nameField().fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text

    /** Flows never emit, everything not answered by [answer] is null, zero or false. */
    private inline fun <reified T : Any> stub(crossinline answer: (Method, Array<Any?>) -> Any? = { _, _ -> null }): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            answer(method, args ?: emptyArray()) ?: when (method.returnType) {
                StateFlow::class.java -> MutableStateFlow(UserData())
                Flow::class.java -> emptyFlow<Any>()
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 5L
                else -> null
            }
        } as T

    private companion object {
        const val STORED_NAME = "Groceries"
        val CREATE = AppNavRoute.CreateChecklistRoute.CreateChecklist()
        val EDIT = AppNavRoute.CreateChecklistRoute.CreateChecklist(editChecklistId = 7L)
    }
}
