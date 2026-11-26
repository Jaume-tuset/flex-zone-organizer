package com.flexzone.organizer.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** v3: user-configurable warehouse labels (yards, positions, other codes). Syncable shape. */
@Entity(tableName = "warehouse_reference", indices = [Index("kind")])
data class WarehouseReferenceEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "label") val label: String,
    @ColumnInfo(name = "notes") val notes: String?,
    @ColumnInfo(name = "version") val version: Long,
    @ColumnInfo(name = "updated_at") val updatedAtEpochMs: Long,
    @ColumnInfo(name = "deleted_at") val deletedAtEpochMs: Long?,
)

@Dao
interface WarehouseReferenceDao {
    @Query("SELECT * FROM warehouse_reference WHERE deleted_at IS NULL ORDER BY kind, label COLLATE NOCASE")
    fun observeAll(): Flow<List<WarehouseReferenceEntity>>

    @Upsert
    suspend fun upsertAll(items: List<WarehouseReferenceEntity>)

    @Query("UPDATE warehouse_reference SET deleted_at = :now, updated_at = :now, version = version + 1 WHERE id = :id")
    suspend fun softDelete(id: String, now: Long)
}
