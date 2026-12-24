package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskProjectSummary
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The one big phrase of a tile ("30 открыто", "120 открыто") is what the tile is for: it stands whole on every
 * two-column tile, in the longest locales at a large font, and its decoration gives way (the owner's phone,
 * 2026-12-21: "30 откр…" beside a full stack of folders).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskMainPhraseTest(private val case: Case) {

    /** [sheet]: the sample in "Add to home screen", a Regular box held to 1.15×; else a tile on the desk. */
    data class Case(val lang: String, val width: Int, val fontScale: Float, val sheet: Boolean = false)

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun mainPhraseIsNeverCut() {
        val all = phrases()
        assertTrue("every tile has a main phrase", Entries.indices.all { i -> all.any { it.first == i } })
        val cut = all.filter { (_, layout) -> layout.isCut() }.map { (i, layout) -> describe(i, layout) }
        assertEquals("cut main phrases, $case", emptyList<String>(), cut)
    }

    @Test
    fun projectsPhraseIsNotSmallerThanTheTilesCaptions() {
        val texts = layouts()
        Entries.indices.filter { Entries[it].kind == DeskTileKind.Projects }.forEach { i ->
            val own = texts.filter { it.first == i }.map { it.second }
            val phrase = own.first { it.isMainPhrase() }
            val caption = own.first { !it.isMainPhrase() }.lineHeightPx() / CaptionLine
            val size = phrase.lineHeightPx() / PhraseLine
            assertTrue("${describe(i, phrase)}: $size px under the caption's $caption px, $case", size >= caption - LineRounding)
        }
    }

    private fun describe(i: Int, layout: TextLayoutResult) = "${Entries[i].name}: \"${layout.layoutInput.text}\" (${layout.size.width}px)"

    /** On Projects the folders' own counts are bold too; the phrase stands before them. */
    private fun phrases() = layouts().filter { it.second.isMainPhrase() }.groupBy { it.first }.flatMap { (i, own) ->
        if (Entries[i].kind == DeskTileKind.Projects) own.take(1) else own
    }

    private fun TextLayoutResult.isMainPhrase() = layoutInput.style.fontWeight == FontWeight.Bold

    private fun TextLayoutResult.lineHeightPx() = getLineBottom(0) - getLineTop(0)

    private fun TextLayoutResult.isCut(): Boolean {
        val text = layoutInput.text.text
        val broken = (0 until lineCount - 1).any { line ->
            val end = getLineEnd(line)
            end in 1 until text.length && !text[end - 1].isWhitespace() && !text[end].isWhitespace() && text[end - 1] != '-'
        }
        return broken || hasVisualOverflow || isLineEllipsized(lineCount - 1)
    }

    private fun layouts(): List<Pair<Int, TextLayoutResult>> {
        val density = if (case.sheet) DeskDensity.Regular else DeskDensity.of(case.fontScale)
        val column = if (case.sheet) 76f else (case.width - 32 - 24) / 4f
        val unit = deskRowUnit(density)
        RuntimeEnvironment.setQualifiers("w${case.width}dp-h8000dp-port-xhdpi")
        RuntimeEnvironment.setFontScale(case.fontScale)
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(case.lang))
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        AppTheme {
                            CompositionLocalProvider(LocalReducedMotion provides true) {
                                CappedFontScale(if (case.sheet) 1.15f else Float.MAX_VALUE) {
                                    Column(Modifier.verticalScroll(rememberScrollState())) {
                                        Entries.forEachIndexed { i, entry ->
                                            val size = if (density != DeskDensity.Regular && entry.size == DeskTileSize.Small) DeskTileSize.Wide else entry.size
                                            DeskTile(
                                                DeskPackedTile(DeskPlacement(i.toLong(), entry.kind, entry.size, i), size, DeskCellRect(0, 0, size.cols, size.rows)),
                                                entry.content,
                                                DeskTileEnv(DeskFixtures.NowMorning, DeskFixtures.Tz, density, {}, DeskItemActions.Preview, 0L),
                                                Modifier
                                                    .testTag("tile_$i")
                                                    .size((column * size.cols + 8f * (size.cols - 1)).dp, unit * size.rows + DeskGutter * (size.rows - 1)),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                composeRule.waitForIdle()
                return Entries.indices.flatMap { i ->
                    composeRule.onAllNodes(hasAnyAncestor(hasTestTag("tile_$i")) and HasLayout, useUnmergedTree = true).fetchSemanticsNodes().map { node ->
                        val out = mutableListOf<TextLayoutResult>()
                        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)!!.action!!.invoke(out)
                        i to out.first()
                    }
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private class Entry(val name: String, val kind: DeskTileKind, val size: DeskTileSize, val content: DeskTileContent)

    companion object {
        /** Line height over font size: [DeskPhrase] and [deskText]. */
        private const val PhraseLine = 1.18f
        private const val CaptionLine = 1.25f

        /** Both sizes are read back from line heights, which are whole pixels: half an sp of play. */
        private const val LineRounding = 1f

        private val HasLayout = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)

        private fun today(done: Int, total: Int, left: Int, overdue: Int = 0, day: DeskHeroDay = DeskHeroDay.Today) =
            DeskTileData.Today(day, done, total, emptyList(), left, null, showFirstRunHint = false, leftCount = left, overdueCount = overdue)

        private fun list(done: Int, total: Int, overdue: Int = 0) =
            DeskTileData.Checklist(51L, "Groceries", null, done, total, emptyList(), isExample = false, overdueCount = overdue)

        private fun projects(open: Int, count: Int = 3) =
            DeskTileData.Projects(count, List(minOf(count, 3)) { DeskProjectSummary(40L + it, "Garden", if (it == 0) open else 0, total = open + 1) })

        private val Entries: List<Entry> = buildList {
            fun put(name: String, kind: DeskTileKind, data: DeskTileData) =
                kind.sizes.filter { it.cols == 2 }.forEach { add(Entry("$kind $it $name", kind, it, DeskTileContent.Ready(data))) }
            put("30 open", DeskTileKind.Projects, projects(30, count = 5))
            put("120 open", DeskTileKind.Projects, projects(120, count = 12))
            put("none", DeskTileKind.Projects, DeskTileData.Projects(0, emptyList()))
            put("left", DeskTileKind.Today, today(3, 7, 4))
            put("128 overdue", DeskTileKind.Today, today(3, 130, 127, overdue = 128))
            put("overdue", DeskTileKind.Today, today(3, 7, 4, overdue = 2))
            put("clear", DeskTileKind.Today, today(7, 7, 0))
            put("plan", DeskTileKind.Today, today(0, 0, 0))
            put("tomorrow", DeskTileKind.Today, today(0, 0, 12, day = DeskHeroDay.Tomorrow))
            put("due", DeskTileKind.NextReminder, DeskTileData.NextReminder(DeskFixtures.dentist))
            put("missed", DeskTileKind.NextReminder, DeskTileData.NextReminder(DeskFixtures.dentist.copy(missed = true)))
            put("empty", DeskTileKind.NextReminder, DeskTileData.NextReminder(null))
            put("left", DeskTileKind.Checklist, list(2, 9))
            put("overdue", DeskTileKind.Checklist, list(2, 130, overdue = 12))
            put("all done", DeskTileKind.Checklist, list(100, 100))
            put("blank", DeskTileKind.Checklist, list(0, 0))
            put("some", DeskTileKind.Progress, DeskTileData.Progress(30L, "Groceries", null, 88, 100))
            put("to go", DeskTileKind.Progress, DeskTileData.Progress(30L, "Groceries", null, 0, 100))
            put("all done", DeskTileKind.Progress, DeskTileData.Progress(30L, "Groceries", null, 100, 100))
            put("blank", DeskTileKind.Progress, DeskTileData.Progress(30L, "Groceries", null, 0, 0))
            listOf(DeskTileKind.Projects, DeskTileKind.NextReminder).forEach { kind ->
                kind.sizes.filter { it.cols == 2 }.forEach { add(Entry("$kind $it error", kind, it, DeskTileContent.Error)) }
            }
        }

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases(): List<Case> = listOf("ru", "hi").flatMap { lang ->
            listOf(360, 375).flatMap { w -> listOf(Case(lang, w, 1.3f), Case(lang, w, 1.15f)) } + Case(lang, 360, 1.3f, sheet = true)
        }
    }
}
