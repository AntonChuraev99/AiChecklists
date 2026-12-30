package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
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
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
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
 * The `TaskSheet` board: the sheet's body on the window / theme / language matrix.
 *
 *   ./gradlew :feature:home:recordRoborazziAndroidHostTest --tests "<this class>"
 */
@OptIn(ExperimentalMaterial3Api::class, DelicateCoilApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TaskSheetDesignShotsTest(private val frame: Frame) {

    enum class Frame(val qualifiers: String, val locale: String, val dark: Boolean = false, val fontScale: Float = 1f) {
        W360_LIGHT("w360dp-h780dp-port-xhdpi", "en-GB"),
        W360_DARK("w360dp-h780dp-port-night-xhdpi", "en-US", dark = true),
        W320_RU_13("w320dp-h960dp-port-xhdpi", "ru-RU", fontScale = 1.3f),
        W412_HI("w412dp-h892dp-port-xhdpi", "hi-IN"),
    }

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.forLanguageTag(frame.locale))
        RuntimeEnvironment.setQualifiers(frame.qualifiers)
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
        // The picture itself is not under test: a drawn one stands in for the file.
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(RuntimeEnvironment.getApplication())
                .components {
                    add(Interceptor { chain -> SuccessResult(picture().asImage(), chain.request, DataSource.MEMORY) })
                }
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

    @Test
    fun withDate() = shot(
        "task_sheet_date",
        task.withNote(text("The kitchen tap drips. Ask what a visit costs.", "Капает кран на кухне. Спросить, сколько стоит вызов."))
            .withReminderAt(at(24, 17)).withAttachments(listOf(photo("a"))),
    )

    @Test
    fun withoutDate() = shot("task_sheet_no_date", task, project = inbox)

    @Test
    fun photosAndLongNote() = shot(
        "task_sheet_long_note",
        ChecklistFillItem(
            text = text(
                "Ask the plumber about the kitchen tap and the boiler pressure",
                "Спросить сантехника про кран на кухне и давление в котле",
            ),
            checked = false,
        )
            .withNote(
                text(
                    "The tap drips at night. The boiler shows 0.8 bar and turns itself off twice a day. Ask for the price of a " +
                        "visit, the price of a new cartridge and whether he can come before the holidays, because we have guests " +
                        "from the 26th. https://example.com/boiler",
                    "Кран капает ночью. Котёл показывает 0,8 бар и дважды в день выключается сам. Спросить цену вызова, цену нового " +
                        "картриджа и сможет ли он прийти до праздников, потому что с 26-го у нас гости. https://example.com/boiler",
                ),
            )
            .withPriority(1).withReminderAt(at(29, 10)).withAlarmEnabled(false)
            .withAttachments(listOf(photo("a"), photo("b"))),
    )

    @Test
    fun overdue() = shot("task_sheet_overdue", task.withReminderAt(at(22, 9)))

    @Test
    fun repeating() = shot(
        "task_sheet_repeating",
        ChecklistFillItem(text = text("Water the plants", "Полить цветы"), checked = false)
            .withRepeatRule(ReminderRepeatRule(type = RepeatType.WEEKLY, interval = 1, weekDays = setOf(1, 4)), 20 * 60, at(24, 20)),
    )

    @Test
    fun done() = shot("task_sheet_done", task.withChecked(true, 1L))

    @Test
    fun editingTheName() = shot("task_sheet_editing", task, draft = text("Call the plumber today", "Позвонить сантехнику сегодня"))

    /** The list screen until it passes the new callbacks: every function still has its row. */
    @Test
    fun hostWithoutTheNewCallbacks() =
        shot("task_sheet_bare_host", task.withReminderAt(at(24, 17)), project = null, bare = true)

    private fun shot(
        name: String,
        item: ChecklistFillItem,
        project: ItemSheetProject? = home,
        draft: String? = null,
        bare: Boolean = false,
    ) {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            AppTheme(darkTheme = frame.dark) {
                Surface(color = BottomSheetDefaults.ContainerColor, shape = BottomSheetDefaults.ExpandedShape) {
                    ItemDetailsSheetContent(
                        item = item,
                        nowMillis = at(24, 16),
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
                        showMoveAction = bare,
                        onMoveClick = {},
                        onOpenProject = null,
                        onCheckedChange = if (bare) null else { {} },
                        dueActions = if (bare) null else ItemSheetDueActions({}, {}, {}, {}, {}),
                        project = project,
                        onProjectClick = {},
                        modifier = Modifier.verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
                    )
                }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.onRoot().captureRoboImage("$OUTPUT/${name}_${frame.name.lowercase()}.png")
    }

    private val task get() = ChecklistFillItem(text = text("Call the plumber", "Позвонить сантехнику"), checked = false)
    private val home get() = ItemSheetProject(2L, text("Home", "Дом"), isInbox = false, colorIndex = 2)
    private val inbox = ItemSheetProject(1L, "Inbox", isInbox = true)

    private fun text(en: String, ru: String) = if (frame.locale.startsWith("ru")) ru else en

    private fun at(day: Int, hour: Int): Long =
        LocalDateTime(2026, 12, day, hour, 0).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    private fun photo(id: String) =
        Attachment(id = id, path = "/local/$id.jpg", fileName = "$id.jpg", mimeType = "image/jpeg", sizeBytes = 2_048L, createdAt = 0L)

    private fun picture(): Bitmap = Bitmap.createBitmap(640, 400, Bitmap.Config.ARGB_8888).also { bitmap ->
        val paint = Paint().apply {
            shader = LinearGradient(0f, 0f, 640f, 400f, 0xFF8D7B68.toInt(), 0xFFC8D5DD.toInt(), Shader.TileMode.CLAMP)
        }
        Canvas(bitmap).drawRect(0f, 0f, 640f, 400f, paint)
    }

    private inline fun <reified T : Any> fake(crossinline answer: (String) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ -> answer(method.name) } as T

    companion object {
        private const val OUTPUT = "build/design-refresh-shots"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Array<Any>> = Frame.entries.map { arrayOf(it) }
    }
}
