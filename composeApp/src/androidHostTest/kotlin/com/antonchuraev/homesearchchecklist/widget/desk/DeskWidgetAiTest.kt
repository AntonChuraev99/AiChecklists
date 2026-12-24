package com.antonchuraev.homesearchchecklist.widget.desk

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAccent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDrawing
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiMeasure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPeriod
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSheetData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSource
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiTarget
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser
import java.lang.reflect.Proxy
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The own widget on the phone: what it stores, whose list it counts, how it follows its tile, and what it says. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class DeskWidgetAiTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val systemZone = java.util.TimeZone.getDefault()

    @Before
    fun setUp() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
        moment(NOW)
    }

    @After
    fun tearDown() {
        java.util.TimeZone.setDefault(systemZone)
        moment(System.currentTimeMillis())
        DeskWidgetMoment.clock = System::currentTimeMillis
    }

    private fun moment(millis: Long) {
        DeskWidgetMoment.clock = { millis }
        DeskWidgetMoment.renew()
    }

    // ─── Stored spec ─────────────────────────────────────────────────────────

    @Test
    fun aRecipeSurvivesStoring() {
        val recipes = listOf(
            recipe(DeskAiMeasure.Done, title = "50 | books: 100%, \"дня\"\n", goal = 50, period = DeskAiPeriod.Year, tileObject = DeskAiObject.Shelf),
            recipe(DeskAiMeasure.Countdown, target = DeskAiTarget.Item("item|1")),
            recipe(DeskAiMeasure.Countdown, target = DeskAiTarget.NextDue, source = DeskAiSource.AllLists),
        )
        recipes.forEach { recipe ->
            val spec = DeskExportSpec(DeskTileKind.AiWidget, DeskTileSize.Large, DeskTileBinding.Checklist(3L, 4L), sourceTileId = 9L, recipe = recipe)
            val raw = DeskWidgetSpecCodec.encode(spec)
            assertTrue(raw.startsWith("v2|"), raw)
            assertEquals(spec, DeskWidgetSpecCodec.decode(raw))
        }
    }

    @Test
    fun widgetsPlacedBeforeStillDecode() {
        val old = "v1|Progress|Square|list|3|4|9"
        val spec = DeskExportSpec(DeskTileKind.Progress, DeskTileSize.Square, DeskTileBinding.Checklist(3L, 4L), sourceTileId = 9L)
        assertEquals(spec, DeskWidgetSpecCodec.decode(old))
        assertEquals(old, DeskWidgetSpecCodec.encode(spec), "a widget without a recipe is stored as before")
    }

    @Test
    fun aNewerRecipeKeepsTheWidgetAndAsksToUpdate() = runBlocking {
        val json = java.net.URLEncoder.encode("""{"ai":{"v":99,"id":"r","title":"Trip","measure":"orbit"}}""", "UTF-8")
        val spec = DeskWidgetSpecCodec.decode("v2|AiWidget|Square|none||||$json")
        assertEquals(DeskExportSpec(DeskTileKind.AiWidget, DeskTileSize.Square, DeskTileBinding.None, sourceTileId = null, recipe = null), spec)
        assertEquals(DeskWidgetTarget.Global, resolveDeskWidgetTarget(spec, lookup()), "Global with no data is drawn as Update Gisti")
        assertNull(DeskWidgetSpecCodec.decode("v2|AiWidget|Square|none|||"), "a v2 line without its recipe is broken")
        assertNull(DeskWidgetSpecCodec.decode("v1|AiWidget|Square|none||||$json"))
    }

    // ─── Whose list ──────────────────────────────────────────────────────────

    @Test
    fun theListOfAnOwnWidgetIsResolvedLikeAnyOther() = runBlocking {
        val recipe = recipe(DeskAiMeasure.Progress)
        fun spec(binding: DeskTileBinding, of: DeskAiRecipe = recipe) = DeskExportSpec(DeskTileKind.AiWidget, DeskTileSize.Square, binding, null, of)
        assertEquals(DeskWidgetTarget.Ai(recipe, DeskTileBinding.Checklist(1L, 12L)), resolveDeskWidgetTarget(spec(DeskTileBinding.Checklist(1L, 12L)), lookup()))
        assertEquals(DeskWidgetTarget.Ai(recipe, DeskTileBinding.Checklist(1L)), resolveDeskWidgetTarget(spec(DeskTileBinding.Checklist(1L, 77L)), lookup()), "a deleted fill gives way to the default one")
        assertIs<DeskWidgetTarget.Removed>(resolveDeskWidgetTarget(spec(DeskTileBinding.Checklist(5L)), lookup()))
        assertEquals(DeskWidgetTarget.NeedsChoice, resolveDeskWidgetTarget(spec(DeskTileBinding.None), lookup()))
        val all = recipe(DeskAiMeasure.Left, source = DeskAiSource.AllLists)
        assertEquals(DeskWidgetTarget.Ai(all, DeskTileBinding.None), resolveDeskWidgetTarget(spec(DeskTileBinding.None, all), lookup()))
        assertNull(effectiveDeskSpec(null, DeskTileKind.AiWidget), "without a recipe there is nothing to show by default")
    }

    // ─── Following the tile ──────────────────────────────────────────────────

    @Test
    fun aChangedTileIsFoundByItsRecipeId() {
        val was = recipe(DeskAiMeasure.Done, title = "Books")
        val now = was.copy(title = "Books this year", accent = DeskAiAccent.Pink)
        val placed = DeskExportSpec(DeskTileKind.AiWidget, DeskTileSize.Square, DeskTileBinding.Checklist(1L), sourceTileId = 5L, recipe = was)
        val stranger = tile(5L, was.copy(id = "other"), DeskTileBinding.Checklist(2L))
        val changed = tile(8L, now, DeskTileBinding.Checklist(2L))

        assertEquals(placed.copy(binding = DeskTileBinding.Checklist(2L), sourceTileId = 8L, recipe = now), updatedDeskSpec(placed, listOf(stranger, changed)))
        assertNull(updatedDeskSpec(placed, listOf(stranger)), "its tile was removed: the widget goes on with its own copy")
        assertNull(updatedDeskSpec(placed, listOf(tile(8L, was, DeskTileBinding.Checklist(2L)))), "a list chosen on the phone stays chosen")
        assertNull(updatedDeskSpec(placed, listOf(tile(5L, null, DeskTileBinding.None))), "a recipe this build cannot read is not taken")
    }

    @Test
    fun anUnreadableWidgetIsFoundByItsTile() {
        val placed = DeskExportSpec(DeskTileKind.AiWidget, DeskTileSize.Square, DeskTileBinding.None, sourceTileId = 5L, recipe = null)
        val read = recipe(DeskAiMeasure.Done)
        assertEquals(read, updatedDeskSpec(placed, listOf(tile(5L, read, DeskTileBinding.None)))?.recipe)
        assertNull(updatedDeskSpec(placed, listOf(tile(6L, read, DeskTileBinding.None))))
        assertNull(updatedDeskSpec(placed.copy(sourceTileId = null), listOf(tile(6L, read, DeskTileBinding.None))))
    }

    @Test
    fun anotherListOnTheTileReachesTheWidget() {
        val left = recipe(DeskAiMeasure.Left)
        val placed = DeskExportSpec(DeskTileKind.AiWidget, DeskTileSize.Square, LIST_A, sourceTileId = 5L, recipe = left)
        val rebound = listOf(tile(5L, left, LIST_B))

        assertEquals(LIST_B, updatedDeskSpec(placed, rebound, taken = LIST_A)?.binding, "Choose list on the tile changes the binding only")
        assertNull(updatedDeskSpec(placed.copy(binding = LIST_B), rebound, taken = LIST_B), "nothing new")
        val waiting = listOf(tile(5L, left, DeskTileBinding.PendingChecklist("cloud")))
        assertNull(updatedDeskSpec(placed, waiting, taken = LIST_A), "a synced tile whose list is not here yet has not chosen another")
    }

    @Test
    fun aListChosenOnThePhoneHoldsUntilTheTileChanges() {
        val left = recipe(DeskAiMeasure.Left)
        val chosen = DeskExportSpec(DeskTileKind.AiWidget, DeskTileSize.Square, LIST_C, sourceTileId = 5L, recipe = left)

        assertNull(updatedDeskSpec(chosen, listOf(tile(5L, left, LIST_A)), taken = LIST_A), "the tile still has the deleted list")
        assertEquals(LIST_B, updatedDeskSpec(chosen, listOf(tile(5L, left, LIST_B)), taken = LIST_A)?.binding)
    }

    /** Through the widget's stored state: placed from the desk, its list deleted, another one chosen for the tile. */
    @Test
    fun aRepairedTileRepairsItsWidget() = runBlocking {
        val left = recipe(DeskAiMeasure.Left)
        val id = place(71)
        // List 5 is not in the database.
        writeDeskSpec(context, id, DeskExportSpec(DeskTileKind.AiWidget, DeskTileSize.Square, DeskTileBinding.Checklist(5L), 5L, left), fromTile = true)
        assertFalse(followTile(context, id, listOf(tile(5L, left, DeskTileBinding.Checklist(5L)))))
        assertIs<DeskWidgetTarget.Removed>(resolveDeskWidgetTarget(stored(id), lookup()))

        assertTrue(followTile(context, id, listOf(tile(5L, left, LIST_A))), "the widget must be redrawn")
        assertEquals(DeskWidgetTarget.Ai(left, LIST_A), resolveDeskWidgetTarget(stored(id), lookup()))

        // Now a choice on the phone, which the tile does not know of.
        writeDeskSpec(context, id, stored(id).copy(binding = LIST_C))
        assertFalse(followTile(context, id, listOf(tile(5L, left, LIST_A))))
        assertEquals(LIST_C, stored(id).binding)
        assertTrue(followTile(context, id, listOf(tile(5L, left, LIST_B))))
        assertEquals(LIST_B, stored(id).binding)
    }

    /** Whether its list was chosen on the phone is not known, so it stays; the tile's next change is seen. */
    @Test
    fun aWidgetPlacedByAnOlderBuildKeepsItsListAtFirst() = runBlocking {
        val left = recipe(DeskAiMeasure.Left)
        val id = place(72)
        writeDeskSpec(context, id, DeskExportSpec(DeskTileKind.AiWidget, DeskTileSize.Square, LIST_C, 5L, left))

        assertFalse(followTile(context, id, listOf(tile(5L, left, LIST_A))))
        assertEquals(LIST_C, stored(id).binding)
        assertTrue(followTile(context, id, listOf(tile(5L, left, LIST_B))))
        assertEquals(LIST_B, stored(id).binding)
    }

    // ─── Data ────────────────────────────────────────────────────────────────

    @Test
    fun ticksOfEveryFillCountFromTheStartOfThePeriod() = runBlocking {
        val week = recipe(DeskAiMeasure.Done, period = DeskAiPeriod.Week)
        val data = load(week, DeskTileBinding.Checklist(1L))
        assertEquals(listOf(MONDAY), asked, "read from the start of the week, not of the day")
        // One in the default fill, one in the named fill; the tick of another list is not this widget's.
        assertEquals(2, ready(data, NOW).number)
    }

    @Test
    fun aNewWeekStartsFromNothing() = runBlocking {
        val week = recipe(DeskAiMeasure.Done, period = DeskAiPeriod.Week)
        val next = NOW + 7 * DAY_MILLIS
        moment(next)
        assertEquals(0, ready(load(week, DeskTileBinding.Checklist(1L)), next).number)
        assertEquals(listOf(MONDAY + 7 * DAY_MILLIS), asked)
        // Data of last week, still on the screen when the week turns.
        moment(NOW)
        assertEquals(0, ready(load(week, DeskTileBinding.Checklist(1L)), next).number)
    }

    @Test
    fun aNamedFillIsCountedInsteadOfTheDefaultOne() = runBlocking {
        val progress = recipe(DeskAiMeasure.Progress)
        val whole = ready(load(progress, DeskTileBinding.Checklist(1L)), NOW)
        val named = ready(load(progress, DeskTileBinding.Checklist(1L, 12L)), NOW)
        assertEquals(1 to 3, whole.number to whole.total)
        assertEquals(1 to 2, named.number to named.total)
        assertEquals(emptyList(), asked, "progress reads no ticks")
    }

    @Test
    fun aCountdownFindsItsTaskInAnotherList() = runBlocking {
        val data = load(recipe(DeskAiMeasure.Countdown, target = DeskAiTarget.Item(flight.id)), DeskTileBinding.Checklist(1L))
        assertEquals(11, ready(data, NOW).number)
        assertEquals(10, ready(data, NOW + DAY_MILLIS).number, "the same data is another number tomorrow")
        val lost = load(recipe(DeskAiMeasure.Countdown, target = DeskAiTarget.Item("no such")), DeskTileBinding.Checklist(1L))
        assertEquals(DeskAiContent.TargetGone, lost.content(NOW, TimeZone.UTC))
    }

    // ─── Words ───────────────────────────────────────────────────────────────

    @Test
    fun thePhraseSaysWhatTheTileSays() {
        fun said(measure: DeskAiMeasure, content: DeskAiContent.Ready, tileObject: DeskAiObject = measure.defaultObject, day: String? = null) =
            aiPhrase(context, recipe(measure, tileObject = tileObject), content, day)

        assertEquals(listOf("11 days", "11"), said(DeskAiMeasure.Countdown, content(11), day = "Jan 1"))
        assertEquals(listOf("1 day", "1"), said(DeskAiMeasure.Countdown, content(1)))
        assertEquals(listOf("Today"), said(DeskAiMeasure.Countdown, content(0)))
        assertEquals(listOf("2 days ago", "Dec 19"), said(DeskAiMeasure.Countdown, content(-2), day = "Dec 19"))
        assertEquals(listOf("Done"), said(DeskAiMeasure.Countdown, content(3).copy(isComplete = true)))
        assertEquals(listOf("14 books", "14"), said(DeskAiMeasure.Done, content(14), DeskAiObject.Shelf))
        assertEquals(listOf("14 done", "14"), said(DeskAiMeasure.Done, content(14)))
        assertEquals("3/50", said(DeskAiMeasure.Done, content(3).copy(goal = 50)).last())
        assertEquals("0/50", said(DeskAiMeasure.Done, content(0).copy(goal = 50)).last())
        assertEquals(listOf("None yet"), said(DeskAiMeasure.Done, content(0)))
        assertEquals("4/9", said(DeskAiMeasure.Progress, content(4).copy(total = 9)).last())
        assertEquals(context.getString(R.string.desk_widget_all_done, 9), said(DeskAiMeasure.Progress, content(9).copy(total = 9, isComplete = true)).first())
        assertEquals(listOf("6 to buy", "6"), said(DeskAiMeasure.Left, content(6)))
        assertEquals(listOf(context.getString(R.string.desk_widget_phrase_left, 6), "6"), said(DeskAiMeasure.Left, content(6), DeskAiObject.Jar))
        assertEquals(listOf(context.getString(R.string.desk_widget_all_clear)), said(DeskAiMeasure.Left, content(0).copy(isComplete = true)))
        assertEquals(listOf("5 days", "5"), said(DeskAiMeasure.ActiveDays, content(5)))
        assertEquals(listOf("None yet"), said(DeskAiMeasure.ActiveDays, content(0)))
        assertEquals(listOf("None yet"), said(DeskAiMeasure.Progress, content(0).copy(total = 0, sourceIsEmpty = true)), "an empty list is not all done")
    }

    @Test
    @Config(qualifiers = "ru")
    fun russianNumbersTakeTheirForms() {
        fun days(n: Int) = aiPhrase(context, recipe(DeskAiMeasure.ActiveDays), content(n), null).first()
        assertEquals(listOf("1 день", "3 дня", "11 дней", "21 день"), listOf(1, 3, 11, 21).map(::days))
    }

    // ─── Provider ────────────────────────────────────────────────────────────

    /** It has a receiver, wakes up at midnight, and is not offered in the launcher's own list: the feature is behind a flag. */
    @Test
    fun itIsPlacedFromTheDeskOnly() {
        assertTrue(DeskWidgetKinds.hasReceiver(DeskTileKind.AiWidget))
        assertTrue(DeskTileKind.AiWidget in DeskWidgetAlarm.DATED)
        val parser = context.resources.getXml(R.xml.desk_widget_ai_info)
        while (parser.eventType != XmlPullParser.START_TAG) parser.next()
        fun attribute(name: String) = parser.getAttributeIntValue("http://schemas.android.com/apk/res/android", name, 0)
        assertEquals(2 to 2, attribute("targetCellWidth") to attribute("targetCellHeight"))
        assertTrue(attribute("widgetFeatures") and HIDE_FROM_PICKER != 0)
    }

    // ─── Fixture ─────────────────────────────────────────────────────────────

    private val asked = mutableListOf<Long>()

    private suspend fun load(recipe: DeskAiRecipe, binding: DeskTileBinding): DeskWidgetData.Ai {
        asked.clear()
        val ticks = object : CompletedItemsRepository {
            override fun observeItemsCompletedSince(sinceMillis: Long): Flow<List<CompletedFillItem>> {
                asked += sinceMillis
                return flowOf(completed.filter { it.completedAt >= sinceMillis })
            }
        }
        return WidgetRepository(checklistDao, fillDao, noReminders, ticks).observeAiData(recipe, binding).first()
    }

    private fun ready(data: DeskWidgetData.Ai, now: Long) = assertIs<DeskAiContent.Ready>(data.content(now, TimeZone.UTC))

    private fun lookup() = object : DeskWidgetBindingLookup {
        override suspend fun checklistExists(checklistId: Long) = checklistId == 1L
        override suspend fun fillBelongsTo(fillId: Long, checklistId: Long) = fillId == 12L && checklistId == 1L
        override suspend fun checklistIdByCloudId(cloudId: String): Long? = null
        override suspend fun fillIdByCloudId(cloudId: String): Long? = null
    }

    /** Its own [appWidgetId] for every test: Glance keeps the state files open between them. */
    private fun place(appWidgetId: Int): GlanceId {
        val provider = ComponentName(context, DeskWidgetKinds.receiverFor(DeskTileKind.AiWidget))
        Shadows.shadowOf(AppWidgetManager.getInstance(context)).addBoundWidget(appWidgetId, AppWidgetProviderInfo().apply { this.provider = provider })
        return GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
    }

    private suspend fun stored(id: GlanceId): DeskExportSpec =
        checkNotNull(DeskWidgetSpecCodec.decode(DeskGlanceWidget().getAppWidgetState<Preferences>(context, id)[DeskGlanceWidget.SPEC_KEY]))

    private fun tile(id: Long, recipe: DeskAiRecipe?, binding: DeskTileBinding) =
        DeskPlacement(id, DeskTileKind.AiWidget, DeskTileSize.Square, order = 0, binding = binding, recipe = recipe)

    private fun content(number: Int) = DeskAiContent.Ready(number, DeskAiDrawing(number.coerceAtLeast(0)), DeskAiSheetData.Rows(emptyList()))

    private fun recipe(
        measure: DeskAiMeasure,
        title: String = "Title",
        source: DeskAiSource = DeskAiSource.List,
        period: DeskAiPeriod = DeskAiPeriod.Any,
        goal: Int? = null,
        target: DeskAiTarget? = null,
        tileObject: DeskAiObject = measure.defaultObject,
    ) = DeskAiRecipe(id = "w_1", title = title, measure = measure, accent = DeskAiAccent.Blue, tileObject = tileObject, source = source, period = period, goal = goal, target = target)

    private companion object {
        /** `AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER`. */
        const val HIDE_FROM_PICKER = 2

        val LIST_A = DeskTileBinding.Checklist(1L)
        val LIST_B = DeskTileBinding.Checklist(2L)
        val LIST_C = DeskTileBinding.Checklist(3L)

        const val NOW = DeskWidgetRenderTest.NOW
        const val HOUR = 3_600_000L

        /** 2026-12-21, the Monday [NOW] is on. */
        const val MONDAY = 20_808L * 24 * HOUR

        private fun open(text: String) = ChecklistFillItem(text = text, checked = false)
        val milk = open("Milk").withChecked(true, NOW - HOUR)
        val soap = open("Soap").withChecked(true, NOW - 2 * HOUR)
        val flight = open("Flight").withReminderAt(MONDAY + 11 * 24 * HOUR + 9 * HOUR)
        val packed = open("Socks").withChecked(true, NOW - 3 * HOUR)

        val lists = listOf("Shopping", "Trip").mapIndexed { i, name -> ChecklistEntity(id = 1L + i, name = name, items = emptyList()) }
        val fills = listOf(
            fill(11L, 1L, true, listOf(milk, open("Eggs"), open("Bread"))),
            fill(12L, 1L, false, listOf(soap, open("Shampoo"))),
            fill(21L, 2L, true, listOf(flight, packed)),
        )
        val completed = listOf(
            CompletedFillItem(1L, 11L, true, milk, NOW - HOUR),
            CompletedFillItem(1L, 12L, false, soap, NOW - 2 * HOUR),
            CompletedFillItem(2L, 21L, true, packed, NOW - 3 * HOUR),
        )

        private fun fill(id: Long, checklistId: Long, isDefault: Boolean, items: List<ChecklistFillItem>) =
            ChecklistFillEntity(id = id, checklistId = checklistId, name = "fill $id", coverImagePath = null, items = items, createdAt = 0L, isDefault = isDefault)

        val checklistDao = dao<ChecklistDao> { method, _ ->
            when (method) {
                "observeChecklists" -> flowOf(lists)
                else -> error("ChecklistDao.$method")
            }
        }
        val fillDao = dao<ChecklistFillDao> { method, id ->
            when (method) {
                "observeAllDefaultFills" -> flowOf(fills.filter { it.isDefault })
                "observeFillsByChecklistId" -> flowOf(fills.filter { it.checklistId == id })
                else -> error("ChecklistFillDao.$method")
            }
        }
        val noReminders = dao<ChecklistReminderScheduler> { method, _ -> error("ChecklistReminderScheduler.$method") }

        private inline fun <reified T> dao(crossinline answer: (String, Any?) -> Any?): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> answer(method.name, args?.firstOrNull()) } as T
    }
}
