package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskOpKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskSnackbar
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderScene
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/** What the hint's row reports, and how it lives beside a snackbar, a rotation and a wide window. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w412dp-h915dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeHintRowTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val scene = HomeHeaderScene()
    private val defaultLocale = Locale.getDefault()
    private val events = mutableListOf<HomeHintEvent>()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.ENGLISH)
        scene.startKoinStubs()
        scene.host.onHint = { events += it }
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        stopKoin()
    }

    private fun change(block: () -> Unit) {
        rule.runOnUiThread(block)
        rule.waitForIdle()
    }

    private fun showOnDesk(id: HomeHintId) {
        scene.pane = HomeHeaderScene.DESK
        rule.setContent { scene.OverPlate() }
        change { scene.host.hint = HomeHintUi(id, HomeView.Desk, showId = 7L) }
    }

    private fun announced() = rule.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion) and hasAnyAncestor(hasTestTag(HOME_HINT_TAG)),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().size

    @Test
    fun button_and_close_report() {
        showOnDesk(HomeHintId.Add)
        assertEquals(listOf<HomeHintEvent>(HomeHintEvent.OnScreen(true)), events)
        rule.onNodeWithText("Choose").performClick()
        rule.onNodeWithContentDescription("Hide this hint").performClick()
        assertEquals(listOf(HomeHintEvent.OnScreen(true), HomeHintEvent.Action, HomeHintEvent.Dismiss), events)

        change { scene.host.hint = null }
        rule.onNodeWithTag(HOME_HINT_TAG).assertDoesNotExist()
        assertEquals(HomeHintEvent.OnScreen(false), events.last())
    }

    @Test
    fun snackbar_takesThePlace_andGivesItBack_withoutSayingItAgain() {
        showOnDesk(HomeHintId.Phone)
        assertEquals(1, announced())

        val desk = scene.desk as DeskScreenState.Content
        change { scene.desk = desk.copy(snackbar = DeskSnackbar(opId = 1, kind = DeskOpKind.Remove, subject = "Projects")) }
        rule.onNodeWithTag(HOME_HINT_TAG).assertDoesNotExist()
        shoot("snackbar")

        change { scene.desk = desk }
        rule.onNodeWithTag(HOME_HINT_TAG).assertExists()
        assertEquals(0, announced())
        assertEquals(listOf(true, false, true).map { HomeHintEvent.OnScreen(it) }, events)
        shoot("after_snackbar")
    }

    @Test
    fun rotation_keepsTheRow_andSaysNothing() {
        scene.pane = HomeHeaderScene.DESK
        val restoration = StateRestorationTester(rule)
        restoration.setContent { scene.OverPlate() }
        change { scene.host.hint = HomeHintUi(HomeHintId.Phone, HomeView.Desk, showId = 7L) }
        assertEquals(1, announced())

        restoration.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        rule.onNodeWithTag(HOME_HINT_TAG).assertExists()
        assertEquals(0, announced())
    }

    @Test
    fun hintOfTheOtherView_isNotDrawn() {
        rule.setContent { scene.OverPlate() }
        change { scene.host.hint = HomeHintUi(HomeHintId.Add, HomeView.Desk, showId = 7L) }
        rule.onNodeWithTag(HOME_HINT_TAG).assertDoesNotExist()
        assertEquals(emptyList<HomeHintEvent>(), events)
    }

    @Test
    fun pinOffer_isTheSameCard() {
        scene.pane = HomeHeaderScene.DESK
        scene.desk = HomeHeaderScene.deskContent().copy(pinOffer = true)
        rule.setContent { scene.OverPlate() }
        rule.waitForIdle()
        rule.onNodeWithTag(HOME_HINT_TAG).assertExists()
        rule.onNodeWithText("Put Today on your phone screen?").assertExists()
        shoot("pin_offer")
    }

    @Test
    @Config(qualifiers = "en-w800dp-h915dp-port-xhdpi")
    fun wideWindow_theRowIsAsWideAsThePage() {
        scene.widthDp = 780
        rule.setContent { scene.OverPlate() }
        change { scene.host.hint = HomeHintUi(HomeHintId.Switch, HomeView.Inbox, showId = 1L) }
        assertCentred(width = 688f)
        shoot("wide_list")
        change {
            scene.host.hint = null
            scene.pane = HomeHeaderScene.DESK
        }
        change { scene.host.hint = HomeHintUi(HomeHintId.Add, HomeView.Desk, showId = 2L) }
        assertCentred(width = 560f)
        shoot("wide_desk")
    }

    private fun assertCentred(width: Float) {
        val dp = rule.density.density
        val row = rule.onNodeWithTag(HOME_HINT_TAG).fetchSemanticsNode().boundsInRoot
        val page = rule.onNodeWithTag(HomeHeaderScene.TAG).fetchSemanticsNode().boundsInRoot
        assertEquals(width, row.width / dp, 1f)
        assertEquals(page.center.x, row.center.x, 2f)
    }

    private fun shoot(name: String) {
        val file = File("build/ux-report/home-hints/$name.png").apply { parentFile!!.mkdirs() }
        val frame = rule.onNodeWithTag(STAGE).captureToImage().asAndroidBitmap()
        file.outputStream().use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
