package com.flexzone.organizer.data.local

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * Local source of truth. Schema JSON is exported to app/schemas/ and committed.
 *
 * Migration strategy: every version bump MUST add an explicit [Migration] to
 * [FzoMigrations.ALL] or an [AutoMigration], plus a MigrationTestHelper test.
 * Destructive fallback is NOT enabled: losing a worker's local data is unacceptable.
 *
 * History:
 *  v1 (Sprint 1): sync_outbox
 *  v2 (Sprint 2): work_schedule, checklist_item, checklist_check, shared_image (AutoMigration: new tables only)
 *  v3 (Sprint 3): warehouse_reference; work_schedule.vehicle_label, .access_code_enc (AutoMigration: additive)
 *  v4 (Sprint 4): delivery_stop, place_info, rule_note (AutoMigration: new tables only)
 *  v5 (Sprint 5): delivery_stop.status (AutoMigration: column with default PENDING)
 *  v6 (Sprint 6): secure_note (AutoMigration: new table)
 *  v7 (Sprint 7): delivery_stop.hub, .business_hours, .instruction, .recipient, .lat, .lng (AutoMigration: additive)
 */
@Database(
    entities = [
        OutboxEntity::class,
        WorkScheduleEntity::class,
        ChecklistItemEntity::class,
        ChecklistCheckEntity::class,
        SharedImageEntity::class,
        WarehouseReferenceEntity::class,
        DeliveryStopEntity::class,
        PlaceInfoEntity::class,
        RuleNoteEntity::class,
        SecureNoteEntity::class,
    ],
    version = FzoDatabase.VERSION,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8)],
)
abstract class FzoDatabase : RoomDatabase() {
    abstract fun outboxDao(): OutboxDao
    abstract fun workScheduleDao(): WorkScheduleDao
    abstract fun checklistDao(): ChecklistDao
    abstract fun sharedImageDao(): SharedImageDao
    abstract fun warehouseReferenceDao(): WarehouseReferenceDao
    abstract fun stopsDao(): StopsDao
    abstract fun secureNoteDao(): SecureNoteDao

    companion object {
        const val VERSION = 8
        const val NAME = "fzo.db"
    }
}

object FzoMigrations {
    /** Manual migrations. Empty: v1→v2 is an AutoMigration (additive tables only). */
    val ALL: Array<Migration> = emptyArray()
}
