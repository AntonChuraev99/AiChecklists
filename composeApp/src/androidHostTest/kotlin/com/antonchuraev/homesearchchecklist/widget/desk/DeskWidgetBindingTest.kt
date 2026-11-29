package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskExportSpec
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * A placed widget's recipe meets the database (FEATURE_SPEC §10): a deleted bound list must render
 * "Removed from Gisti · Choose another", never another list and never an empty tile.
 */
class DeskWidgetBindingTest {

    private class FakeLookup(
        val lists: Set<Long> = emptySet(),
        val fills: Map<Long, Long> = emptyMap(),          // fillId → checklistId
        val listCloud: Map<String, Long> = emptyMap(),
        val fillCloud: Map<String, Long> = emptyMap(),
    ) : DeskWidgetBindingLookup {
        override suspend fun checklistExists(checklistId: Long) = checklistId in lists
        override suspend fun fillBelongsTo(fillId: Long, checklistId: Long) = fills[fillId] == checklistId
        override suspend fun checklistIdByCloudId(cloudId: String) = listCloud[cloudId]
        override suspend fun fillIdByCloudId(cloudId: String) = fillCloud[cloudId]
    }

    private fun spec(kind: DeskTileKind, binding: DeskTileBinding) =
        DeskExportSpec(kind, kind.defaultSize, binding, sourceTileId = 5L)

    @Test
    fun deletedBoundListIsRemoved() = runTest {
        DeskTileKind.entries.filter { it.isPerList }.forEach { kind ->
            val target = resolveDeskWidgetTarget(spec(kind, DeskTileBinding.Checklist(10L)), FakeLookup(lists = setOf(11L)))
            assertIs<DeskWidgetTarget.Removed>(target, "$kind")
        }
    }

    @Test
    fun liveListResolvesWithItsFill_andADeletedFillFallsBackToTheDefault() = runTest {
        val lookup = FakeLookup(lists = setOf(10L), fills = mapOf(7L to 10L, 8L to 99L))
        assertEquals(
            DeskWidgetTarget.List(10L, 7L),
            resolveDeskWidgetTarget(spec(DeskTileKind.Progress, DeskTileBinding.Checklist(10L, 7L)), lookup),
        )
        assertEquals(
            DeskWidgetTarget.List(10L, null),
            resolveDeskWidgetTarget(spec(DeskTileKind.Progress, DeskTileBinding.Checklist(10L, 6L)), lookup),
            "fill gone → default fill of the same list",
        )
        assertEquals(
            DeskWidgetTarget.List(10L, null),
            resolveDeskWidgetTarget(spec(DeskTileKind.Checklist, DeskTileBinding.Checklist(10L, 8L)), lookup),
            "a fill of ANOTHER list is never shown",
        )
    }

    @Test
    fun syncedBindingResolvesThroughCloudIds_orIsRemoved() = runTest {
        val lookup = FakeLookup(lists = setOf(10L), fills = mapOf(7L to 10L), listCloud = mapOf("c1" to 10L), fillCloud = mapOf("f1" to 7L))
        assertEquals(
            DeskWidgetTarget.List(10L, 7L),
            resolveDeskWidgetTarget(spec(DeskTileKind.Checklist, DeskTileBinding.PendingChecklist("c1", "f1")), lookup),
        )
        assertIs<DeskWidgetTarget.Removed>(
            resolveDeskWidgetTarget(spec(DeskTileKind.Checklist, DeskTileBinding.PendingChecklist("unknown")), lookup),
        )
    }

    @Test
    fun perListKindWithoutARealListNeedsAChoice() = runTest {
        val lookup = FakeLookup(lists = setOf(10L))
        listOf(DeskTileBinding.None, DeskTileBinding.Example("groceries")).forEach { binding ->
            assertEquals(DeskWidgetTarget.NeedsChoice, resolveDeskWidgetTarget(spec(DeskTileKind.Checklist, binding), lookup))
        }
        assertEquals(DeskWidgetTarget.NeedsChoice, resolveDeskWidgetTarget(null, lookup))
    }

    @Test
    fun globalKindsIgnoreTheBinding() = runTest {
        DeskTileKind.entries.filterNot { it.isPerList }.forEach { kind ->
            assertEquals(
                DeskWidgetTarget.Global,
                resolveDeskWidgetTarget(spec(kind, DeskTileBinding.Checklist(404L)), FakeLookup()),
                "$kind must not depend on a list",
            )
        }
    }

    @Test
    fun effectiveSpec_storedWins_globalDefaults_perListStaysEmpty() {
        val stored = DeskExportSpec(DeskTileKind.Today, DeskTileSize.Wide, DeskTileBinding.None, 3L)
        assertEquals(stored, effectiveDeskSpec(stored, DeskTileKind.Today))
        assertEquals(stored, effectiveDeskSpec(stored, providerKind = null))
        assertEquals(
            DeskExportSpec(DeskTileKind.Projects, DeskTileSize.Small, DeskTileBinding.None, null),
            effectiveDeskSpec(stored, DeskTileKind.Projects),
            "a recipe of another kind than the provider is ignored",
        )
        assertEquals(
            DeskExportSpec(DeskTileKind.NextReminder, DeskTileKind.NextReminder.defaultSize, DeskTileBinding.None, null),
            effectiveDeskSpec(null, DeskTileKind.NextReminder),
        )
        assertNull(effectiveDeskSpec(null, DeskTileKind.Checklist))
        assertNull(effectiveDeskSpec(null, DeskTileKind.Progress))
        assertNull(effectiveDeskSpec(null, null))
    }
}
