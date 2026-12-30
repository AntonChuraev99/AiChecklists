package com.antonchuraev.homesearchchecklist.feature.home.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.create_project_name_placeholder
import aichecklists.core.designsystem.generated.resources.create_project_title
import aichecklists.core.designsystem.generated.resources.create_submit
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxDisplayOptions
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureVoice
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.LocalLateReminderSettings
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheet
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetCallbacks
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueUiState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.ItemCreateReminderPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.OverflowMenuSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ProjectSheetHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.ExactAlarmSteps
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxMoveProjectPicker
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.ProjectMenuHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.ProjectNameDialog
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemDetailsSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetDueActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetProject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuSettings
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuStep
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.jetbrains.compose.resources.stringResource
import org.junit.After
import org.junit.Assert.assertFalse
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
import kotlin.time.Instant
import org.robolectric.shadows.ShadowDialog

/** The capture dock, the task card and the project sheet of SPEC lighter-screens-2026-12-25; `build/lighter-sheets`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LighterSheetsShotsTest(private val frame: Frame) {

    enum class Frame(val qualifiers: String, val dark: Boolean = false, val fontScale: Float = 1f) {
        W360("en-w360dp-h780dp-port-notnight-xhdpi"),
        W360_RU("ru-w360dp-h780dp-port-notnight-xhdpi"),
        W360_DARK("en-w360dp-h780dp-port-night-xhdpi", dark = true),
        W320_RU_13("ru-w320dp-h640dp-port-notnight-xhdpi", fontScale = 1.3f),
        W320_RU_20("ru-w320dp-h640dp-port-notnight-xhdpi", fontScale = 2f),
        W412_HI("hi-w412dp-h892dp-port-notnight-xhdpi"),
        W800("en-w800dp-h1280dp-port-notnight-hdpi"),
    }

    @get:Rule
    val rule = createEmptyComposeRule()
    private val defaultLocale = Locale.getDefault()
    private val ru get() = frame.qualifiers.startsWith("ru")

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(module {
                single<AnalyticsTracker> { InboxAiEntryAnalyticsTest.NoOpAnalytics }
                single<AppLogger> { NoOpAppLogger }
                single { AttachmentOpener() }
            })
        }
        Locale.setDefault(Locale.forLanguageTag(frame.qualifiers.substringBefore("-")))
        RuntimeEnvironment.setQualifiers(frame.qualifiers)
        RuntimeEnvironment.setFontScale(frame.fontScale)
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        RuntimeEnvironment.setFontScale(1f)
        stopKoin()
    }

    // ── New task ─────────────────────────────────────────────────────────────

    @Test
    fun captureEmpty() = shoot("capture_empty") { Inbox(TaskDraft()) }

    @Test
    fun captureTyped() = shoot("capture_typed") {
        Inbox(draft(ItemCreateReminderPreset.TOMORROW_MORNING).copy(important = true))
    }

    @Test
    fun capturePlanner() = shoot("capture_planner") {
        Inbox(draft(ItemCreateReminderPreset.TONIGHT), DraftDueUiState(plannerExpanded = true))
    }

    @Test
    fun captureRecording() = shoot("capture_recording") { Inbox(TaskDraft(), voice = voice(recording = true)) }

    @Test
    fun captureTranscribing() = shoot("capture_transcribing") { Inbox(TaskDraft(), voice = voice(transcribing = true)) }

    @Test
    fun captureInProject() = shoot("capture_project") {
        ChecklistDetailContent(
            state = project().copy(itemCreateMode = true),
            onIntent = {},
            useInlineAddRow = true,
            onAskGisti = {},
            captureVoice = voice(),
        )
    }

    @Test
    fun captureLater() = shoot("capture_later") {
        Inbox(TaskDraft(text = text("Buy a present for Kate", "Купить подарок Кате"), reminderPreset = ItemCreateReminderPreset.CUSTOM, reminderAt = NOW + 6 * 86_400_000L))
    }

    @Test
    fun capturePlannerEmpty() = shoot("capture_planner_empty") { Inbox(TaskDraft(), DraftDueUiState(plannerExpanded = true)) }

    // ── Task card ────────────────────────────────────────────────────────────

    @Test
    fun taskDated() = shoot("task_dated", sheet = true) {
        TaskCard(
            ChecklistFillItem(text = text("Call the plumber", "Вызвать сантехника"), checked = false, note = text("The kitchen tap", "Кран на кухне"))
                .withReminderAt(NOW + 32 * 3_600_000L),
            ItemSheetProject(2L, text("Home", "Дом"), isInbox = false, colorIndex = 2),
        )
    }

    @Test
    fun taskBare() = shoot("task_bare", sheet = true) {
        TaskCard(ChecklistFillItem(text = text("Buy stamps", "Купить марки"), checked = false), ItemSheetProject(1L, "Inbox", isInbox = true))
    }

    /** The switch of [taskFull] has just been turned off. */
    @Test
    fun taskRepeatOff() = shoot("task_repeat_off", sheet = true) {
        val series = ChecklistFillItem(text = text("Water the plants", "Полить цветы"), checked = false)
            .withRepeatRule(ReminderRepeatRule(type = RepeatType.DAILY, interval = 1), 20 * 60, NOW + 475 * 60_000L)
        TaskCard(series.withReminderCleared(), ItemSheetProject(1L, "Inbox", isInbox = true), pausedSeries = series)
    }

    @Test
    fun taskFull() = shoot("task_full", sheet = true) {
        TaskCard(
            ChecklistFillItem(
                text = text("Renew the car insurance before the end of the month", "Продлить страховку на машину до конца месяца"),
                checked = false,
                note = "https://example.com/insurance",
            ).withPriority(1)
                .withRepeatRule(ReminderRepeatRule(type = RepeatType.WEEKLY, interval = 1, weekDays = setOf(1, 4)), 20 * 60, NOW + 3 * 86_400_000L + 475 * 60_000L),
            ItemSheetProject(3L, text("Apartment renovation and moving", "Ремонт квартиры и переезд"), isInbox = false, emoji = "\uD83D\uDCE6"),
        )
    }

    // ── A time that may come late ────────────────────────────────────────────

    @Test
    fun exactTime() = shoot("exact_time", sheet = true) {
        AdaptiveSheetOrDialog(onDismiss = {}) {
            ExactAlarmSteps(onOpenSettings = {}, onSkip = {})
        }
    }

    @Test
    fun reminderMayBeLate() = shoot("reminder_may_be_late", sheet = true, act = {
        rule.onNodeWithTag("reminder_sheet_may_be_late").performScrollTo()
    }) {
        CompositionLocalProvider(LocalLateReminderSettings provides {}) {
            ReminderSheet(
                state = ReminderSheetState(currentReminder = NOW + 32 * 3_600_000L),
                callbacks = ReminderSheetCallbacks(
                    onTabSelected = {},
                    onPresetSelected = {},
                    onCustomDateRequested = {},
                    onRemoveReminder = {},
                    onSmartPresetSelected = {},
                    onRepeatIntervalChanged = {},
                    onWeekDayToggled = {},
                    onResetChecksToggled = {},
                    onRepeatTimeChanged = { _, _ -> },
                    onEndConditionClick = {},
                    onEndConditionSelected = {},
                    onDismissEndCondition = {},
                    onSaveRepeat = {},
                    onRemoveRepeat = {},
                    onDismiss = {},
                ),
            )
        }
    }

    // ── "Move to" with no project yet ────────────────────────────────────────

    @Test
    fun moveWithoutProjects() = shoot("move_no_projects", sheet = true) { InboxMoveProjectPicker(moveTargets = emptyList(), onIntent = {}) }

    @Test
    fun moveNewProject() = shoot("move_new_project") {
        ProjectNameDialog(
            title = stringResource(Res.string.create_project_title),
            placeholder = stringResource(Res.string.create_project_name_placeholder),
            confirm = stringResource(Res.string.create_submit),
            draft = "",
            onDraftChange = {},
            onConfirm = {},
            onDismiss = {},
        )
    }

    // ── Project sheet ────────────────────────────────────────────────────────

    @Test
    fun projectInInbox() = shoot("project_inbox", sheet = true) { InboxProjectSheet() }

    @Test
    fun projectInInboxView() = shoot("project_inbox_view", sheet = true, act = { rule.onNodeWithTag("project_sheet_view").performClick() }) {
        InboxProjectSheet()
    }

    @Test
    fun backOnTheViewPageReturnsToTheFirstOne() {
        rule.mainClock.autoAdvance = true
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent { AppTheme(darkTheme = frame.dark) { OwnProjectSheet { closed = true } } }
        }
        rule.onNodeWithTag("project_sheet_view").performClick()
        rule.onNodeWithTag("project_sheet_back").assertExists()
        @Suppress("DEPRECATION")
        InstrumentationRegistry.getInstrumentation().runOnMainSync { ShadowDialog.getLatestDialog().onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithTag("project_sheet_view").assertExists()
        assertFalse("the sheet stays", closed)
    }

    private var closed = false

    @Test
    fun projectSheetEnd() = shoot("project_own_end", sheet = true, act = { rule.onNodeWithTag("project_sheet_delete").performScrollTo() }) {
        OwnProjectSheet()
    }

    @Test
    fun projectInInboxViewEnd() = shoot("project_inbox_view_end", sheet = true, act = {
        rule.onNodeWithTag("project_sheet_view").performClick()
        rule.onNodeWithTag("project_sheet_auto_delete").performScrollTo()
    }) { InboxProjectSheet() }

    @Test
    fun projectOwnScreen() = shoot("project_own", sheet = true) { OwnProjectSheet() }

    @Test
    fun projectOwnScreenView() = shoot("project_own_view", sheet = true, act = { rule.onNodeWithTag("project_sheet_view").performClick() }) {
        OwnProjectSheet()
    }

    @Composable
    private fun InboxProjectSheet() = ProjectMenuHost(
        step = ProjectMenuStep.Menu(2L),
        page = InboxPage(
            checklistId = 2L,
            title = text("Groceries", "Продукты"),
            isInbox = false,
            tasks = emptyList(),
            colorIndex = 1,
            emoji = "\uD83D\uDED2",
            menu = ProjectMenuSettings(separateCompleted = true, completedCount = 2),
        ),
        displayOptions = InboxDisplayOptions(),
        onIntent = {},
    )

    @Composable
    private fun OwnProjectSheet(onDismiss: () -> Unit = {}) = OverflowMenuSheet(
        header = ProjectSheetHeader(3L, text("Apartment renovation and moving", "Ремонт квартиры и переезд"), colorIndex = 2),
        separateCompleted = true,
        autoDeleteCompleted = false,
        completedCount = 0,
        foldersEnabled = true,
        insideFolder = false,
        isWeeklyMode = false,
        onEditClick = {},
        onLookClick = {},
        onFillClick = {},
        onShareClick = {},
        onReminderClick = {},
        onCreateFolder = {},
        onToggleFoldersEnabled = {},
        onDeleteCompletedItems = {},
        onToggleAutoDeleteCompleted = {},
        onToggleSeparateCompleted = {},
        onDeleteClick = {},
        onDismiss = onDismiss,
    )

    @Composable
    private fun TaskCard(item: ChecklistFillItem, project: ItemSheetProject, pausedSeries: ChecklistFillItem? = null) = ItemDetailsSheet(
        item = item,
        onReminderClick = {},
        onNoteClick = {},
        onTogglePriority = {},
        onDelete = {},
        onDismiss = {},
        onCheckedChange = {},
        dueActions = ItemSheetDueActions({}, {}, {}, {}, {}),
        project = project,
        onProjectClick = {},
        onOpenProject = {},
        pausedSeries = pausedSeries,
        nowMillis = NOW,
    )

    private fun project(): ChecklistDetailState.Content {
        val name = text("Groceries", "Продукты")
        val fill = ChecklistFill(id = 1L, checklistId = 2L, name = name, items = listOf(ChecklistFillItem(text = text("Bread", "Хлеб"), checked = false)))
        return ChecklistDetailState.Content(
            checklist = Checklist(id = 2L, name = name, items = emptyList()),
            defaultFill = fill,
        )
    }

    private fun draft(preset: ItemCreateReminderPreset) =
        TaskDraft(text = text("Buy a present for Kate", "Купить подарок Кате")).withPreset(preset, Instant.fromEpochMilliseconds(NOW))

    private fun voice(recording: Boolean = false, transcribing: Boolean = false) =
        CaptureVoice(recording, transcribing, onStart = {}, onStop = {}, onCancel = {}, level = { 0.6f })

    @Composable
    private fun Inbox(draft: TaskDraft, due: DraftDueUiState = DraftDueUiState(), voice: CaptureVoice = voice()) = InboxScreen(
        state = InboxScreenState.Content(
            pages = listOf(
                InboxPage(
                    checklistId = 1L,
                    title = "Inbox",
                    isInbox = true,
                    tasks = listOf(InboxTask(ChecklistFillItem(text = text("Renew the passport", "Продлить паспорт"), checked = false))),
                ),
            ),
            draft = draft,
            due = due,
            nowMillis = NOW,
        ),
        contentBottomPadding = 0.dp,
        onIntent = {},
        snackbarHostState = SnackbarHostState(),
        createDockOpen = true,
        onCreateDockDismiss = {},
        captureVoice = voice,
    )

    private fun text(en: String, ru: String) = if (this.ru) ru else en

    private fun shoot(name: String, sheet: Boolean = false, act: () -> Unit = {}, content: @Composable () -> Unit) {
        // The dock's caret and spinner never rest; a sheet has to finish its own way up.
        rule.mainClock.autoAdvance = sheet
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent { AppTheme(darkTheme = frame.dark) { content() } }
        }
        act()
        if (sheet) rule.waitForIdle() else rule.mainClock.advanceTimeBy(1_500)
        captureScreenRoboImage(
            "build/lighter-sheets/${name}_${frame.name.lowercase()}.png",
            RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    companion object {
        /** Friday, 25 December 2026, 12:05: this evening, tomorrow and the weekend all lie ahead. */
        private val NOW = LocalDateTime(2026, 12, 25, 12, 5).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> = Frame.entries.map { arrayOf(it) }
    }
}
