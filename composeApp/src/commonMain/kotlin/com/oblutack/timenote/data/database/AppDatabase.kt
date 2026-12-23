package com.oblutack.timenote.data.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.ConstructedBy
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import androidx.room.RoomDatabaseConstructor

// Bump this together with adding a MIGRATION_n_m below and listing it in ALL_MIGRATIONS.
// MigrationsTest fails if the chain from version 2 to DATABASE_VERSION has a gap.
const val DATABASE_VERSION = 18

@Database(
    entities = [
        TimenoteEntity::class, TagEntity::class, FolderEntity::class,
        FieldVersionEntity::class, SyncStateEntity::class, PendingRemoteDeleteEntity::class, NoteConflictEntity::class,
        GoalEntity::class, TemplateEntity::class, InboxItemEntity::class, DayPageEntity::class
    ],
    version = DATABASE_VERSION
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun timenoteDao(): TimenoteDao
    abstract fun goalDao(): GoalDao
    abstract fun templateDao(): TemplateDao
    abstract fun inboxDao(): InboxDao
    abstract fun dayPageDao(): DayPageDao
}

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

// Version 1 has no migration: see fallbackToDestructiveMigrationFrom in DatabaseBuilder.kt.

// 2. NEW MIGRATION FOR AUDIO
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN audioPath TEXT DEFAULT NULL")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN voiceNotesJson TEXT NOT NULL DEFAULT '[]'")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN parentTimenoteId TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN parentWaypointId TEXT DEFAULT NULL")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE project_folders ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE project_folders ADD COLUMN deletedAt INTEGER DEFAULT NULL")
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN deletedAt INTEGER DEFAULT NULL")
    }
}

/**
 * Prepares the data for cloud sync. Purely additive: nothing existing is changed or removed.
 *  - every note, folder and tag gets an updatedAt (existing rows: when they were created, or trashed)
 *  - tags can now be soft-deleted, like notes and folders
 *  - three new bookkeeping tables (see SyncEntities.kt)
 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("UPDATE timenotes SET updatedAt = COALESCE(deletedAt, createdAt)")

        connection.execSQL("ALTER TABLE project_folders ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("UPDATE project_folders SET updatedAt = COALESCE(deletedAt, createdAt)")

        // Tags have no creation time, so they start at 0 ("older than any real edit")
        connection.execSQL("ALTER TABLE tags ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE tags ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE tags ADD COLUMN deletedAt INTEGER DEFAULT NULL")

        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `field_versions` (`entityKind` TEXT NOT NULL, `entityId` TEXT NOT NULL, " +
                "`field` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, `deviceId` TEXT NOT NULL, " +
                "`present` INTEGER NOT NULL, PRIMARY KEY(`entityKind`, `entityId`, `field`))"
        )
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `sync_state` (`entityKind` TEXT NOT NULL, `entityId` TEXT NOT NULL, " +
                "`remoteFileId` TEXT, `syncedAt` INTEGER NOT NULL, `contentHash` TEXT, `remoteMd5` TEXT, " +
                "`baseTextHash` TEXT, PRIMARY KEY(`entityKind`, `entityId`))"
        )
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `note_conflicts` (`noteId` TEXT NOT NULL, `textHash` TEXT NOT NULL, " +
                "`text` TEXT NOT NULL, `writtenAt` INTEGER NOT NULL, `deviceId` TEXT NOT NULL, " +
                "`detectedAt` INTEGER NOT NULL, PRIMARY KEY(`noteId`, `textHash`))"
        )
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `pending_remote_deletes` (`entityKind` TEXT NOT NULL, `entityId` TEXT NOT NULL, " +
                "`remoteFileId` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`entityKind`, `entityId`))"
        )
    }
}

/** Version 9: a session can say which earlier session it continues. A plain new nullable column; nothing is rewritten. */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN continuesTimenoteId TEXT DEFAULT NULL")
    }
}

/** Version 10: a session can hold its intention, whether it was met, a rating and a reflection. Four new nullable columns. */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN intention TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN intentionOutcome TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN rating INTEGER DEFAULT NULL")
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN reflection TEXT DEFAULT NULL")
    }
}

/** Version 11: time goals, kept on this device. One new table; nothing existing is touched. */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `goals` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `targetId` TEXT, `period` TEXT NOT NULL, " +
                "`targetMinutes` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
    }
}

/** Version 12: how energetic the person felt at the start of a session (1 to 5). One new nullable column. */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE timenotes ADD COLUMN energy INTEGER DEFAULT NULL")
    }
}

/** Version 13: project settings on a folder (time budget, deadline, archived). Three new columns, old rows keep their values. */
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE project_folders ADD COLUMN budgetHours INTEGER DEFAULT NULL")
        connection.execSQL("ALTER TABLE project_folders ADD COLUMN deadlineDay INTEGER DEFAULT NULL")
        connection.execSQL("ALTER TABLE project_folders ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
    }
}

/** Version 14: session templates, kept on this device. One new table; nothing existing is touched. */
val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `templates` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `title` TEXT NOT NULL, `folderId` TEXT, " +
                "`tagIdsJson` TEXT NOT NULL, `focusMinutes` INTEGER, `checklist` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
    }
}

/** Version 15: the Inbox of quick notes, kept on this device. One new table; nothing existing is touched. */
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("CREATE TABLE IF NOT EXISTS `inbox_items` (`id` TEXT NOT NULL, `text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
    }
}

/** Version 16: the day pages (a note, tomorrow's plan, the shutdown mark), kept on this device. One new table; nothing existing is touched. */
val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `day_pages` (`day` INTEGER NOT NULL, `note` TEXT NOT NULL, `planTitle` TEXT, `planFolderId` TEXT, " +
                "`shutdownAt` INTEGER, PRIMARY KEY(`day`))"
        )
    }
}

/**
 * Version 17: columns of features that were taken out before they were ever released (intention, reflection, energy, a folder's
 * budget and deadline). Only those columns go; every other value stays as it is.
 */
val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(connection: SQLiteConnection) {
        listOf("intention", "intentionOutcome", "reflection", "energy").forEach { connection.execSQL("ALTER TABLE timenotes DROP COLUMN $it") }
        listOf("budgetHours", "deadlineDay").forEach { connection.execSQL("ALTER TABLE project_folders DROP COLUMN $it") }
        connection.execSQL(
            "DELETE FROM field_versions WHERE field IN ('intention', 'intentionOutcome', 'reflection', 'energy', 'budgetHours', 'deadline')"
        )
    }
}

/** Version 18: the 1 to 5 star rating of a session was taken out before it was ever released. Only its column goes. */
val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE timenotes DROP COLUMN rating")
        connection.execSQL("DELETE FROM field_versions WHERE field = 'rating'")
    }
}

/** Every migration, registered in one place so a new one can't be forgotten in MainActivity. */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(
    MIGRATION_2_3,
    MIGRATION_3_4,
    MIGRATION_4_5,
    MIGRATION_5_6,
    MIGRATION_6_7,
    MIGRATION_7_8,
    MIGRATION_8_9,
    MIGRATION_9_10,
    MIGRATION_10_11,
    MIGRATION_11_12,
    MIGRATION_12_13,
    MIGRATION_13_14,
    MIGRATION_14_15,
    MIGRATION_15_16,
    MIGRATION_16_17,
    MIGRATION_17_18,
)
