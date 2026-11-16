package com.flexzone.organizer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OutboxDao {

    /** Same id twice is ignored: enqueueing is idempotent. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueue(entry: OutboxEntity): Long

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE status = :status")
    fun observeCountByStatus(status: String): Flow<Int>

    @Query("SELECT * FROM sync_outbox WHERE status = 'PENDING' ORDER BY created_at ASC LIMIT :limit")
    suspend fun nextPending(limit: Int): List<OutboxEntity>

    @Query(
        "UPDATE sync_outbox SET status = 'FAILED', attempt_count = attempt_count + 1, " +
            "last_error_code = :errorCode WHERE id = :id",
    )
    suspend fun markFailed(id: String, errorCode: String)

    /** Called only after the server has acknowledged the change. */
    @Query("DELETE FROM sync_outbox WHERE id = :id")
    suspend fun remove(id: String)
}
