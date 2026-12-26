package com.antonchuraev.homesearchchecklist.feature.create.presentation.create

import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** "New checklist" in the text selection menu of another app: the text is on screen, not under the keyboard. */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateProjectFromTextTest {

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun oneLine_isTheName() {
        assertEquals("Buy a gift for mum" to emptyList(), form("  Buy a gift for mum\n\n"))
    }

    @Test
    fun severalLines_theFirstShortOneIsTheName_theRestAreTasks() {
        assertEquals("Weekend" to listOf("Milk", "Bread"), form("\nWeekend\r\n\r\n Milk \nBread"))
    }

    @Test
    fun severalLines_aLongFirstOne_staysATask() {
        val long = "Ask the landlord about the leaking tap, the broken blind and the new key for the gate"
        assertEquals("" to listOf(long, "Milk"), form("$long\nMilk"))
    }

    /** With no name to show the keyboard would cover the tasks; a name cleared by hand must not call it back either. */
    @Test
    fun aTextFromOutside_doesNotRaiseTheKeyboard_anEmptyFormDoes() {
        assertEquals(true, model("Milk\nBread").screenState.value.nameFocusConsumed)
        assertEquals(false, model(null).screenState.value.nameFocusConsumed)
        assertEquals(false, model("  ").screenState.value.nameFocusConsumed)
    }

    /** The classic form is the control arm and has no autofocus: it keeps every line as a task. */
    @Test
    fun classicForm_isUnchanged() {
        assertEquals("" to listOf("Weekend", "Milk"), form("Weekend\nMilk", projectForm = false))
    }

    private fun form(text: String, projectForm: Boolean = true) =
        model(text, projectForm).screenState.value.let { state -> state.name to state.items.map { it.text } }

    private fun model(text: String?, projectForm: Boolean = true): CreateChecklistViewModel {
        val repository = RecordingChecklistRepository().withChecklistCount(0)
        return CreateChecklistViewModel(
            editChecklistId = null,
            initialText = text,
            checklistRepository = repository,
            appNavigator = RecordingCreateNavigator(),
            analyticsTracker = RecordingCreateAnalytics(),
            getUserLimitsUseCase = GetUserLimitsUseCase(
                remoteConfigProvider = ConfigurableRemoteConfigProvider(maxChecklistsFree = 5),
                checklistRepository = repository,
                paywallRepository = FakeCreatePaywallRepository(isPremium = false),
                userDataRepository = FakeCreateUserDataRepository(isPremium = false),
            ),
            reminderScheduler = RecordingReminderScheduler(),
            logger = RecordingCreateLogger(),
            useProjectForm = projectForm,
        )
    }
}
