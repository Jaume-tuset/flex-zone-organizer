package com.flexzone.organizer.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** v4: stops copied from the user's itinerary. Addresses are personal data: local only, never synced yet. */
@Entity(tableName = "delivery_stop", indices = [Index("work_date")])
data class DeliveryStopEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "work_date") val workDate: String,
    @ColumnInfo(name = "sequence") val sequence: Int,
    @ColumnInfo(name = "address") val address: String,
    @ColumnInfo(name = "bag_codes") val bagCodes: String?,
    @ColumnInfo(name = "package_count") val packageCount: Int?,
    @ColumnInfo(name = "mass_delivery") val massDelivery: Boolean,
    @ColumnInfo(name = "urgent") val urgent: Boolean,
    @ColumnInfo(name = "needs_password") val needsPassword: Boolean,
    @ColumnInfo(name = "version") val version: Long,
    @ColumnInfo(name = "updated_at") val updatedAtEpochMs: Long,
    @ColumnInfo(name = "deleted_at") val deletedAtEpochMs: Long?,
    // v5: PENDING | DELIVERED | NOT_DELIVERED; default lets the AutoMigration fill existing rows.
    @ColumnInfo(name = "status", defaultValue = "PENDING") val status: String = "PENDING",
    // v7
    @ColumnInfo(name = "hub", defaultValue = "0") val hub: Boolean = false,
    @ColumnInfo(name = "business_hours", defaultValue = "0") val businessHours: Boolean = false,
    @ColumnInfo(name = "instruction") val instruction: String? = null,
    @ColumnInfo(name = "recipient") val recipient: String? = null,
    @ColumnInfo(name = "lat") val lat: Double? = null,
    @ColumnInfo(name = "lng") val lng: Double? = null,
    // v8: user split from a joint group; shop opening hours typed by the user.
    @ColumnInfo(name = "separate", defaultValue = "0") val separate: Boolean = false,
    @ColumnInfo(name = "shop_hours") val shopHours: String? = null,
)

/** v4: per-address memory (photo + notes), keyed by the normalized address. */
@Entity(tableName = "place_info")
data class PlaceInfoEntity(
    @PrimaryKey @ColumnInfo(name = "address_key") val addressKey: String,
    @ColumnInfo(name = "photo_id") val photoId: String?,
    @ColumnInfo(name = "notes") val notes: String?,
    @ColumnInfo(name = "updated_at") val updatedAtEpochMs: Long,
)

/** v4: editable rules/procedures block. */
@Entity(tableName = "rule_note")
data class RuleNoteEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "body") val body: String,
    @ColumnInfo(name = "position") val position: Int,
    @ColumnInfo(name = "version") val version: Long,
    @ColumnInfo(name = "updated_at") val updatedAtEpochMs: Long,
    @ColumnInfo(name = "deleted_at") val deletedAtEpochMs: Long?,
)

@Dao
interface StopsDao {
    @Query("SELECT * FROM delivery_stop WHERE work_date = :isoDate AND deleted_at IS NULL ORDER BY sequence")
    fun observeDay(isoDate: String): Flow<List<DeliveryStopEntity>>

    @Query("SELECT * FROM delivery_stop WHERE id = :id")
    suspend fun find(id: String): DeliveryStopEntity?

    @Query("SELECT COALESCE(MAX(sequence), 0) FROM delivery_stop WHERE work_date = :isoDate AND deleted_at IS NULL")
    suspend fun maxSequence(isoDate: String): Int

    @Upsert
    suspend fun upsertAll(items: List<DeliveryStopEntity>)

    @Query("UPDATE delivery_stop SET deleted_at = :now, updated_at = :now, version = version + 1 WHERE id = :id")
    suspend fun softDelete(id: String, now: Long)

    @Query("UPDATE delivery_stop SET status = :status, updated_at = :now, version = version + 1 WHERE id = :id")
    suspend fun setStatus(id: String, status: String, now: Long)

    @Query("UPDATE delivery_stop SET lat = :lat, lng = :lng WHERE id = :id")
    suspend fun setLocation(id: String, lat: Double, lng: Double)

    @Query("UPDATE delivery_stop SET sequence = :sequence, updated_at = :now WHERE id = :id")
    suspend fun setSequence(id: String, sequence: Int, now: Long)

    /** Customer names never outlive their working day. */
    @Query("UPDATE delivery_stop SET recipient = NULL WHERE recipient IS NOT NULL AND work_date < :todayIso")
    suspend fun purgeRecipientsBefore(todayIso: String)

    @Query("SELECT * FROM place_info WHERE address_key = :key")
    fun observePlace(key: String): Flow<PlaceInfoEntity?>

    @Query("SELECT * FROM place_info WHERE address_key = :key")
    suspend fun findPlace(key: String): PlaceInfoEntity?

    @Upsert
    suspend fun upsertPlace(place: PlaceInfoEntity)

    @Query("SELECT * FROM rule_note WHERE deleted_at IS NULL ORDER BY position")
    fun observeRules(): Flow<List<RuleNoteEntity>>

    @Query("SELECT COUNT(*) FROM rule_note WHERE deleted_at IS NULL")
    suspend fun ruleCount(): Int

    @Upsert
    suspend fun upsertRules(items: List<RuleNoteEntity>)

    @Query("UPDATE rule_note SET deleted_at = :now, updated_at = :now, version = version + 1 WHERE id = :id")
    suspend fun softDeleteRule(id: String, now: Long)
}
