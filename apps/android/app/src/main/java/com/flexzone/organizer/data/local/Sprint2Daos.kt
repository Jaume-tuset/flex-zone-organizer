package com.flexzone.organizer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkScheduleDao {
    @Query("SELECT * FROM work_schedule WHERE deleted_at IS NULL ORDER BY work_date ASC, start_time ASC")
    fun observeAll(): Flow<List<WorkScheduleEntity>>

    @Query("SELECT * FROM work_schedule WHERE id = :id AND deleted_at IS NULL")
    fun observeById(id: String): Flow<WorkScheduleEntity?>

    @Query("SELECT * FROM work_schedule WHERE id = :id")
    suspend fun findAnyById(id: String): WorkScheduleEntity?

    @Query(
        "SELECT * FROM work_schedule WHERE deleted_at IS NULL AND work_date >= :fromIsoDate " +
            "ORDER BY work_date ASC, start_time ASC LIMIT 1",
    )
    fun observeNext(fromIsoDate: String): Flow<WorkScheduleEntity?>

    @Upsert
    suspend fun upsert(entity: WorkScheduleEntity)

    @Query("UPDATE work_schedule SET deleted_at = :now, updated_at = :now, version = version + 1 WHERE id = :id")
    suspend fun softDelete(id: String, now: Long)
}

@Dao
interface ChecklistDao {
    @Query("SELECT * FROM checklist_item WHERE deleted_at IS NULL ORDER BY position ASC")
    fun observeItems(): Flow<List<ChecklistItemEntity>>

    @Query("SELECT * FROM checklist_item WHERE deleted_at IS NULL ORDER BY position ASC")
    suspend fun items(): List<ChecklistItemEntity>

    @Query("SELECT item_id FROM checklist_check WHERE work_date = :isoDate")
    fun observeCheckedIds(isoDate: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: ChecklistItemEntity)

    @Upsert
    suspend fun upsertAll(items: List<ChecklistItemEntity>)

    @Query("UPDATE checklist_item SET title = :title, updated_at = :now, version = version + 1 WHERE id = :id")
    suspend fun rename(id: String, title: String, now: Long)

    @Query("UPDATE checklist_item SET enabled = :enabled, updated_at = :now, version = version + 1 WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean, now: Long)

    @Query("UPDATE checklist_item SET deleted_at = :now, updated_at = :now, version = version + 1 WHERE id = :id")
    suspend fun softDelete(id: String, now: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun check(entity: ChecklistCheckEntity)

    @Query("DELETE FROM checklist_check WHERE work_date = :isoDate AND item_id = :itemId")
    suspend fun uncheck(isoDate: String, itemId: String)

    /** Swaps [id] with its neighbour and renumbers positions densely (0..n-1). */
    @Transaction
    suspend fun move(id: String, up: Boolean, now: Long) {
        val list = items().toMutableList()
        val index = list.indexOfFirst { it.id == id }
        val target = if (up) index - 1 else index + 1
        if (index < 0 || target !in list.indices) return
        val moved = list.removeAt(index)
        list.add(target, moved)
        val changed = list.mapIndexedNotNull { pos, item ->
            if (item.position == pos) null else item.copy(position = pos, updatedAtEpochMs = now, version = item.version + 1)
        }
        upsertAll(changed)
    }
}

@Dao
interface SharedImageDao {
    @Insert
    suspend fun insert(entity: SharedImageEntity)

    @Query("SELECT * FROM shared_image WHERE id = :id")
    suspend fun find(id: String): SharedImageEntity?

    @Query("DELETE FROM shared_image WHERE id = :id")
    suspend fun delete(id: String)
}
