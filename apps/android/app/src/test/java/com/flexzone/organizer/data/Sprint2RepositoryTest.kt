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
import com.flexzone.organizer.domain.model.AccessCodeChange
import com.flexzone.organizer.domain.model.ReferenceKind
import com.flexzone.organizer.data.repository.RoomReferenceRepository
import com.flexzone.organizer.data.repository.StopsRepository
import com.flexzone.organizer.domain.ocr.StopSuggestion
import com.flexzone.organizer.data.security.AesGcmCipher
import javax.crypto.KeyGenerator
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
        val repo = RoomScheduleRepository(db.workScheduleDao(), clock, testCipher())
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
    fun accessCodeIsStoredEncryptedAndOnlyRevealedOnRequest() = runTest {
        val repo = RoomScheduleRepository(db.workScheduleDao(), clock, testCipher())
        repo.save(schedule("a", today), AccessCodeChange.Set(" 4821# "))
        val raw = db.workScheduleDao().findAnyById("a")!!.accessCodeEnc!!
        assertFalse(raw.contains("4821")) // never plaintext at rest
        assertTrue(repo.observeAll().first().single().hasAccessCode)
        assertEquals("4821#", repo.revealAccessCode("a"))

        repo.save(schedule("a", today, yard = "Sur")) // default Keep
        assertEquals("4821#", repo.revealAccessCode("a"))

        repo.save(schedule("a", today), AccessCodeChange.Clear)
        assertNull(repo.revealAccessCode("a"))
        assertFalse(repo.observeAll().first().single().hasAccessCode)
    }

    @Test
    fun cipherUsesFreshIvAndRejectsTamperedData() {
        val cipher = testCipher()
        val a = cipher.encrypt("1234")
        assertTrue(a != cipher.encrypt("1234")) // random IV per value
        assertEquals("1234", cipher.decrypt(a))
        val bytes = android.util.Base64.decode(a, android.util.Base64.NO_WRAP)
        bytes[bytes.size - 1] = (bytes.last() + 1).toByte()
        val tampered = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        assertTrue(runCatching { cipher.decrypt(tampered) }.isFailure) // GCM tag check
    }

    @Test
    fun referencesAddSkipBlankAndSoftDelete() = runTest {
        val repo = RoomReferenceRepository(db.warehouseReferenceDao(), clock)
        repo.add(listOf(Triple(ReferenceKind.YARD, " Patio Norte (A-B) ", null), Triple(ReferenceKind.OTHER, "  ", null), Triple(ReferenceKind.OTHER, "A17", "Significado sin confirmar")))
        val refs = repo.observeAll().first()
        assertEquals(listOf("A17", "Patio Norte (A-B)"), refs.map { it.label }) // OTHER < YARD by kind
        repo.delete(refs.first().id)
        assertEquals(listOf("Patio Norte (A-B)"), repo.observeAll().first().map { it.label })
    }

    @Test
    fun stopsAppendInOrderAndPlaceMemoryIsSharedByAddress() = runTest {
        val repo = StopsRepository(db.stopsDao(), clock)
        repo.addAll(today, listOf(StopSuggestion("Calle A 1", "A1", 2, true, false, false), StopSuggestion(" ", null, null, false, false, false)))
        repo.addAll(today, listOf(StopSuggestion("Calle B 2", null, null, false, true, true)))
        val stops = repo.observeDay(today).first()
        assertEquals(listOf(1 to "Calle A 1", 2 to "Calle B 2"), stops.map { it.sequence to it.address }) // blank skipped
        assertTrue(stops[1].urgent && stops[1].needsPassword)
        assertTrue(repo.observeDay(today.plusDays(1)).first().isEmpty())

        repo.setPlaceNotes("calle a 1", "Portal por detrás")
        assertNull(repo.setPlacePhoto("CALLE  A 1", "photo-1"))
        assertEquals("photo-1", repo.setPlacePhoto("Calle A 1", "photo-2")) // returns the replaced photo
        val place = repo.observePlace("Calle A 1").first()!!
        assertEquals("Portal por detrás", place.notes)
        assertEquals("photo-2", place.photoId)

        repo.delete(stops[0].id)
        assertEquals(listOf("Calle B 2"), repo.observeDay(today).first().map { it.address })
    }

    @Test
    fun stopStatusIsSetOnlyByTheUserAndSurvivesEdits() = runTest {
        val repo = StopsRepository(db.stopsDao(), clock)
        repo.addAll(today, listOf(StopSuggestion("Calle A 1", null, null, false, false, false)))
        val stop = repo.observeDay(today).first().single()
        assertEquals(com.flexzone.organizer.domain.model.StopStatus.PENDING, stop.status)
        repo.setStatus(stop.id, com.flexzone.organizer.domain.model.StopStatus.NOT_DELIVERED)
        repo.save(repo.find(stop.id)!!.copy(address = "Calle A 1 bis")) // editing keeps the status
        val edited = repo.observeDay(today).first().single()
        assertEquals(com.flexzone.organizer.domain.model.StopStatus.NOT_DELIVERED, edited.status)
        assertTrue(repo.observeDay(today.plusDays(1)).first().isEmpty()) // never moved to another day
    }

    @Test
    fun secureNotesAreEncryptedAndHardDeleted() = runTest {
        val repo = com.flexzone.organizer.data.repository.SecureNotesRepository(db.secureNoteDao(), testCipher(), clock)
        repo.save(null, "Cuenta de prueba", "usuario-ficticio / clave-ficticia-123")
        val (id, title) = repo.observeTitles().first().single()
        assertEquals("Cuenta de prueba", title)
        assertFalse(db.secureNoteDao().find(id)!!.bodyEnc.contains("ficticia")) // never plaintext at rest
        assertEquals("usuario-ficticio / clave-ficticia-123", repo.reveal(id))
        repo.delete(id)
        assertNull(db.secureNoteDao().find(id)) // no tombstone left
    }

    @Test
    fun recipientNamesAreErasedAfterTheirDayAndOrderCanBeApplied() = runTest {
        val repo = StopsRepository(db.stopsDao(), clock)
        repo.addAll(today.minusDays(1), listOf(StopSuggestion("Calle A 1", null, null, false, false, false, recipient = "Nombre Ficticio")))
        repo.addAll(today, listOf(StopSuggestion("Calle B 2", null, null, false, false, false, recipient = "Otro Ficticio"), StopSuggestion("Calle C 3", null, null, false, false, false)))
        repo.purgeOldRecipients(today)
        assertNull(repo.observeDay(today.minusDays(1)).first().single().recipient)
        val todays = repo.observeDay(today).first()
        assertEquals("Otro Ficticio", todays.first().recipient) // today's names kept

        repo.setLocation(todays[0].id, 39.47, -0.37)
        repo.applyOrder(todays.reversed().map { it.id })
        assertEquals(listOf("Calle C 3", "Calle B 2"), repo.observeDay(today).first().map { it.address })
        assertEquals(39.47, repo.find(todays[0].id)!!.lat!!, 1e-9)
        repo.save(repo.find(todays[0].id)!!.copy(address = "Calle B 22")) // new address drops stale coordinates
        assertNull(repo.find(todays[0].id)!!.lat)
    }

    @Test
    fun separateFlagAndShopHoursArePersisted() = runTest {
        val repo = StopsRepository(db.stopsDao(), clock)
        repo.addAll(today, listOf(StopSuggestion("Calle Perfumeria 5", null, null, false, false, false)))
        val stop = repo.observeDay(today).first().single()
        repo.save(stop.copy(separate = true, shopHours = " 09:00-14:00 "))
        val back = repo.find(stop.id)!!
        assertTrue(back.separate)
        assertEquals("09:00-14:00", back.shopHours)
        repo.save(back.copy(shopHours = "")) // blank clears the hours
        assertNull(repo.find(stop.id)!!.shopHours)
    }

    @Test
    fun rulesAddEditDelete() = runTest {
        val repo = StopsRepository(db.stopsDao(), clock)
        repo.addRules(com.flexzone.organizer.ui.stops.DMS_RULES)
        val rules = repo.observeRules().first()
        assertEquals(listOf("Cliente no está en casa", "Fotos de entrega"), rules.map { it.title })
        repo.saveRule(rules[1].copy(body = "Nunca en el felpudo"))
        repo.deleteRule(rules[0].id)
        assertEquals(listOf("Nunca en el felpudo"), repo.observeRules().first().map { it.body })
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

/** Real AES-GCM code path with an in-memory key (AndroidKeyStore is unavailable under Robolectric). */
private fun testCipher(): AesGcmCipher {
    val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    return AesGcmCipher { key }
}
