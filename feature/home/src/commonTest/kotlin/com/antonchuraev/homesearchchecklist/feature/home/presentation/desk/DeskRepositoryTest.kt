package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskStateEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskTileEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAccent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiMeasure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPeriod
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The desk's layout store over `desk_tile` / `desk_state` (FEATURE_SPEC §5.1, §5.3, §7): an edit
 * keeps each row's `tile_key` + `raw_json`, an unknown-kind row survives, the seed is written once and
 * marked untouched, and Undo restores the raw rows as a new edit.
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskRepositoryTest"
 */
class DeskRepositoryTest {

    private val dao = FakeDeskDao()
    private var clock = 1_000L
    private val repo = DeskRepository(
        deskDao = dao,
        transactionRunner = ChecklistTransactionRunner { block -> block() },
        pullSettled = flowOf(false),
        logger = RecordingLogger(),
        clock = { clock },
    )

    @Test
    fun seed_writesOnce_untouched_pendingUpload() = runTest {
        val ready = listOf(DeskTileKind.Projects, DeskTileKind.WeekAhead).map { it to DeskTileBinding.None }
        assertTrue(repo.seedIfEmpty(seedLayout(listOf(DeskBriefPick(DeskTileKind.Today)), ready = ready)))
        val first = dao.tiles.value

        assertFalse(repo.seedIfEmpty(seedLayout(listOf(DeskBriefPick(DeskTileKind.Today)))), "a second seed never overwrites")
        assertEquals(first, dao.tiles.value)
        assertEquals(false, dao.state.value?.editedSinceSeed)
        assertEquals(SyncStatus.PENDING_UPLOAD.value, dao.state.value?.syncStatus)
        assertEquals(listOf(DeskTileKind.Today, DeskTileKind.QuickCapture, DeskTileKind.Projects, DeskTileKind.WeekAhead), repo.observeLayout().first().placements.map { it.kind })
    }

    @Test
    fun edit_keepsTileKeyAndRawJson_keepsUnknownKindRows_bumpsState() = runTest {
        dao.insertTiles(
            listOf(
                DeskTileEntity(tileKey = "t_today", kind = "Today", size = "Large", rawJson = """{"id":"t_today","accent":"blue"}""", position = 0, createdAt = 1),
                DeskTileEntity(tileKey = "t_future", kind = "FutureKind", size = "Large", rawJson = """{"id":"t_future","kind":"FutureKind"}""", position = 1, createdAt = 1),
            ),
        )
        dao.upsertState(DeskStateEntity(updatedAt = 500, syncStatus = SyncStatus.SYNCED.value, editedSinceSeed = false))
        val layout = repo.observeLayout().first()
        assertEquals(listOf(DeskTileKind.Today), layout.placements.map { it.kind }, "the unknown kind is not rendered")

        clock = 2_000L
        repo.applyPlacements(resizeTile(layout.placements, layout.placements.single().id, DeskTileSize.Wide))

        val rows = dao.getTiles()
        assertEquals(listOf("t_today", "t_future"), rows.map { it.tileKey })
        assertEquals("Wide", rows[0].size)
        assertEquals("""{"id":"t_today","accent":"blue"}""", rows[0].rawJson, "unknown fields ride on raw_json to the next push")
        assertEquals("""{"id":"t_future","kind":"FutureKind"}""", rows[1].rawJson, "a newer build's tile is never touched")
        val state = dao.state.value!!
        assertEquals(2_000L, state.updatedAt)
        assertEquals(SyncStatus.PENDING_UPLOAD.value, state.syncStatus)
        assertTrue(state.editedSinceSeed)
    }

    /** ai-widget FEATURE_SPEC §4.1: the recipe is stored under `ai` in `raw_json`; other ops leave it alone. */
    @Test
    fun aiRecipe_isStoredWithItsTile_andOnlyItsOwnChangeRewritesIt() = runTest {
        repo.seedIfEmpty(seedLayout(listOf(DeskBriefPick(DeskTileKind.Today))))
        repo.applyPlacements(addTile(placements(), DeskTileKind.AiWidget, DeskTileSize.Square, DeskTileBinding.Checklist(7), Workouts))
        val added = placements().single { it.kind == DeskTileKind.AiWidget }
        assertEquals(Workouts, added.recipe)
        val raw = rawJsonOf(added.id)

        repo.applyPlacements(moveTile(placements(), added.id, toOrder = 1))
        repo.applyPlacements(resizeTile(placements(), added.id, DeskTileSize.Large))
        assertEquals(raw, rawJsonOf(added.id))

        val pink = Workouts.copy(accent = DeskAiAccent.Pink)
        repo.applyPlacements(placements().map { if (it.id == added.id) it.copy(recipe = pink) else it })
        val changed = placements().single { it.id == added.id }
        assertEquals(pink, changed.recipe)
        assertEquals(DeskTileSize.Large, changed.size)
        assertEquals(DeskTileBinding.Checklist(7), changed.binding)
    }

    /** The data-loss trap: this build reads a newer recipe badly or not at all, and must give it back whole. */
    @Test
    fun newerAiRecipe_survivesAMoveAndAResize_byteForByte() = runTest {
        val newerVersion = """{"id":"a","kind":"AiWidget","ai":{"v":2,"id":"r","title":"Trip","measure":"streak","glow":0.5}}"""
        val newerObject = """{"id":"b","kind":"AiWidget","ai":{"v":1,"id":"r","title":"Gym","measure":"done","accent":"teal","object":"rocket","source":"all_lists"}}"""
        dao.insertTiles(
            listOf(
                DeskTileEntity(tileKey = "a", kind = "AiWidget", size = "Square", rawJson = newerVersion, position = 0, createdAt = 1),
                DeskTileEntity(tileKey = "b", kind = "AiWidget", size = "Square", rawJson = newerObject, position = 1, createdAt = 1),
            ),
        )
        dao.upsertState(DeskStateEntity(updatedAt = 1, syncStatus = 0))
        assertEquals(listOf(null, DeskAiObject.Jar), placements().map { it.recipe?.tileObject }, "not shown · shown with a stand-in")

        repo.applyPlacements(moveTile(placements(), placements().last().id, toOrder = 0))
        placements().map { it.id }.forEach { repo.applyPlacements(resizeTile(placements(), it, DeskTileSize.Large)) }

        assertEquals(listOf("b" to newerObject, "a" to newerVersion), dao.getTiles().map { it.tileKey to it.rawJson })
        assertEquals(listOf("Large", "Large"), dao.getTiles().map { it.size })
    }

    private suspend fun placements(): List<DeskPlacement> = repo.observeLayout().first().placements

    private fun rawJsonOf(id: Long): String = dao.tiles.value.single { it.id == id }.rawJson

    @Test
    fun briefRecomposition_doesNotDirtyTheSyncedLayout() = runTest {
        repo.seedIfEmpty(seedLayout(listOf(DeskBriefPick(DeskTileKind.Today))))
        dao.upsertState(dao.state.value!!.copy(syncStatus = SyncStatus.SYNCED.value))
        val before = dao.state.value

        val placements = repo.observeLayout().first().placements
        repo.applyPlacements(applyBrief(placements, listOf(DeskBriefPick(DeskTileKind.Today), DeskBriefPick(DeskTileKind.NextReminder))), userEdit = false)

        assertEquals(before, dao.state.value)
        assertEquals(DeskTileKind.NextReminder, repo.observeLayout().first().placements[1].kind)
    }

    @Test
    fun undoRestore_bringsBackTheRemovedRowVerbatim_asANewEdit() = runTest {
        dao.insertTiles(
            listOf(
                DeskTileEntity(tileKey = "t_a", kind = "Projects", size = "Small", rawJson = """{"id":"t_a","x":1}""", position = 0, createdAt = 1),
                DeskTileEntity(tileKey = "t_b", kind = "WeekAhead", size = "Wide", rawJson = "{}", position = 1, createdAt = 1),
            ),
        )
        dao.upsertState(DeskStateEntity(updatedAt = 500, syncStatus = SyncStatus.SYNCED.value))
        val snapshot = repo.snapshot()
        val placements = repo.observeLayout().first().placements
        repo.applyPlacements(removeTile(placements, placements.first().id))
        assertEquals(listOf("t_b"), dao.getTiles().map { it.tileKey })

        clock = 9_000L
        repo.restore(snapshot)

        assertEquals(listOf("t_a", "t_b"), dao.getTiles().map { it.tileKey })
        assertEquals("""{"id":"t_a","x":1}""", dao.getTiles()[0].rawJson)
        assertEquals(SyncStatus.PENDING_UPLOAD.value, dao.state.value?.syncStatus, "undo syncs like any other edit")
        assertEquals(9_000L, dao.state.value?.updatedAt)
    }

    @Test
    fun illegalStoredSize_isShownAsTheKindsDefault() = runTest {
        dao.insertTiles(listOf(DeskTileEntity(tileKey = "t", kind = "Projects", size = "Wide", position = 0, createdAt = 1)))
        dao.upsertState(DeskStateEntity(updatedAt = 1, syncStatus = 0))

        assertEquals(DeskTileSize.Small, repo.observeLayout().first().placements.single().size)
    }

    /**
     * Next reminder Wide was retired 2026-12-10: an old row (local, or synced from an older build) is
     * read as Small — not the kind's default Square — and stays "Wide" in storage until the next save
     * writes the mapped size back (map-on-read, so an older client still reading the doc is fine).
     */
    @Test
    fun retiredNextReminderWide_readAsSmall_writtenBackOnNextSave() = runTest {
        dao.insertTiles(
            listOf(
                DeskTileEntity(tileKey = "r", kind = "NextReminder", size = "Wide", position = 0, createdAt = 1),
                DeskTileEntity(tileKey = "p", kind = "Projects", size = "Small", position = 1, createdAt = 1),
            ),
        )
        dao.upsertState(DeskStateEntity(updatedAt = 1, syncStatus = 0))

        val placements = repo.observeLayout().first().placements
        assertEquals(DeskTileSize.Small, placements[0].size)
        assertEquals("Wide", dao.getTiles()[0].size, "reading never rewrites the row")

        repo.applyPlacements(removeTile(placements, placements[1].id))

        assertEquals(listOf("Small"), dao.getTiles().map { it.size })
    }

    @Test
    fun checklistBinding_unresolvedCloudId_isPending_resolved_isChecklist() = runTest {
        dao.insertTiles(
            listOf(
                DeskTileEntity(tileKey = "p", kind = "Checklist", size = "Square", position = 0, bindingType = "checklist", checklistCloudId = "c1", createdAt = 1),
                DeskTileEntity(tileKey = "r", kind = "Checklist", size = "Square", position = 1, bindingType = "checklist", checklistId = 7, createdAt = 1),
            ),
        )
        dao.upsertState(DeskStateEntity(updatedAt = 1, syncStatus = 0))

        val bindings = repo.observeLayout().first().placements.map { it.binding }
        assertEquals(listOf(DeskTileBinding.PendingChecklist("c1"), DeskTileBinding.Checklist(7)), bindings)
    }

    private companion object {
        val Workouts = DeskAiRecipe(
            id = "r",
            title = "Workouts",
            measure = DeskAiMeasure.Done,
            accent = DeskAiAccent.Green,
            tileObject = DeskAiObject.Barbell,
            source = DeskAiSource.List,
            period = DeskAiPeriod.Week,
            goal = 4,
        )
    }
}
