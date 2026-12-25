package com.antonchuraev.homesearchchecklist.feature.checklist.data.db

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * MIGRATION_19_20 (FEATURE_SPEC §5.1 / §13 "Room") and MIGRATION_20_21 from the EXPORTED schema of the
 * version they start at.
 *
 * The file DB is built from `schemas/.../<version>.json` exactly as Room would have created it (every table,
 * index and Room's identity row at that `user_version`), holding one checklist + fill. Opening it with
 * the production builder runs the migration and then Room's own schema VALIDATION against the current version —
 * a migration DDL that drifts from the generated one fails the open here instead of silently dropping
 * tables in production (`fallbackToDestructiveMigration(dropAllTables = false)`).
 */
class ChecklistDatabaseMigrationTest {

    private val schemaDir = File(
        "schemas/com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDatabase",
    )
    private val dbFiles = mutableListOf<File>()

    @AfterTest
    fun cleanup() {
        dbFiles.forEach { base ->
            listOf("", "-wal", "-shm", "-journal").forEach { File(base.absolutePath + it).delete() }
        }
    }

    @Test
    fun migrate19To20_keepsData_andCreatesDeskTables() = runTest {
        val path = File.createTempFile("checklist_migration_", ".db").apply { delete() }.also { dbFiles += it }.absolutePath
        seedDatabase(path, version = 19)

        val db = ChecklistDatabase.getRoomDatabase(
            Room.databaseBuilder<ChecklistDatabase>(name = path, factory = { ChecklistDatabaseConstructor.initialize() })
                .setDriver(BundledSQLiteDriver()),
        )
        try {
            // Pre-existing data survived (a destructive fallback would have emptied the table).
            val checklists = db.checklistDao().getAllActive()
            assertEquals(listOf("Groceries"), checklists.map { it.name })

            // The new tables work and carry their declared defaults.
            val dao = db.deskDao()
            assertEquals(emptyList(), dao.getTiles())
            assertNull(dao.getState())
            dao.insertTiles(listOf(DeskTileEntity(tileKey = "t1", kind = "Today", size = "Large", position = 0, createdAt = 1L)))
            dao.upsertState(DeskStateEntity(updatedAt = 5L, syncStatus = 1))
            val tile = dao.observeTiles().first().single()
            assertEquals("{}", tile.rawJson)
            assertEquals(DESK_BINDING_NONE, tile.bindingType)
            assertEquals(1, dao.markSyncedIfUnchanged(readUpdatedAt = 5L, pushedAt = 9L, userId = "uid"))
            assertEquals(9L, dao.getState()?.updatedAt)
        } finally {
            db.close()
        }
    }

    @Test
    fun migrate20To21_keepsData_andAddsTheProjectColorAndEmoji() = runTest {
        val path = File.createTempFile("checklist_migration_", ".db").apply { delete() }.also { dbFiles += it }.absolutePath
        seedDatabase(path, version = 20)

        val db = ChecklistDatabase.getRoomDatabase(
            Room.databaseBuilder<ChecklistDatabase>(name = path, factory = { ChecklistDatabaseConstructor.initialize() })
                .setDriver(BundledSQLiteDriver()),
        )
        try {
            val dao = db.checklistDao()
            val migrated = dao.getAllActive().single()
            assertEquals("Groceries", migrated.name)
            assertEquals(null to null, migrated.colorIndex to migrated.emoji)
            assertEquals(1, db.checklistFillDao().getAllDefaultFills().size)

            assertEquals(1, dao.updateAppearance(1L, colorIndex = 2, emoji = "🛒", updatedAt = 7L))
            assertEquals(2 to "🛒", dao.getById(1L)!!.let { it.colorIndex to it.emoji })
        } finally {
            db.close()
        }
    }

    /** The migrated columns equal the generated ones, so Room's validation has nothing to reject. */
    @Test
    fun migration20To21_addsExactlyTheExportedColumns() {
        fun columns(version: Int) = schema(version)["database"]!!.jsonObject["entities"]!!.jsonArray
            .map { it.jsonObject }.single { it.string("tableName") == "checklists" }["fields"]!!.jsonArray
            .map { it.jsonObject }.associate { it.string("columnName") to (it.string("affinity") to it["notNull"]?.jsonPrimitive?.content) }
        val added = columns(21) - columns(20).keys
        assertEquals(setOf("colorIndex", "emoji"), added.keys)
        assertEquals("INTEGER" to "TEXT", added.getValue("colorIndex").first to added.getValue("emoji").first)
        assertEquals(columns(20), columns(21) - added.keys)
    }

    @Test
    fun migrationDdl_isTheGeneratedDdl() {
        // Belt and braces next to Room's validation: the hand-written DDL equals schemas/20.json.
        val entities = schema(20)["database"]!!.jsonObject["entities"]!!.jsonArray.map { it.jsonObject }
        fun createSql(table: String) = entities.single { it.string("tableName") == table }
            .string("createSql").replace("\${TABLE_NAME}", table)
        assertEquals(createSql("desk_tile"), DESK_TILE_CREATE_SQL)
        assertEquals(createSql("desk_state"), DESK_STATE_CREATE_SQL)
        val index = entities.single { it.string("tableName") == "desk_tile" }["indices"]!!.jsonArray.single().jsonObject
        assertEquals(index.string("createSql").replace("\${TABLE_NAME}", "desk_tile"), DESK_TILE_KEY_INDEX_SQL)
    }

    private fun seedDatabase(path: String, version: Int) {
        val database = schema(version)["database"]!!.jsonObject
        val connection = BundledSQLiteDriver().open(path)
        try {
            database["entities"]!!.jsonArray.map { it.jsonObject }.forEach { entity ->
                val table = entity.string("tableName")
                connection.execSQL(entity.string("createSql").replace("\${TABLE_NAME}", table))
                (entity["indices"] as? JsonArray)?.forEach { index ->
                    connection.execSQL(index.jsonObject.string("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            database["setupQueries"]!!.jsonArray.forEach { connection.execSQL(it.jsonPrimitive.content) }
            connection.execSQL("PRAGMA user_version = $version")
            connection.execSQL(
                "INSERT INTO checklists (id, name, items, repeatOccurrenceCount, reminderFullScreen, " +
                    "separateCompleted, position, autoDeleteCompleted, viewMode, foldersEnabled, updatedAt, " +
                    "syncStatus, isDeleted, isInbox) VALUES (1, 'Groceries', '', 0, 0, 0, 0, 0, 'Standard', 0, 0, 0, 0, 0)",
            )
            connection.execSQL(
                "INSERT INTO checklist_fills (checklistId, name, items, createdAt, isDefault, updatedAt, " +
                    "syncStatus, isDeleted) VALUES (1, '', '', 0, 1, 0, 0, 0)",
            )
        } finally {
            connection.close()
        }
    }

    private fun schema(version: Int): JsonObject =
        Json.parseToJsonElement(File(schemaDir, "$version.json").readText()).jsonObject

    private fun JsonObject.string(key: String): String = this[key]!!.jsonPrimitive.content
}
