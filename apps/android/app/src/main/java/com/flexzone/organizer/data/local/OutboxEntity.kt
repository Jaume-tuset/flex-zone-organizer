package com.flexzone.organizer.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Outbox pattern foundation: one row per local change that must later be pushed
 * to the sync service. In Sprint 1 no feature writes here yet, so the table is
 * empty and the UI correctly reports "no pending changes".
 *
 * Rules (see docs/DATABASE.md):
 * - [id] is a client-generated UUID and doubles as the idempotency key.
 * - [payloadJson] must never contain access codes in clear text.
 * - [lastErrorCode] stores a short machine code, never a raw server message.
 */
@Entity(
    tableName = "sync_outbox",
    indices = [Index(value = ["status"]), Index(value = ["entity_type", "entity_id"])],
)
data class OutboxEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    @ColumnInfo(name = "operation") val operation: String,
    @ColumnInfo(name = "payload_json") val payloadJson: String?,
    @ColumnInfo(name = "base_version") val baseVersion: Long?,
    @ColumnInfo(name = "created_at") val createdAtEpochMs: Long,
    @ColumnInfo(name = "attempt_count") val attemptCount: Int = 0,
    @ColumnInfo(name = "last_error_code") val lastErrorCode: String? = null,
    @ColumnInfo(name = "status") val status: String = STATUS_PENDING,
) {
    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_FAILED = "FAILED"

        const val OPERATION_UPSERT = "UPSERT"
        const val OPERATION_DELETE = "DELETE"
    }
}
