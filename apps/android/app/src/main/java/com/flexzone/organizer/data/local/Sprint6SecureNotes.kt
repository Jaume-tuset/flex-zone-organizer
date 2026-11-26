package com.flexzone.organizer.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** v6: user's private notes. Title is plain; body is AES-GCM ciphertext (Keystore key). Local only, never synced. */
@Entity(tableName = "secure_note")
data class SecureNoteEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "body_enc") val bodyEnc: String,
    @ColumnInfo(name = "updated_at") val updatedAtEpochMs: Long,
)

@Dao
interface SecureNoteDao {
    @Query("SELECT * FROM secure_note ORDER BY title COLLATE NOCASE")
    fun observeAll(): Flow<List<SecureNoteEntity>>

    @Query("SELECT * FROM secure_note WHERE id = :id")
    suspend fun find(id: String): SecureNoteEntity?

    @Upsert
    suspend fun upsert(note: SecureNoteEntity)

    /** Hard delete: a private note must not leave a tombstone behind. */
    @Query("DELETE FROM secure_note WHERE id = :id")
    suspend fun delete(id: String)
}
