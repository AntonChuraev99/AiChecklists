package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.After
import org.junit.Assert.assertEquals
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
 * The head of the task sheet (check, name, note) in Russian at 360 dp and three font sizes.
 *
 *   ./gradlew :feature:home:recordRoborazziAndroidHostTest --tests "<this class>"
 */
@OptIn(ExperimentalMaterial3Api::class, DelicateCoilApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TaskCardHeaderShotsTest(private val frame: Frame) {

    enum class Frame(val fontScale: Float) { F10(1f), F13(1.3f), F20(2f) }

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.forLanguageTag("ru-RU"))
        // Taller than a phone, so the large font shows the whole card.
        RuntimeEnvironment.setQualifiers("ru-w360dp-h1600dp-port-notnight-xhdpi")
        RuntimeEnvironment.setFontScale(frame.fontScale)
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { fake { _ -> Unit } }
                    single<AppLogger> { fake { _ -> Unit } }
                    single<AttachmentStoragePort> { fake { name -> if (name == "sizeOf") 2_048L else null } }
                    single<AttachmentCloudStoragePort> { fake { _ -> null } }
                },
            )
        }
        val picture = Bitmap.createBitmap(640, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(141, 123, 104)) }
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(RuntimeEnvironment.getApplication())
                .components { add(Interceptor { chain -> SuccessResult(picture.asImage(), chain.request, DataSource.MEMORY) }) }
                .build(),
        )
    }

    @After
    fun tearDown() {
        SingletonImageLoader.reset()
        Locale.setDefault(defaultLocale)
        RuntimeEnvironment.setFontScale(1f)
        stopKoin()
    }

    /** A tick closes the card, so one made over a half-typed name would drop it. */
    @Test
    fun theCheckWaitsUntilTheNameIsSaved() {
        var editing by mutableStateOf(true)
        val ticks = mutableListOf<Boolean>()
        composeTestRule.setContent {
            AppTheme(darkTheme = false) { Card(task, draft = "Позвонить".takeIf { editing }, onCheckedChange = { ticks += it }) }
        }
        composeTestRule.onNodeWithTag("task_sheet_done").assertIsNotEnabled().performClick()
        composeTestRule.runOnIdle { editing = false }
        composeTestRule.onNodeWithTag("task_sheet_done").assertIsEnabled().performClick()
        composeTestRule.runOnIdle { assertEquals(listOf(true), ticks) }
    }

    /** The note hands 8 dp of its target to the gap below; the target itself stays. */
    @Test
    fun theNoteKeepsItsTouchTarget() {
        composeTestRule.setContent { AppTheme(darkTheme = false) { Card(task, onCheckedChange = {}) } }
        composeTestRule.onNodeWithTag("task_sheet_note").assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("task_sheet_done").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun withoutNote() = shot("task_no_note", task)

    @Test
    fun noteOfThreeLines() = shot(
        "task_note_3",
        task.withNote("Спросить про снимок и запись на чистку, взять полис и прошлую выписку"),
    )

    @Test
    fun noteOfFiveLines() = shot(
        "task_note_5",
        task.withNote(
            "Спросить про снимок и запись на чистку, взять полис и прошлую выписку. Уточнить цену пломбы, можно ли " +
                "платить картой, есть ли запись на субботу и сколько ждать результат снимка, если сделать его там же.",
        ),
    )

    @Test
    fun nameOfThreeLines() = shot(
        "task_long_name",
        ChecklistFillItem(text = "Позвонить стоматологу и перенести запись на следующую неделю", checked = false),
    )

    @Test
    fun done() = shot("task_checked", task.withChecked(true, 1L))

    @Test
    fun editingTheName() = shot("task_editing", task, draft = "Позвонить стоматологу сегодня")

    @Test
    fun withoutCheck() = shot("task_no_check", task, checkable = false)

    @Test
    fun withPhoto() = shot(
        "task_photo",
        task.withAttachments(
            listOf(Attachment(id = "a", path = "/local/a.jpg", fileName = "a.jpg", mimeType = "image/jpeg", sizeBytes = 2_048L, createdAt = 0L)),
        ),
    )

    private fun shot(name: String, item: ChecklistFillItem, draft: String? = null, checkable: Boolean = true) {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            AppTheme(darkTheme = false) { Card(item, draft, { _: Boolean -> }.takeIf { checkable }) }
        }
        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.onRoot().captureRoboImage("build/task-card-header-shots/${name}_${frame.name.lowercase()}.png")
    }

    @Composable
    private fun Card(item: ChecklistFillItem, draft: String? = null, onCheckedChange: ((Boolean) -> Unit)?) {
        Surface(color = BottomSheetDefaults.ContainerColor, shape = BottomSheetDefaults.ExpandedShape) {
            ItemDetailsSheetContent(
                item = item.withReminderAt(at(27, 15)),
                nowMillis = at(27, 13),
                isEditingText = draft != null,
                editingTextDraft = draft.orEmpty(),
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
                onCheckedChange = onCheckedChange,
                dueActions = ItemSheetDueActions({}, {}, {}, {}, {}),
                project = ItemSheetProject(1L, "Inbox", isInbox = true),
                onProjectClick = {},
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            )
        }
    }

    private val task get() = ChecklistFillItem(text = "Позвонить стоматологу", checked = false)

    private fun at(day: Int, hour: Int): Long =
        LocalDateTime(2026, 12, day, hour, 0).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    private inline fun <reified T : Any> fake(crossinline answer: (String) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ -> answer(method.name) } as T

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> = Frame.entries.map { arrayOf(it) }
    }
}
