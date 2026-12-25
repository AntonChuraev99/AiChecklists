package com.antonchuraev.homesearchchecklist.sync

import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DESK_SYNC_SCHEMA_VERSION
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskSyncData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Off-device checks of the Android desk-document mapping (`DeskSyncData.toMap()` ↔
 * `Map.toDeskSyncData()`), one test per key per direction plus a round-trip.
 *
 * Same trap as [AndroidFirestoreSyncDataSourceMappingTest]: the former Compose/wasm web app serialized
 * `DeskSyncData.serializer()`, Android maps by hand, and a key forgotten in one direction compiles
 * and silently drops the field on Android only.
 */
class AndroidFirestoreSyncDataSourceDeskMappingTest {

    /** Firestore has one 64-bit integer type: every `Int` written comes back as `Long`. */
    private fun Map<String, Any?>.throughFirestoreWire(): Map<String, Any?> =
        mapValues { (_, value) -> if (value is Int) value.toLong() else value }

    /** Every field NON-default, so a dropped key cannot hide behind its default. */
    private fun fullyPopulated() = DeskSyncData(
        schemaVersion = 7,
        tilesJson = """[{"id":"t1","kind":"List","size":"Wide","future":42}]""",
        briefEnabled = false,
        updatedAt = 1_764_400_000_123L,
        updatedByPlatform = "android",
    )

    private fun wireDoc() = fullyPopulated().toMap().throughFirestoreWire()

    // ── Round-trip ───────────────────────────────────────────────────────────

    @Test
    fun deskSyncData_roundTripThroughFirestoreMap_preservesEveryField() {
        val original = fullyPopulated()

        val restored = original.toMap().throughFirestoreWire().toDeskSyncData()

        // Whole-object equality keeps holding for fields added later.
        assertEquals(original, restored, "every DeskSyncData field must survive toMap()/toDeskSyncData()")
    }

    @Test
    fun deskSyncData_toMap_writesExactlyTheFiveContractKeys() {
        assertEquals(
            setOf("schemaVersion", "tilesJson", "briefEnabled", "updatedAt", "updatedByPlatform"),
            fullyPopulated().toMap().keys,
        )
    }

    // ── Write direction, per key ─────────────────────────────────────────────

    @Test
    fun toMap_writesSchemaVersion() = assertEquals(7, fullyPopulated().toMap()["schemaVersion"])

    @Test
    fun toMap_writesTilesJsonVerbatim() = assertEquals(
        """[{"id":"t1","kind":"List","size":"Wide","future":42}]""",
        fullyPopulated().toMap()["tilesJson"],
    )

    @Test
    fun toMap_writesBriefEnabled() = assertEquals(false, fullyPopulated().toMap()["briefEnabled"])

    @Test
    fun toMap_writesUpdatedAt() = assertEquals(1_764_400_000_123L, fullyPopulated().toMap()["updatedAt"])

    @Test
    fun toMap_writesUpdatedByPlatform() = assertEquals("android", fullyPopulated().toMap()["updatedByPlatform"])

    // ── Read direction, per key ──────────────────────────────────────────────

    @Test
    fun toDeskSyncData_readsSchemaVersionFromLong() {
        val doc = wireDoc() + ("schemaVersion" to 3L)
        assertEquals(3, doc.toDeskSyncData().schemaVersion)
    }

    @Test
    fun toDeskSyncData_readsTilesJson() {
        val doc = wireDoc() + ("tilesJson" to """[{"id":"x"}]""")
        assertEquals("""[{"id":"x"}]""", doc.toDeskSyncData().tilesJson)
    }

    @Test
    fun toDeskSyncData_readsBriefEnabled() {
        assertEquals(false, wireDoc().toDeskSyncData().briefEnabled)
        assertEquals(true, (wireDoc() + ("briefEnabled" to true)).toDeskSyncData().briefEnabled)
    }

    @Test
    fun toDeskSyncData_readsUpdatedAtFromLong() {
        val doc = wireDoc() + ("updatedAt" to 1_700_000_000_555L)
        assertEquals(1_700_000_000_555L, doc.toDeskSyncData().updatedAt)
    }

    @Test
    fun toDeskSyncData_readsUpdatedAtFromDouble_writtenByJsClient() {
        val doc = wireDoc() + ("updatedAt" to 1_700_000_000_555.0)
        assertEquals(1_700_000_000_555L, doc.toDeskSyncData().updatedAt)
    }

    @Test
    fun toDeskSyncData_readsUpdatedByPlatform() {
        val doc = wireDoc() + ("updatedByPlatform" to "web")
        assertEquals("web", doc.toDeskSyncData().updatedByPlatform)
    }

    // ── Absent keys ──────────────────────────────────────────────────────────

    @Test
    fun toDeskSyncData_defaultsOptionalKeys_whenAbsent() {
        val minimal = mapOf<String, Any?>("tilesJson" to "[]")

        val decoded = minimal.toDeskSyncData()

        assertEquals(DeskSyncData(tilesJson = "[]"), decoded)
        assertEquals(DESK_SYNC_SCHEMA_VERSION, decoded.schemaVersion)
        assertEquals(true, decoded.briefEnabled)
        assertEquals(0L, decoded.updatedAt)
        assertNull(decoded.updatedByPlatform)
    }

    @Test
    fun toDeskSyncData_ignoresUnknownTopLevelKeys() {
        val doc = wireDoc() + ("addedByNewerBuild" to mapOf("x" to 1L))
        assertEquals(fullyPopulated(), doc.toDeskSyncData())
    }

    @Test
    fun toDeskSyncData_throws_whenTilesJsonAbsent() {
        // Defaulting to "[]" would let the first-sign-in reconcile adopt an EMPTY desk over the seed.
        assertFailsWith<MalformedDeskDocumentException> { (wireDoc() - "tilesJson").toDeskSyncData() }
    }

    // ── Odd-typed keys ───────────────────────────────────────────────────────

    @Test
    fun toDeskSyncData_throws_whenTilesJsonIsNotAString() {
        assertFailsWith<MalformedDeskDocumentException> {
            (wireDoc() + ("tilesJson" to listOf(mapOf("id" to "t1")))).toDeskSyncData()
        }
    }

    @Test
    fun toDeskSyncData_throws_whenSchemaVersionIsNotANumber() {
        assertFailsWith<MalformedDeskDocumentException> {
            (wireDoc() + ("schemaVersion" to "1")).toDeskSyncData()
        }
    }

    @Test
    fun toDeskSyncData_throws_whenBriefEnabledIsNotABoolean() {
        assertFailsWith<MalformedDeskDocumentException> {
            (wireDoc() + ("briefEnabled" to "false")).toDeskSyncData()
        }
    }

    @Test
    fun toDeskSyncData_throws_whenUpdatedAtIsNotANumber() {
        assertFailsWith<MalformedDeskDocumentException> {
            (wireDoc() + ("updatedAt" to "1700000000000")).toDeskSyncData()
        }
    }

    @Test
    fun toDeskSyncData_readsOddTypedUpdatedByPlatformAsNull() {
        // Diagnostics only — never worth refusing a layout over.
        assertNull((wireDoc() + ("updatedByPlatform" to 5L)).toDeskSyncData().updatedByPlatform)
    }
}
