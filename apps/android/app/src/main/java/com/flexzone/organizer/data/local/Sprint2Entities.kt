package com.flexzone.organizer.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Syncable entities carry: client UUID id, version, updated_at and deleted_at (tombstone).
 * Dates are ISO-8601 TEXT (yyyy-MM-dd), times are TEXT (HH:mm): readable, sortable and
 * free of timezone ambiguity for a local working day.
 */

@Entity(tableName = "work_schedule", indices = [Index("work_date")])
data class WorkScheduleEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "work_date") val workDate: String,
    @ColumnInfo(name = "start_time") val startTime: String?,
    @ColumnInfo(name = "end_time") val endTime: String?,
    @ColumnInfo(name = "assignee") val assignee: String?,
    @ColumnInfo(name = "yard_label") val yardLabel: String?,
    @ColumnInfo(name = "position_label") val positionLabel: String?,
    @ColumnInfo(name = "notes") val notes: String?,
    @ColumnInfo(name = "source_image_id") val sourceImageId: String?,
    // v3. Free-text vehicle label; access code as Base64(iv||AES-GCM ciphertext), never plaintext.
    @ColumnInfo(name = "vehicle_label") val vehicleLabel: String? = null,
    @ColumnInfo(name = "access_code_enc") val accessCodeEnc: String? = null,
    @ColumnInfo(name = "version") val version: Long,
    @ColumnInfo(name = "updated_at") val updatedAtEpochMs: Long,
    @ColumnInfo(name = "deleted_at") val deletedAtEpochMs: Long?,
)

@Entity(tableName = "checklist_item", indices = [Index("position")])
data class ChecklistItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "position") val position: Int,
    @ColumnInfo(name = "enabled") val enabled: Boolean,
    @ColumnInfo(name = "version") val version: Long,
    @ColumnInfo(name = "updated_at") val updatedAtEpochMs: Long,
    @ColumnInfo(name = "deleted_at") val deletedAtEpochMs: Long?,
)

/** A tick on a checklist item for one working day. Row exists = checked. */
@Entity(
    tableName = "checklist_check",
    primaryKeys = ["work_date", "item_id"],
    foreignKeys = [
        ForeignKey(
            entity = ChecklistItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("item_id")],
)
data class ChecklistCheckEntity(
    @ColumnInfo(name = "work_date") val workDate: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "checked_at") val checkedAtEpochMs: Long,
)

/** Metadata of an image stored in app-private files (filesDir/shared_images/<id>). Local only. */
@Entity(tableName = "shared_image")
data class SharedImageEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "received_at") val receivedAtEpochMs: Long,
)
