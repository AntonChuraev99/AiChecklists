package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Density
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatMessage
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatRole
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatContent
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatScreenState
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatStartActions
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatStartSummary
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatHeader
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatHeaderNavigation
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The full-height chat page of [V2ChatDockOverlay] (design refresh 2026-12-24 §3): one motion up, one
 * motion down, each reported to the host once.
 *
 * Real: the overlay, ChatHeader, ChatContent. Fake: the host flags App.kt keeps, and the ViewModel.
 *
 *   ./gradlew :composeApp:recordRoborazziAndroidHostTest --tests "*V2ChatPageTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2ChatPageTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLocale: Locale = Locale.getDefault()

    @After
    fun restore() = Locale.setDefault(defaultLocale)

    private var visible by mutableStateOf(true)
    private val log = mutableListOf<String>()
    private val startState = ChatScreenState(creditBalance = 80, start = ChatStartSummary(leftToday = 5, undated = 3))
    private var pageState = startState
    private var aboutListName: String? = null

    @Test
    fun chevron_closesStraightToTheScreenUnderneath() {
        mount("w360dp-h780dp")
        settle()
        assertEquals("the opening is reported once", listOf("open"), log)

        composeTestRule.onNodeWithTag("chat_collapse").performClick()
        settle()
        assertEquals(listOf("open", "closing", "dismiss", "closed"), log)
        assertFalse(visible)
    }

    @Test
    fun back_closesInOneStep() {
        mount("w360dp-h780dp")
        settle()
        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
        assertEquals(listOf("open", "closing", "dismiss", "closed"), log)
    }

    @Test
    fun swipeDownOnHeader_closes() {
        mount("w360dp-h780dp")
        settle()
        composeTestRule.onNodeWithTag("page_header").performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 500f, durationMillis = 200)
        }
        settle()
        assertEquals(listOf("open", "closing", "dismiss", "closed"), log)
    }

    /** A small pull that is let go returns the page and tells the host nothing. */
    @Test
    fun shortPullOnHeader_returns() {
        mount("w360dp-h780dp")
        settle()
        composeTestRule.onNodeWithTag("page_header").performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 60f, durationMillis = 1_500)
        }
        settle()
        assertEquals(listOf("open"), log)
    }

    // ── Frames ───────────────────────────────────────────────────────────────

    @Test
    fun page_360x780_bars() {
        mount("w360dp-h780dp")
        insets(ime = 0)
        settle()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun page_360x780_keyboard_dark() {
        mount("w360dp-h780dp", dark = true)
        insets(ime = 300)
        settle()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun page_320x640_keyboard_ru_fontScale13() {
        mount("ru-rRU-w320dp-h640dp", locale = Locale("ru", "RU"), fontScale = 1.3f)
        insets(ime = 260)
        settle()
        composeTestRule.onRoot().captureRoboImage()
    }

    /** Halfway up: one opaque page on its way, no half-height dock. */
    @Test
    fun page_360x780_opening() {
        mount("w360dp-h780dp")
        composeTestRule.mainClock.advanceTimeBy(64)
        composeTestRule.onRoot().captureRoboImage()
    }

    // The list the chat is about: one quiet line above the composer, on the start and in a conversation.

    @Test
    fun page_360x780_aboutList_start() = aboutListFrame("w360dp-h780dp", "Groceries", startState)

    @Test
    fun page_360x780_aboutList_conversation() =
        aboutListFrame("w360dp-h780dp", "Groceries", conversation("What am I missing?", "Milk and bread are not on the list yet."))

    @Test
    fun page_320x640_aboutList_start_ru_fontScale13() = aboutListFrame(
        "ru-rRU-w320dp-h640dp", LONG_NAME_RU, startState, Locale("ru", "RU"), fontScale = 1.3f,
    )

    @Test
    fun page_320x640_aboutList_conversation_ru_fontScale13() = aboutListFrame(
        "ru-rRU-w320dp-h640dp",
        LONG_NAME_RU,
        conversation("Чего не хватает?", "В списке пока нет зарядки и аптечки."),
        Locale("ru", "RU"),
        fontScale = 1.3f,
    )

    private fun aboutListFrame(
        qualifiers: String,
        name: String,
        state: ChatScreenState,
        locale: Locale = Locale.ENGLISH,
        fontScale: Float = 1f,
    ) {
        aboutListName = name
        pageState = state
        mount(qualifiers, locale = locale, fontScale = fontScale)
        insets(ime = 0)
        settle()
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun conversation(question: String, answer: String) = ChatScreenState(
        creditBalance = 80,
        messages = listOf(
            ChatMessage(id = "u1", role = ChatRole.User, content = question, timestamp = 0L),
            ChatMessage(id = "a1", role = ChatRole.Assistant, content = answer, timestamp = 0L),
        ),
    )

    private fun settle() = composeTestRule.mainClock.advanceTimeBy(1_000)

    /** Status bar 24dp, gesture bar 24dp, keyboard [ime] (density 1). */
    private fun insets(ime: Int) {
        composeTestRule.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(
                composeTestRule.activity.window.decorView,
                WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 24, 0, 0))
                    .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 24))
                    .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, ime))
                    .setVisible(WindowInsetsCompat.Type.ime(), ime > 0)
                    .build(),
            )
        }
    }

    private fun mount(
        qualifiers: String,
        dark: Boolean = false,
        locale: Locale = Locale.ENGLISH,
        fontScale: Float = 1f,
    ) {
        Locale.setDefault(locale)
        RuntimeEnvironment.setQualifiers(qualifiers)
        composeTestRule.runOnUiThread {
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(composeTestRule.activity.window, false)
        }
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                AppTheme(darkTheme = dark) {
                    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                        Text("Screen underneath")
                    }
                    V2ChatDockOverlay(
                        visible = visible,
                        onDismissRequest = {
                            log += "dismiss"
                            visible = false
                        },
                        onExpandedChanged = { log += if (it) "open" else "closed" },
                        onClosingChanged = { log += if (it) "closing" else "rescued" },
                        pageContent = { onClose, headerDrag -> Page(onClose, headerDrag) },
                    )
                }
            }
        }
    }

    @Composable
    private fun Page(onClose: () -> Unit, headerDrag: Modifier) {
        Column(Modifier.fillMaxSize()) {
            ChatHeader(
                navigation = ChatHeaderNavigation.Collapse,
                onNavigationClick = onClose,
                creditBalance = 80,
                onCreditsClick = {},
                onSettingsClick = {},
                modifier = headerDrag.testTag("page_header"),
            )
            ChatContent(
                state = pageState,
                onIntent = {},
                listState = rememberLazyListState(),
                recordingDurationMs = 0L,
                isDragCancel = false,
                onDragCancelChanged = {},
                onAttachmentSourceSheet = {},
                onPhotoClick = {},
                onVoiceRecordingStarted = null,
                onVoiceRecordingStopped = null,
                onVoiceRecordingCancelled = null,
                onCallClick = {},
                // As in App.kt: triage is offered over the Inbox only, never in a chat about a list.
                startActions = ChatStartActions(
                    onPhoto = {},
                    onNewList = {},
                    onTriageInbox = if (aboutListName == null) ({}) else null,
                ),
                aboutListName = aboutListName,
                modifier = Modifier.weight(1f),
            )
        }
    }

    private companion object {
        const val LONG_NAME_RU = "Собрать вещи в поездку к родителям на новогодние праздники"
    }
}
