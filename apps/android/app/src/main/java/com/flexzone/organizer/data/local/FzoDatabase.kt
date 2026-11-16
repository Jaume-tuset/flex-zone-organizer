package com.flexzone.organizer.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * Local source of truth. Schema JSON is exported to app/schemas/ and committed.
 *
 * Migration strategy: every version bump MUST add an explicit [Migration] to
 * [FzoMigrations.ALL] (or an AutoMigration) plus a MigrationTestHelper test.
 * Destructive fallback is NOT enabled: losing a worker's local data is unacceptable.
 */
@Database(
    entities = [OutboxEntity::class],
    version = FzoDatabase.VERSION,
    exportSchema = true,
)
abstract class FzoDatabase : RoomDatabase() {
    abstract fun outboxDao(): OutboxDao

    companion object {
        const val VERSION = 1
        const val NAME = "fzo.db"
    }
}

object FzoMigrations {
    /** Empty while the database is at version 1. */
    val ALL: Array<Migration> = emptyArray()
}
