package com.flexzone.organizer.data.repository

import android.content.Context
import android.net.Uri
import com.flexzone.organizer.data.local.ChecklistCheckEntity
import com.flexzone.organizer.data.local.ChecklistDao
import com.flexzone.organizer.data.local.ChecklistItemEntity
import com.flexzone.organizer.data.local.SharedImageDao
import com.flexzone.organizer.data.local.SharedImageEntity
import com.flexzone.organizer.data.local.WorkScheduleDao
import com.flexzone.organizer.data.local.WorkScheduleEntity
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
) : ScheduleRepository {

    override fun observeAll(): Flow<List<WorkSchedule>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeById(id: String): Flow<WorkSchedule?> = dao.observeById(id).map { it?.toDomain() }

    override fun observeNext(from: LocalDate): Flow<WorkSchedule?> =
        dao.observeNext(from.toString()).map { it?.toDomain() }

    override suspend fun save(schedule: WorkSchedule) {
        val previous = dao.findAnyById(schedule.id)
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
)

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
        } catch (_: IOException) {
            target.delete()
            ImageImportResult.ReadError
        } catch (_: SecurityException) {
            target.delete()
            ImageImportResult.ReadError
        }
    }

    override suspend fun delete(imageId: String) = withContext(Dispatchers.IO) {
        fileFor(imageId).delete()
        dao.delete(imageId)
    }

    companion object {
        const val DIR = "shared_images"
        const val MAX_BYTES = 20L * 1024 * 1024
        val SUPPORTED_TYPES = setOf("image/jpeg", "image/png", "image/webp")
    }
}

/** Placeholder until ML Kit is integrated: honestly reports that OCR is unavailable. */
class UnavailableTextRecognizer @Inject constructor() : com.flexzone.organizer.domain.ocr.TextRecognizer {
    override val isAvailable: Boolean = false
    override suspend fun recognize(imageId: String): com.flexzone.organizer.domain.ocr.OcrText =
        throw UnsupportedOperationException("OCR no disponible todavía")
}

/** Convenience for tests and callers that need the current list once. */
suspend fun ChecklistRepository.currentItems(): List<ChecklistItem> = observeItems().first()
