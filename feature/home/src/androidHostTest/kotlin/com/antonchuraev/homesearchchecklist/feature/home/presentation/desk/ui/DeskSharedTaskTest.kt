package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.classifyWindowWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskViewInput
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.buildDeskView
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The next reminder's task stands in Today and on the Next-reminder tile (FEATURE_SPEC §4.2): on the real desk,
 * from [buildDeskView], the rows drawn + "N more" add up to "N left". The frames are evidence, not goldens.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskSharedTaskTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun en_regular() = check("en", 1.0f)

    @Test
    fun en_large() = check("en", 1.3f)

    @Test
    fun ru_regular() = check("ru", 1.0f)

    @Test
    fun ru_large() = check("ru", 1.3f)

    private fun check(lang: String, fontScale: Float) {
        for (size in listOf(DeskTileSize.Large, null)) for (open in listOf(1, 4)) checkDesk(lang, fontScale, open, userToday = size)
    }

    /** [userToday] null = the brief's own Today, sized by its content. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun checkDesk(lang: String, fontScale: Float, open: Int, userToday: DeskTileSize?) {
        RuntimeEnvironment.setQualifiers("w412dp-h560dp-port-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(lang))
        val titles = Titles.getValue(lang).take(open)
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        AppTheme {
                            CompositionLocalProvider(LocalReducedMotion provides true) {
                                DeskContent(
                                    state = desk(titles, DeskDensity.of(fontScale), brief = userToday == null),
                                    onIntent = {},
                                    actions = DeskItemActions.Preview,
                                    nowMillis = DeskFixtures.NowMorning,
                                    local = DeskLocalUi(),
                                    onLocalChange = {},
                                    windowSizeClass = classifyWindowWidth(412),
                                    timeZone = DeskFixtures.Tz,
                                    skeletonDelayMillis = 0L,
                                    highlightItemId = null,
                                )
                            }
                        }
                    }
                }
                composeRule.waitForIdle()
                val name = "${lang}_fs${(fontScale * 10).toInt()}_open${open}_${if (userToday == null) "brief" else "user"}"
                composeRule.onRoot().captureRoboImage(
                    filePath = "build/ux-report/desk-shared/$name.png",
                    roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
                )
                val texts = texts()
                val rows = titles.count { it in texts }
                val more = texts.firstNotNullOfOrNull { More.getValue(lang).matchEntire(it) }?.groupValues?.get(1)?.toInt() ?: 0
                assertEquals("$name: ${texts.filter { it.isNotBlank() }}", open, rows + more)
                assertEquals("$name: the first task is on both tiles", 2, texts.count { it == titles.first() })
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun desk(titles: List<String>, density: DeskDensity, brief: Boolean): DeskScreenState.Content {
        val items = titles.mapIndexed { i, title -> ChecklistFillItem(text = title, checked = false).withReminderAt(DeskFixtures.NowMorning + (i + 1) * 45 * 60_000L) }
        val view = buildDeskView(
            DeskViewInput(
                placements = listOf(
                    DeskPlacement(1L, DeskTileKind.Today, DeskTileSize.Large, 0, briefSlot = if (brief) 0 else null),
                    DeskPlacement(2L, DeskTileKind.NextReminder, DeskTileSize.Square, 1, briefSlot = if (brief) 1 else null),
                    DeskPlacement(3L, DeskTileKind.Projects, DeskTileSize.Square, 2),
                ),
                briefEnabled = true,
                pullSettled = true,
                density = density,
                lists = listOf(
                    DeskListData(
                        Checklist(id = 1, name = "Inbox", items = emptyList(), isInbox = true),
                        ChecklistFill(id = 10, checklistId = 1, name = "default", isDefault = true, items = items),
                    ),
                ),
                completed = emptyList(),
                boundFills = emptyMap(),
                templates = emptyMap(),
                nowMillis = DeskFixtures.NowMorning,
                timeZone = DeskFixtures.Tz,
                firstTickDone = true,
                inboxTitle = "Inbox",
            ),
        )
        return DeskScreenState.Content(view.todayEpochDay, view.headline, view.pack, view.tiles, view.isEmpty, briefEnabled = true)
    }

    private fun texts(): List<String> = composeRule
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .filter { it.layoutInfo.isPlaced }
        .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
        .map { it.text }

    private companion object {
        val Titles = mapOf(
            "en" to listOf("Call the dentist", "Print tickets", "Pay the hotel", "Pack a bag"),
            "ru" to listOf("Позвонить стоматологу", "Распечатать билеты", "Оплатить отель", "Собрать сумку"),
        )
        val More = mapOf("en" to Regex("(\\d+) more"), "ru" to Regex("ещё (\\d+)"))
    }
}
