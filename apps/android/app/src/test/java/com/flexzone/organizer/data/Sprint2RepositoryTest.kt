package com.flexzone.organizer.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flexzone.organizer.data.local.FzoDatabase
import com.flexzone.organizer.data.repository.FileSharedImageRepository
import com.flexzone.organizer.data.repository.RoomChecklistRepository
import com.flexzone.organizer.data.repository.RoomScheduleRepository
import com.flexzone.organizer.domain.model.WorkSchedule
import com.flexzone.organizer.domain.repository.ImageImportResult
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Sprint2RepositoryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock = Clock.fixed(Instant.parse("2026-11-16T10:00:00Z"), ZoneId.of("Europe/Madrid"))
    private val today = LocalDate.of(2026, 11, 16)
    private lateinit var db: FzoDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, FzoDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    private fun schedule(id: String, date: LocalDate, yard: String? = " Norte ") = WorkSchedule(
        id, date, LocalTime.of(7, 30), LocalTime.of(15, 0), null, yard, "  ", null, null,
    )

    @Test
    fun scheduleSaveUpdateAndSoftDelete() = runTest {
        val repo = RoomScheduleRepository(db.workScheduleDao(), clock)
        repo.save(schedule("a", today.plusDays(1)))
        repo.save(schedule("b", today.minusDays(1)))

        val all = repo.observeAll().first()
        assertEquals(listOf("b", "a"), all.map { it.id })
        assertEquals("Norte", all[1].yardLabel) // trimmed
        assertNull(all[1].positionLabel) // blank → null
        assertEquals("a", repo.observeNext(today).first()?.id)

        repo.save(schedule("a", today.plusDays(1), yard = "Sur"))
        assertEquals(2L, db.workScheduleDao().findAnyById("a")?.version)

        repo.delete("a")
        assertEquals(listOf("b"), repo.observeAll().first().map { it.id })
        assertNull(repo.observeNext(today).first())
        // Tombstone kept for future sync.
        assertTrue(db.workScheduleDao().findAnyById("a")?.deletedAtEpochMs != null)
    }

    @Test
    fun checklistCrudReorderAndDailyChecks() = runTest {
        val repo = RoomChecklistRepository(db.checklistDao(), clock)
        repo.addItems(listOf("Uno", " ", "Dos", "Tres"))
        var items = repo.observeItems().first()
        assertEquals(listOf("Uno", "Dos", "Tres"), items.map { it.title })

        repo.move(items[2].id, up = true)
        assertEquals(listOf("Uno", "Tres", "Dos"), repo.observeItems().first().map { it.title })
        repo.move(items[0].id, up = true) // already first: no-op
        assertEquals(listOf(0, 1, 2), repo.observeItems().first().map { it.position })

        items = repo.observeItems().first()
        repo.rename(items[0].id, "Uno bis")
        repo.setEnabled(items[1].id, false)
        repo.setChecked(today, items[0].id, true)

        val day = repo.observeDay(today).first()
        assertEquals(listOf("Uno bis", "Dos"), day.map { it.item.title }) // disabled hidden
        assertTrue(day.first().checked)
        assertFalse(repo.observeDay(today.plusDays(1)).first().first().checked) // per-day state

        repo.setChecked(today, items[0].id, false)
        assertFalse(repo.observeDay(today).first().first().checked)

        repo.delete(items[2].id)
        assertEquals(listOf("Uno bis", "Tres"), repo.observeItems().first().map { it.title })
    }

    @Test
    fun imageImportCopiesIntoPrivateStorageAndRejectsUnsupportedTypes() = runTest {
        val repo = FileSharedImageRepository(context, db.sharedImageDao(), clock)
        val source = File(context.cacheDir, "shot.png").apply { writeBytes(ByteArray(1234) { 7 }) }

        val result = repo.import(Uri.fromFile(source), "image/png")
        assertTrue(result is ImageImportResult.Imported)
        val image = (result as ImageImportResult.Imported).image
        val stored = repo.fileFor(image.id)
        assertEquals(1234L, stored.length())
        assertTrue(stored.path.startsWith(context.filesDir.path))
        assertEquals(1234L, db.sharedImageDao().find(image.id)?.sizeBytes)

        assertEquals(ImageImportResult.UnsupportedType, repo.import(Uri.fromFile(source), "application/pdf"))

        repo.delete(image.id)
        assertFalse(stored.exists())
        assertNull(db.sharedImageDao().find(image.id))
    }
}
