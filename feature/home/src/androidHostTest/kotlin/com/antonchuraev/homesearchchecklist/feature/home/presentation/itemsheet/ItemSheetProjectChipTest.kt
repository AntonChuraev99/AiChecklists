package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.github.takahirom.roborazzi.captureRoboImage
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
import java.lang.reflect.Proxy
import java.util.Locale

/** The "where it lives" chip is a button only when the host gave it something to do. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ItemSheetProjectChipTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { fake() }
                    single<AppLogger> { fake() }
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
    fun inboxWithNothingToDo_isPlainText() {
        show(onProjectClick = null)

        composeTestRule.onNodeWithTag("task_sheet_project")
            .assertTextEquals("Inbox")
            .assertHasNoClickAction()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Role))
    }

    @Test
    fun withAnAction_itStaysAButton() {
        show(onProjectClick = {})

        composeTestRule.onNodeWithTag("task_sheet_project").assertHasClickAction()
    }

    @Test
    fun shot_ru() = shot(1f)

    @Test
    fun shot_ru_fs15() = shot(1.5f)

    private fun shot(fontScale: Float) {
        Locale.setDefault(Locale("ru"))
        RuntimeEnvironment.setFontScale(fontScale)
        show(onProjectClick = null)
        composeTestRule.onRoot().captureRoboImage("build/fix-texts-shots/inbox_chip_ru_$fontScale.png")
    }

    private fun show(onProjectClick: (() -> Unit)?) {
        composeTestRule.setContent {
            AppTheme(darkTheme = false) {
                Surface {
                    ItemDetailsSheetContent(
                        item = ChecklistFillItem(text = "Call the plumber", checked = false),
                        nowMillis = 1_700_000_000_000L,
                        isEditingText = false,
                        editingTextDraft = "",
                        onStartTextEdit = {},
                        onTextDraftChange = {},
                        onConfirmTextEdit = {},
                        onReminderClick = {},
                        onNoteClick = {},
                        onTogglePriority = {},
                        onDelete = {},
                        onOpenLink = {},
                        onAttachmentClick = {},
                        onAddImageClick = {},
                        onAddFileClick = {},
                        canAddAttachment = true,
                        showMoveAction = false,
                        onMoveClick = {},
                        onOpenProject = null,
                        onCheckedChange = {},
                        dueActions = ItemSheetDueActions({}, {}, {}, {}, {}),
                        project = ItemSheetProject(1L, "Inbox", isInbox = true),
                        onProjectClick = onProjectClick,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private inline fun <reified T : Any> fake(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> null } as T
}
