package com.flexzone.organizer.domain.repository

import android.net.Uri
import com.flexzone.organizer.domain.model.AccessCodeChange
import com.flexzone.organizer.domain.model.ReferenceKind
import com.flexzone.organizer.domain.model.WarehouseReference
import com.flexzone.organizer.domain.model.ChecklistEntry
import com.flexzone.organizer.domain.model.ChecklistItem
import com.flexzone.organizer.domain.model.SharedImage
import com.flexzone.organizer.domain.model.WorkSchedule
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface ScheduleRepository {
    /** Non-deleted schedules, nearest date first. */
    fun observeAll(): Flow<List<WorkSchedule>>
    fun observeById(id: String): Flow<WorkSchedule?>
    /** Next schedule on or after [from]. */
    fun observeNext(from: LocalDate): Flow<WorkSchedule?>
    suspend fun save(schedule: WorkSchedule, accessCode: AccessCodeChange = AccessCodeChange.Keep)
    /** Decrypts the stored access code on explicit user request. */
    suspend fun revealAccessCode(id: String): String?
    /** Soft delete (tombstone) so a future sync can propagate it. */
    suspend fun delete(id: String)
    fun newId(): String
}

interface ChecklistRepository {
    fun observeItems(): Flow<List<ChecklistItem>>
    /** Enabled items for [date] with their ticked state. */
    fun observeDay(date: LocalDate): Flow<List<ChecklistEntry>>
    suspend fun addItem(title: String)
    suspend fun addItems(titles: List<String>)
    suspend fun rename(id: String, title: String)
    suspend fun setEnabled(id: String, enabled: Boolean)
    suspend fun delete(id: String)
    /** Moves an item one step; no-op at the edges. */
    suspend fun move(id: String, up: Boolean)
    suspend fun setChecked(date: LocalDate, itemId: String, checked: Boolean)
}

interface ReferenceRepository {
    fun observeAll(): Flow<List<WarehouseReference>>
    /** (kind, label, notes); blank labels are skipped. */
    suspend fun add(items: List<Triple<ReferenceKind, String, String?>>)
    suspend fun delete(id: String)
}

sealed interface ImageImportResult {
    data class Imported(val image: SharedImage) : ImageImportResult
    data object UnsupportedType : ImageImportResult
    data object TooLarge : ImageImportResult
    data object ReadError : ImageImportResult
}

interface SharedImageRepository {
    /** Copies a shared content Uri into app-private storage. Never uploads anything. */
    suspend fun import(uri: Uri, declaredMimeType: String?): ImageImportResult
    fun fileFor(imageId: String): File
    suspend fun delete(imageId: String)
}
