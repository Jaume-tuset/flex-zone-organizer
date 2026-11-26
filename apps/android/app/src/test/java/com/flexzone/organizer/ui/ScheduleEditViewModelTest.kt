package com.flexzone.organizer.ui

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import com.flexzone.organizer.domain.model.WorkSchedule
import com.flexzone.organizer.domain.model.AccessCodeChange
import com.flexzone.organizer.domain.model.ReferenceKind
import com.flexzone.organizer.domain.model.WarehouseReference
import com.flexzone.organizer.domain.repository.ReferenceRepository
import com.flexzone.organizer.domain.ocr.OcrText
import com.flexzone.organizer.domain.ocr.TextRecognizer
import com.flexzone.organizer.domain.repository.ImageImportResult
import com.flexzone.organizer.domain.repository.ScheduleRepository
import com.flexzone.organizer.domain.repository.SharedImageRepository
import com.flexzone.organizer.ui.schedule.FormError
import com.flexzone.organizer.ui.schedule.OcrStatus
import com.flexzone.organizer.ui.schedule.ScheduleEditViewModel
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleEditViewModelTest {

    private val clock = Clock.fixed(Instant.parse("2026-11-16T10:00:00Z"), ZoneId.of("Europe/Madrid"))

    private class FakeSchedules : ScheduleRepository {
        val store = MutableStateFlow<Map<String, WorkSchedule>>(emptyMap())
        override fun observeAll(): Flow<List<WorkSchedule>> = store.map { it.values.toList() }
        override fun observeById(id: String): Flow<WorkSchedule?> = store.map { it[id] }
        override fun observeNext(from: java.time.LocalDate): Flow<WorkSchedule?> = store.map { null }
        var lastAccessCode: AccessCodeChange? = null
        override suspend fun save(schedule: WorkSchedule, accessCode: AccessCodeChange) {
            lastAccessCode = accessCode
            store.value = store.value + (schedule.id to schedule)
        }
        override suspend fun revealAccessCode(id: String): String? = null
        override suspend fun delete(id: String) { store.value = store.value - id }
        override fun newId(): String = "new-id"
    }

    private object FakeImages : SharedImageRepository {
        override suspend fun import(uri: Uri, declaredMimeType: String?) = ImageImportResult.ReadError
        override fun fileFor(imageId: String) = File(imageId)
        override suspend fun delete(imageId: String) = Unit
    }

    private object FakeReferences : ReferenceRepository {
        override fun observeAll(): Flow<List<WarehouseReference>> = MutableStateFlow(emptyList())
        override suspend fun add(items: List<Triple<ReferenceKind, String, String?>>) = Unit
        override suspend fun delete(id: String) = Unit
    }

    private object FakeSettings : com.flexzone.organizer.domain.repository.SettingsRepository {
        override val settings = MutableStateFlow(com.flexzone.organizer.domain.model.AppSettings())
        override suspend fun setThemeMode(mode: com.flexzone.organizer.domain.model.ThemeMode) = Unit
        override suspend fun setMyName(name: String) = Unit
    }

    private class FakeRecognizer(private val text: String?) : TextRecognizer {
        var calls = 0
        override val isAvailable = true
        override suspend fun recognize(imageId: String): OcrText {
            calls++
            return OcrText(text ?: throw IllegalStateException("engine error"))
        }
    }

    @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun resetMain() = Dispatchers.resetMain()

    private fun vm(recognizer: TextRecognizer, imageId: String?, repo: ScheduleRepository = FakeSchedules()) =
        ScheduleEditViewModel(
            SavedStateHandle(mapOf(ScheduleEditViewModel.ARG_IMAGE_ID to imageId.orEmpty())),
            repo, FakeImages, FakeReferences, recognizer, clock, FakeSettings,
        )

    @Test
    fun sharedImageRunsOcrAutomaticallyAndFillsEmptyFields() {
        val recognizer = FakeRecognizer("Turno martes 17/11/2026\n07:30 - 15:00\nPatio N1")
        val state = vm(recognizer, "img").state.value
        assertEquals(1, recognizer.calls)
        assertEquals("17/11/2026", state.form.date)
        assertEquals("07:30", state.form.start)
        assertEquals("15:00", state.form.end)
        assertEquals("", state.form.yard) // codes are never interpreted
        val ocr = state.ocr as OcrStatus.Done
        assertEquals(3, ocr.filledFields)
        assertTrue(ocr.text.contains("Patio N1"))
    }

    @Test
    fun ocrNeverOverwritesWhatTheUserTyped() {
        val vm = vm(FakeRecognizer("07:30 - 15:00"), "img")
        vm.update { it.copy(start = "06:00") }
        vm.applyOcr()
        assertEquals("06:00", vm.state.value.form.start)
    }

    @Test
    fun ocrFailureFallsBackToManualEntryWithDefaultDate() {
        val state = vm(FakeRecognizer(null), "img").state.value
        assertEquals(OcrStatus.Failed, state.ocr)
        assertEquals("17/11/2026", state.form.date) // tomorrow
    }

    @Test
    fun noImageMeansNoOcrAndTomorrowAsDefault() {
        val recognizer = FakeRecognizer("x")
        val state = vm(recognizer, null).state.value
        assertEquals(0, recognizer.calls)
        assertEquals(OcrStatus.Idle, state.ocr)
        assertEquals("17/11/2026", state.form.date)
    }

    @Test
    fun saveValidatesThenPersists() {
        val repo = FakeSchedules()
        val vm = vm(FakeRecognizer("07:30 - 15:00"), "img", repo)
        vm.update { it.copy(end = "") }
        vm.update { it.copy(end = "99:00") }
        vm.save()
        assertEquals(setOf(FormError.END), vm.state.value.errors)

        vm.update { it.copy(end = "15:00", yard = "Norte A-B") }
        vm.save()
        assertTrue(vm.state.value.saved)
        val saved = repo.store.value.getValue("new-id")
        assertEquals(LocalTime.of(7, 30), saved.startTime)
        assertEquals("Norte A-B", saved.yardLabel)
        assertEquals("img", saved.sourceImageId)
        assertEquals(AccessCodeChange.Keep, repo.lastAccessCode) // untouched field never overwrites the code
    }

    @Test
    fun typedAccessCodeIsSentForEncryptionAndClearingRemovesIt() {
        val repo = FakeSchedules()
        val vm = vm(FakeRecognizer("07:30 - 15:00"), null, repo)
        vm.editAccessCode(" 4821 ")
        vm.save()
        assertEquals(AccessCodeChange.Set(" 4821 "), repo.lastAccessCode)

        val vm2 = vm(FakeRecognizer("x"), null, repo)
        vm2.editAccessCode("")
        vm2.save()
        assertEquals(AccessCodeChange.Clear, repo.lastAccessCode)
    }
}
