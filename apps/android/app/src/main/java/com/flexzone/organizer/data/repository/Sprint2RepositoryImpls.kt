package com.flexzone.organizer.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.flexzone.organizer.data.local.ChecklistCheckEntity
import com.flexzone.organizer.data.local.ChecklistDao
import com.flexzone.organizer.data.local.ChecklistItemEntity
import com.flexzone.organizer.data.local.SharedImageDao
import com.flexzone.organizer.data.local.SharedImageEntity
import com.flexzone.organizer.data.local.WorkScheduleDao
import com.flexzone.organizer.data.local.WorkScheduleEntity
import com.flexzone.organizer.data.local.WarehouseReferenceDao
import com.flexzone.organizer.data.local.WarehouseReferenceEntity
import com.flexzone.organizer.data.security.SecretCipher
import com.flexzone.organizer.domain.model.AccessCodeChange
import com.flexzone.organizer.domain.model.ReferenceKind
import com.flexzone.organizer.domain.model.WarehouseReference
import com.flexzone.organizer.domain.repository.ReferenceRepository
import com.flexzone.organizer.domain.model.ChecklistEntry
import com.flexzone.organizer.domain.model.ChecklistItem
import com.flexzone.organizer.domain.model.SharedImage
import com.flexzone.organizer.domain.model.WorkSchedule
import com.flexzone.organizer.domain.repository.ChecklistRepository
import com.flexzone.organizer.domain.repository.ImageImportResult
import com.flexzone.organizer.domain.repository.ScheduleRepository
import com.flexzone.organizer.domain.repository.SharedImageRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomScheduleRepository @Inject constructor(
    private val dao: WorkScheduleDao,
    private val clock: Clock,
    private val cipher: SecretCipher,
) : ScheduleRepository {

    /** Decrypts only on explicit request; never cached or logged. null when no code is stored. */
    override suspend fun revealAccessCode(id: String): String? =
        dao.findAnyById(id)?.accessCodeEnc?.let(cipher::decrypt)

    override fun observeAll(): Flow<List<WorkSchedule>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeById(id: String): Flow<WorkSchedule?> = dao.observeById(id).map { it?.toDomain() }

    override fun observeNext(from: LocalDate): Flow<WorkSchedule?> =
        dao.observeNext(from.toString()).map { it?.toDomain() }

    override suspend fun save(schedule: WorkSchedule, accessCode: AccessCodeChange) {
        val previous = dao.findAnyById(schedule.id)
        val accessCodeEnc = when (accessCode) {
            AccessCodeChange.Keep -> previous?.accessCodeEnc
            AccessCodeChange.Clear -> null
            is AccessCodeChange.Set -> accessCode.code.trim().takeIf { it.isNotEmpty() }?.let(cipher::encrypt)
        }
        dao.upsert(
            WorkScheduleEntity(
                id = schedule.id,
                workDate = schedule.workDate.toString(),
                startTime = schedule.startTime?.toString(),
                endTime = schedule.endTime?.toString(),
                assignee = schedule.assignee.clean(),
                yardLabel = schedule.yardLabel.clean(),
                positionLabel = schedule.positionLabel.clean(),
                notes = schedule.notes.clean(),
                sourceImageId = schedule.sourceImageId,
                vehicleLabel = schedule.vehicleLabel.clean(),
                accessCodeEnc = accessCodeEnc,
                version = (previous?.version ?: 0) + 1,
                updatedAtEpochMs = clock.millis(),
                deletedAtEpochMs = null,
            ),
        )
    }

    override suspend fun delete(id: String) = dao.softDelete(id, clock.millis())

    override fun newId(): String = UUID.randomUUID().toString()
}

private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

internal fun WorkScheduleEntity.toDomain() = WorkSchedule(
    id = id,
    workDate = LocalDate.parse(workDate),
    startTime = startTime?.let(LocalTime::parse),
    endTime = endTime?.let(LocalTime::parse),
    assignee = assignee,
    yardLabel = yardLabel,
    positionLabel = positionLabel,
    notes = notes,
    sourceImageId = sourceImageId,
    vehicleLabel = vehicleLabel,
    hasAccessCode = accessCodeEnc != null,
)

class RoomReferenceRepository @Inject constructor(
    private val dao: WarehouseReferenceDao,
    private val clock: Clock,
) : ReferenceRepository {

    override fun observeAll(): Flow<List<WarehouseReference>> = dao.observeAll().map { list ->
        list.map { WarehouseReference(it.id, ReferenceKind.valueOf(it.kind), it.label, it.notes) }
    }

    override suspend fun add(items: List<Triple<ReferenceKind, String, String?>>) {
        val now = clock.millis()
        dao.upsertAll(
            items.mapNotNull { (kind, label, notes) ->
                label.clean()?.let { WarehouseReferenceEntity(UUID.randomUUID().toString(), kind.name, it, notes.clean(), 1, now, null) }
            },
        )
    }

    override suspend fun delete(id: String) = dao.softDelete(id, clock.millis())
}

class RoomChecklistRepository @Inject constructor(
    private val dao: ChecklistDao,
    private val clock: Clock,
) : ChecklistRepository {

    override fun observeItems(): Flow<List<ChecklistItem>> = dao.observeItems().map { l -> l.map { it.toDomain() } }

    override fun observeDay(date: LocalDate): Flow<List<ChecklistEntry>> =
        combine(dao.observeItems(), dao.observeCheckedIds(date.toString())) { items, checked ->
            val set = checked.toSet()
            items.filter { it.enabled }.map { ChecklistEntry(it.toDomain(), it.id in set) }
        }

    override suspend fun addItem(title: String) = addItems(listOf(title))

    override suspend fun addItems(titles: List<String>) {
        val clean = titles.mapNotNull { it.trim().takeIf(String::isNotEmpty) }
        if (clean.isEmpty()) return
        val start = dao.items().size
        val now = clock.millis()
        dao.upsertAll(
            clean.mapIndexed { i, t ->
                ChecklistItemEntity(UUID.randomUUID().toString(), t, start + i, true, 1, now, null)
            },
        )
    }

    override suspend fun rename(id: String, title: String) {
        val t = title.trim()
        if (t.isNotEmpty()) dao.rename(id, t, clock.millis())
    }

    override suspend fun setEnabled(id: String, enabled: Boolean) = dao.setEnabled(id, enabled, clock.millis())

    override suspend fun delete(id: String) = dao.softDelete(id, clock.millis())

    override suspend fun move(id: String, up: Boolean) = dao.move(id, up, clock.millis())

    override suspend fun setChecked(date: LocalDate, itemId: String, checked: Boolean) {
        if (checked) dao.check(ChecklistCheckEntity(date.toString(), itemId, clock.millis()))
        else dao.uncheck(date.toString(), itemId)
    }
}

private fun ChecklistItemEntity.toDomain() = ChecklistItem(id, title, position, enabled)

/**
 * Copies shared images into filesDir/shared_images. Private to the app: not visible
 * to other apps, excluded from backups (data_extraction_rules.xml), never uploaded.
 */
class FileSharedImageRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: SharedImageDao,
    private val clock: Clock,
) : SharedImageRepository {

    private val dir: File get() = File(context.filesDir, DIR).apply { mkdirs() }

    override fun fileFor(imageId: String): File = File(dir, imageId)

    override suspend fun import(uri: Uri, declaredMimeType: String?): ImageImportResult = withContext(Dispatchers.IO) {
        val mime = declaredMimeType ?: context.contentResolver.getType(uri)
        if (mime == null || mime !in SUPPORTED_TYPES) return@withContext ImageImportResult.UnsupportedType

        val id = UUID.randomUUID().toString()
        val target = fileFor(id)
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext ImageImportResult.ReadError
            var total = 0L
            input.use { src ->
                target.outputStream().use { dst ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = src.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) {
                            dst.close()
                            target.delete()
                            return@withContext ImageImportResult.TooLarge
                        }
                        dst.write(buffer, 0, n)
                    }
                }
            }
            val now = clock.millis()
            dao.insert(SharedImageEntity(id, mime, total, now))
            ImageImportResult.Imported(SharedImage(id, mime, total, now))
        } catch (e: IOException) {
            target.delete()
            // Only the exception type is logged: never the URI, file name or content.
            Log.w(TAG, "Image import failed: ${e.javaClass.simpleName}")
            ImageImportResult.ReadError
        } catch (e: SecurityException) {
            target.delete()
            Log.w(TAG, "Image import failed: ${e.javaClass.simpleName}")
            ImageImportResult.ReadError
        }
    }

    override suspend fun delete(imageId: String) = withContext(Dispatchers.IO) {
        fileFor(imageId).delete()
        dao.delete(imageId)
    }

    companion object {
        private const val TAG = "FzoImageImport"
        const val DIR = "shared_images"
        const val MAX_BYTES = 20L * 1024 * 1024
        val SUPPORTED_TYPES = setOf("image/jpeg", "image/png", "image/webp")
    }
}

/** Convenience for tests and callers that need the current list once. */
suspend fun ChecklistRepository.currentItems(): List<ChecklistItem> = observeItems().first()
