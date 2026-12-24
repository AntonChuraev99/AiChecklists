package com.antonchuraev.homesearchchecklist.feature.checklist.data.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** Forward compatibility of the synced tile objects (FEATURE_SPEC §5.4, §13 `DeskTileSyncCodecTest`). */
class DeskTileSyncCodecTest {

    @Test
    fun tilesJson_roundTrip_keepsOrderAndBytes() {
        val tilesJson =
            """[{"id":"a","kind":"Today","size":"Large","briefSlot":0},{"id":"b","kind":"QuickCapture","size":"Wide"}]"""
        val raw = DeskTileSyncCodec.splitTiles(tilesJson)
        assertEquals(2, raw.size)
        assertEquals(tilesJson, DeskTileSyncCodec.joinTiles(raw.map { DeskTileSyncCodec.overlay(it, DeskTileSyncCodec.view(it)!!) }))
    }

    @Test
    fun absentKeys_decodeToDefaults() {
        val view = DeskTileSyncCodec.view("""{"id":"a","kind":"Projects","size":"Small"}""")
        assertEquals(DeskTileSyncData(id = "a", kind = "Projects", size = "Small"), view)
        assertEquals("none", view?.bindingType)
        assertNull(view?.briefSlot)
    }

    @Test
    fun unknownField_onKnownTile_survivesPullResizePush() {
        // Pulled from a newer build: a Today tile with a field this build does not model.
        val pulled = """{"id":"t1","kind":"Today","size":"Large","briefSlot":0,"accent":"blue"}"""
        val stored = DeskTileSyncCodec.splitTiles("[$pulled]").single() // what goes into raw_json
        val local = DeskTileSyncCodec.view(stored)!!

        // Local resize: only the typed size column changes.
        val pushed = DeskTileSyncCodec.overlay(stored, local.copy(size = "Square"))

        val obj = Json.parseToJsonElement(pushed).jsonObject
        assertEquals("blue", obj["accent"]?.jsonPrimitive?.content)
        assertEquals("Square", obj["size"]?.jsonPrimitive?.content)
        assertEquals("""{"id":"t1","kind":"Today","size":"Square","briefSlot":0,"accent":"blue"}""", pushed)
    }

    @Test
    fun unknownKind_survivesAnUnrelatedEdit_byteIdentical() {
        val doc =
            """[{"id":"x","kind":"AiDigest","size":"Wide","model":{"v":2,"prompt":"weekly"},"briefSlot":null},""" +
                """{"id":"t1","kind":"Today","size":"Large"}]"""
        val (unknown, today) = DeskTileSyncCodec.splitTiles(doc)

        // An unrelated local edit: the Today tile shrinks. The unknown tile's typed view is unchanged.
        val pushedDoc = DeskTileSyncCodec.joinTiles(
            listOf(
                DeskTileSyncCodec.overlay(unknown, DeskTileSyncCodec.view(unknown)!!),
                DeskTileSyncCodec.overlay(today, DeskTileSyncCodec.view(today)!!.copy(size = "Wide")),
            ),
        )

        val pushedUnknown = Json.parseToJsonElement(pushedDoc).jsonArray[0].toString()
        assertEquals(unknown, pushedUnknown)
        assertEquals(
            """{"id":"x","kind":"AiDigest","size":"Wide","model":{"v":2,"prompt":"weekly"},"briefSlot":null}""",
            unknown,
        )
    }

    /**
     * An AI widget through a build that has never heard of it, or of its recipe version: the sync models neither, so
     * the recipe travels whole through an untouched push, a resize and a rebind.
     */
    @Test
    fun aiWidgetRecipe_isCarriedByABuildThatDoesNotKnowIt() {
        val ai = """"ai":{"v":2,"id":"r","title":"Trip","measure":"countdown","target":{"type":"date","isoDate":"2027-01-09"},"glow":0.5}"""
        val stored = """{"id":"w","kind":"AiWidget","size":"Square","bindingType":"checklist","checklistCloudId":"c-1",$ai}"""
        val view = DeskTileSyncCodec.view(stored)!!

        assertEquals(stored, DeskTileSyncCodec.overlay(stored, view))
        assertEquals(
            """{"id":"w","kind":"AiWidget","size":"Large","bindingType":"checklist","checklistCloudId":"c-2",$ai}""",
            DeskTileSyncCodec.overlay(stored, view.copy(size = "Large", checklistCloudId = "c-2")),
        )
    }

    @Test
    fun tileWithoutId_hasNoView_andIsCarriedVerbatim() {
        val raw = """{"kind":"Today","note":"broken by someone"}"""
        assertNull(DeskTileSyncCodec.view(raw))
    }

    @Test
    fun locallyCreatedTile_startsFromEmptyObject_nullKeysOmitted() {
        val pushed = DeskTileSyncCodec.overlay(
            "{}",
            DeskTileSyncData(id = "n1", kind = "Checklist", size = "Square", bindingType = "checklist", checklistCloudId = "c-1"),
        )
        assertEquals("""{"id":"n1","kind":"Checklist","size":"Square","bindingType":"checklist","checklistCloudId":"c-1"}""", pushed)
    }

    @Test
    fun rebindToNone_removesTheStaleCloudIdKeys_keepsUnknownOnes() {
        val stored = """{"id":"e","kind":"Checklist","size":"Square","bindingType":"example","templateId":"exam-prep-checklist","pinned":true}"""
        val pushed = DeskTileSyncCodec.overlay(
            stored,
            DeskTileSyncData(id = "e", kind = "Checklist", size = "Square", bindingType = "checklist", checklistCloudId = "c-9"),
        )
        val obj = Json.parseToJsonElement(pushed).jsonObject
        assertFalse("templateId" in obj)
        assertEquals("c-9", obj["checklistCloudId"]?.jsonPrimitive?.content)
        assertEquals("true", obj["pinned"]?.jsonPrimitive?.content)
    }

    @Test
    fun notAnArray_isRejectedWhole() {
        assertFailsWith<IllegalArgumentException> { DeskTileSyncCodec.splitTiles("""{"id":"a"}""") }
    }

    @Test
    fun nonObjectElements_areDroppedAndCounted() {
        val doc = """[{"id":"a","kind":"Today","size":"Large"},42,"x"]"""
        assertEquals(1, DeskTileSyncCodec.splitTiles(doc).size)
        assertEquals(2, DeskTileSyncCodec.nonObjectCount(doc))
    }
}
