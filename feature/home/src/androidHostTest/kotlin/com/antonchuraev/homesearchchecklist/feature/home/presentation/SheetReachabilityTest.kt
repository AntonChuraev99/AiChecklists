package com.antonchuraev.homesearchchecklist.feature.home.presentation

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.FillOptionsSheet
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheet
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetCallbacks
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureProjectPicker
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureTarget
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.FolderActionsSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.MoveTargetUiModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.MoveToFolderSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.OverflowMenuSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ProjectSheetHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.weekly.MoveToDayBottomSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.CarryOverSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.CarryOverTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.CarryOverUi
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * In a short window every real sheet can be scrolled to its last control, whole and not squeezed.
 * Frames of both ends go to `build/sheet-report`, they are not goldens.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SheetReachabilityTest(private val window: Window, private val sheet: Sheet) {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @After
    fun restoreFontScale() = RuntimeEnvironment.setFontScale(1f)

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun theLastControlIsReachable() {
        RuntimeEnvironment.setQualifiers(window.qualifiers)
        RuntimeEnvironment.setFontScale(window.fontScale)
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent { AppTheme(darkTheme = false) { sheet.show() } }
        }
        composeRule.waitForIdle()
        val name = "build/sheet-report/${sheet.name}_${window.name}"
        captureScreenRoboImage("${name}_top.png", RoborazziOptions(taskType = RoborazziTaskType.Record))

        repeat(8) {
            composeRule.onAllNodes(isRoot()).onLast().performTouchInput {
                swipe(Offset(centerX, height * 0.75f), Offset(centerX, height * 0.35f), durationMillis = 100)
            }
            composeRule.waitForIdle()
        }
        captureScreenRoboImage("${name}_end.png", RoborazziOptions(taskType = RoborazziTaskType.Record))

        val last = composeRule.onNodeWithText(sheet.last, useUnmergedTree = true).fetchSemanticsNode()
        val laidOut = mutableListOf<TextLayoutResult>()
        last.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(laidOut)
        val line = laidOut.single()
        assertTrue("'${sheet.last}' got ${last.size.height}px of ${line.multiParagraph.height}", last.size.height >= line.multiParagraph.height - 1)
        assertTrue("'${sheet.last}' is cut: ${last.boundsInRoot}", last.boundsInRoot.height >= last.size.height - 1)
    }

    enum class Window(val qualifiers: String, val fontScale: Float) {
        Short("w360dp-h560dp-port-xhdpi", 1.6f),
        Landscape("w760dp-h360dp-land-xhdpi", 1.3f),
    }

    @OptIn(ExperimentalMaterial3Api::class)
    enum class Sheet(val last: String, val show: @Composable () -> Unit) {
        Overflow("Delete project", {
            OverflowMenuSheet(
                header = ProjectSheetHeader(2L, "Groceries", emoji = "\uD83D\uDED2"),
                separateCompleted = false,
                autoDeleteCompleted = false,
                completedCount = 2,
                foldersEnabled = true,
                insideFolder = false,
                isWeeklyMode = false,
                onEditClick = {},
                onLookClick = {},
                onFillClick = {},
                onShareClick = {},
                onReminderClick = {},
                onOpenClick = {},
                onCreateFolder = {},
                onToggleFoldersEnabled = {},
                onDeleteCompletedItems = {},
                onToggleAutoDeleteCompleted = {},
                onToggleSeparateCompleted = {},
                onDeleteClick = {},
                onDismiss = {},
            )
        }),
        Folder("Delete folder", { FolderActionsSheet("Quarterly planning", true, {}, {}, {}, {}) }),
        Notifications("Not now", { NotificationPermissionSheet({}, {}, {}) }),
        MoveToDay("Sunday", { MoveToDayBottomSheet(currentWeekday = 2, todayWeekday = 3, onDaySelected = {}, onDismiss = {}) }),
        MoveToFolder("Folder 14", {
            MoveToFolderSheet(List(15) { MoveTargetUiModel("$it", "Folder $it", depth = it % 3, enabled = true, isCurrentParent = false) }, {}, {})
        }),
        Fill("Photo, PDF, link or text → AI fills it", { FillOptionsSheet({}, {}, {}) }),
        CapturePicker("Project 14", { CaptureProjectPicker(List(15) { CaptureTarget(it + 1L, "Project $it") }, {}, {}) }),
        CarryOver("Hide until tomorrow", { CarryOverSheet(CarryOverUi(List(8) { CarryOverTask("$it", "Task $it", "Home") }, chosen = setOf("1")), {}, {}, {}, {}) }),
        ReminderOnce("Remove reminder", { ReminderSheet(ReminderSheetState(currentReminder = 1_800_000_000_000L, showFullScreenOption = true), callbacks) }),
        ReminderLocked("Remove repeat", {
            ReminderSheet(ReminderSheetState(lockedAtLimit = 5, currentRepeatRule = ReminderRepeatRule(type = RepeatType.DAILY)), callbacks)
        }),
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}_{1}")
        fun cases(): List<Array<Any>> = Window.entries.flatMap { window -> Sheet.entries.map { arrayOf(window, it) } }

        private val callbacks = ReminderSheetCallbacks(
            onTabSelected = {},
            onPresetSelected = {},
            onCustomDateRequested = {},
            onRemoveReminder = {},
            onRepeatTypeSelected = {},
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
        )
    }
}
