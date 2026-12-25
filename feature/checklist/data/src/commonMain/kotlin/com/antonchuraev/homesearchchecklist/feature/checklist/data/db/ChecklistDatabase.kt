package com.antonchuraev.homesearchchecklist.feature.checklist.data.db

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.ColumnTypeConverters
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers

val MIGRATION_3_4 = object : Migration(3, 4) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE checklists ADD COLUMN reminderAt INTEGER DEFAULT NULL")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE checklists ADD COLUMN separateCompleted INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE checklists ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
        // Preserve existing order (was ORDER BY id DESC) by assigning positions
        connection.execSQL(
            """
            UPDATE checklists SET position = (
                SELECT COUNT(*) FROM checklists AS c2 WHERE c2.id > checklists.id
            )
            """.trimIndent()
        )
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE checklists ADD COLUMN autoDeleteCompleted INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE checklists ADD COLUMN repeatRule TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE checklists ADD COLUMN repeatOccurrenceCount INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_8_9 = object : Migration(8, 9) {
    override suspend fun migrate(connection: SQLiteConnection) {
        // Add new columns for independent repeat schedule
        connection.execSQL("ALTER TABLE checklists ADD COLUMN repeatTimeOfDayMinutes INTEGER DEFAULT NULL")
        connection.execSQL("ALTER TABLE checklists ADD COLUMN repeatNextAt INTEGER DEFAULT NULL")
        // Reset existing repeat data (not on prod, safe to clear)
        connection.execSQL("UPDATE checklists SET repeatRule = NULL, repeatOccurrenceCount = 0")
    }
}

val MIGRATION_9_10 = object : Migration(9, 10) {
    override suspend fun migrate(connection: SQLiteConnection) {
        // Add viewMode column; existing rows default to 'Standard' (flat list behavior)
        connection.execSQL("ALTER TABLE checklists ADD COLUMN viewMode TEXT NOT NULL DEFAULT 'Standard'")
    }
}

// No-op: ChecklistFillItem.attachments lives inside the JSON-encoded `items` column.
// Room's TypeConverter is opaque — the SQL schema is unchanged. Version bump is required
// so Room skips its hash-mismatch check for installs that already have version 10.
val MIGRATION_10_11 = object : Migration(10, 11) {
    override suspend fun migrate(connection: SQLiteConnection) {
        // no SQL changes — attachments field added to JSON blob only
    }
}

val MIGRATION_11_12 = object : Migration(11, 12) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `ai_chat_history` (
                `id` TEXT NOT NULL,
                `role` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `costCredits` INTEGER NOT NULL DEFAULT 0,
                `routedLayer` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
    }
}

val MIGRATION_12_13 = object : Migration(12, 13) {
    override suspend fun migrate(connection: SQLiteConnection) {
        // Add linkedChecklistId to ai_chat_history so "Open checklist" deeplink survives
        // navigation away/back. Existing rows have no linked checklist — null is correct.
        connection.execSQL("ALTER TABLE ai_chat_history ADD COLUMN linkedChecklistId INTEGER DEFAULT NULL")
    }
}

// No-op schema change: attachmentsJson is stored as a nullable TEXT column.
// The TypeConverter (JSON blob) handles serialisation; existing rows without this column
// will read null and default to emptyList() in ChatHistoryRepositoryImpl.toChatMessage().
val MIGRATION_13_14 = object : Migration(13, 14) {
    override suspend fun migrate(connection: SQLiteConnection) {
        // Schema unchanged for the SQL DDL perspective — we add a nullable TEXT column.
        connection.execSQL("ALTER TABLE ai_chat_history ADD COLUMN attachmentsJson TEXT DEFAULT NULL")
    }
}

val MIGRATION_14_15 = object : Migration(14, 15) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE checklists ADD COLUMN cloudId TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE checklists ADD COLUMN userId TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE checklists ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE checklists ADD COLUMN syncStatus INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE checklists ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")

        connection.execSQL("ALTER TABLE checklist_fills ADD COLUMN cloudId TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE checklist_fills ADD COLUMN userId TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE checklist_fills ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE checklist_fills ADD COLUMN syncStatus INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE checklist_fills ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_15_16 = object : Migration(15, 16) {
    override suspend fun migrate(connection: SQLiteConnection) {
        // Add foldersEnabled column; existing rows default to 0 (folders feature off)
        connection.execSQL("ALTER TABLE checklists ADD COLUMN foldersEnabled INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_16_17 = object : Migration(16, 17) {
    override suspend fun migrate(connection: SQLiteConnection) {
        // Add reminderFullScreen column; existing rows default to 0 (alarm-style FSI off)
        connection.execSQL("ALTER TABLE checklists ADD COLUMN reminderFullScreen INTEGER NOT NULL DEFAULT 0")
    }
}

// Stage 3 (AI chat remembers the conversation across restarts): a NEW table for the agent's
// tool rounds. The DDL below is a verbatim copy of what Room generates for
// [AgentTranscriptEntity] + its turnMessageId index (see schemas/18.json) — the same discipline
// MIGRATION_11_12 used for ai_chat_history. It has to be, because the database is built with
// `fallbackToDestructiveMigration(dropAllTables = false)`: a migration that drifts from the
// generated schema does NOT crash here, it silently drops the user's data.
val MIGRATION_17_18 = object : Migration(17, 18) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `ai_agent_transcript` (
                `seq` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `turnMessageId` TEXT NOT NULL,
                `kind` TEXT NOT NULL,
                `payloadJson` TEXT NOT NULL,
                `timestamp` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_ai_agent_transcript_turnMessageId` " +
                "ON `ai_agent_transcript` (`turnMessageId`)"
        )
    }
}

// System Inbox (v2 nav arm): ChecklistEntity.isInbox. The DDL below is exactly what Room generates
// for a `Boolean = false` property with no @ColumnInfo — `INTEGER NOT NULL DEFAULT 0` and the column
// named verbatim after the property. It HAS to match byte-for-byte, because the database is built
// with `fallbackToDestructiveMigration(dropAllTables = false)` (below): a migration that drifts from
// the generated schema does NOT crash, Room silently recreates the table and the user loses every
// local checklist. Same discipline as MIGRATION_17_18.
val MIGRATION_18_19 = object : Migration(18, 19) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE checklists ADD COLUMN isInbox INTEGER NOT NULL DEFAULT 0")
    }
}

// Home desk (FEATURE_SPEC §5.1): two NEW tables, `desk_tile` and `desk_state`. The DDL is a verbatim
// copy of what Room generates for [DeskTileEntity] / [DeskStateEntity] (see schemas/20.json) — the
// same discipline as MIGRATION_17_18, for the same reason: under
// `fallbackToDestructiveMigration(dropAllTables = false)` a migration that drifts from the generated
// schema does not crash, Room silently recreates the tables. `ChecklistDatabaseMigrationTest` checks
// the result against the exported schema.
val MIGRATION_19_20 = object : Migration(19, 20) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(DESK_TILE_CREATE_SQL)
        connection.execSQL(DESK_TILE_KEY_INDEX_SQL)
        connection.execSQL(DESK_STATE_CREATE_SQL)
    }
}

// The project's colour and emoji (ChecklistEntity.colorIndex / emoji): two nullable columns with no
// default, exactly as Room generates them (schemas/21.json). NULL = "the user did not choose".
val MIGRATION_20_21 = object : Migration(20, 21) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE checklists ADD COLUMN colorIndex INTEGER")
        connection.execSQL("ALTER TABLE checklists ADD COLUMN emoji TEXT")
    }
}

internal const val DESK_TILE_CREATE_SQL: String =
    "CREATE TABLE IF NOT EXISTS `desk_tile` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
        "`tile_key` TEXT NOT NULL, `kind` TEXT NOT NULL, `size` TEXT NOT NULL, " +
        "`raw_json` TEXT NOT NULL DEFAULT '{}', `position` INTEGER NOT NULL, `brief_slot` INTEGER, " +
        "`binding_type` TEXT NOT NULL, `checklist_id` INTEGER, `fill_id` INTEGER, " +
        "`checklist_cloud_id` TEXT, `fill_cloud_id` TEXT, `template_id` TEXT, `created_at` INTEGER NOT NULL)"

internal const val DESK_TILE_KEY_INDEX_SQL: String =
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_desk_tile_tile_key` ON `desk_tile` (`tile_key`)"

internal const val DESK_STATE_CREATE_SQL: String =
    "CREATE TABLE IF NOT EXISTS `desk_state` (`id` INTEGER NOT NULL, `user_id` TEXT, " +
        "`updated_at` INTEGER NOT NULL, `sync_status` INTEGER NOT NULL, `brief_enabled` INTEGER NOT NULL, " +
        "`edited_since_seed` INTEGER NOT NULL, `last_remote_updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`))"

@Database(
    entities = [
        ChecklistEntity::class,
        ChecklistFillEntity::class,
        ChatHistoryEntry::class,
        AgentTranscriptEntity::class,
        DeskTileEntity::class,
        DeskStateEntity::class,
    ],
    version = 21,
    exportSchema = true
)
@ColumnTypeConverters(ChecklistItemConverters::class, ReminderConverters::class)
@ConstructedBy(ChecklistDatabaseConstructor::class)
abstract class ChecklistDatabase : RoomDatabase() {
    abstract fun checklistDao(): ChecklistDao
    abstract fun checklistFillDao(): ChecklistFillDao
    abstract fun chatHistoryDao(): ChatHistoryDao
    abstract fun agentTranscriptDao(): AgentTranscriptDao
    abstract fun deskDao(): DeskDao

    companion object {
        fun getRoomDatabase(
            builder: Builder<ChecklistDatabase>
        ): ChecklistDatabase {
            return builder
                .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21)
                .fallbackToDestructiveMigration(dropAllTables = false)
                .setQueryCoroutineContext(Dispatchers.Default)
                .build()
        }
    }
}

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object ChecklistDatabaseConstructor : RoomDatabaseConstructor<ChecklistDatabase> {
    override fun initialize(): ChecklistDatabase
}
