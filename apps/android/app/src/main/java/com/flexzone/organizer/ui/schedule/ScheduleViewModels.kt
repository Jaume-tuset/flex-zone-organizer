package com.flexzone.organizer.ui.schedule

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flexzone.organizer.domain.model.AccessCodeChange
import com.flexzone.organizer.domain.model.InputFormats
import com.flexzone.organizer.domain.model.WarehouseReference
import com.flexzone.organizer.domain.repository.ReferenceRepository
import com.flexzone.organizer.domain.model.WorkSchedule
import com.flexzone.organizer.domain.ocr.ScheduleTextParser
import com.flexzone.organizer.domain.ocr.TextRecognizer
import com.flexzone.organizer.domain.repository.ScheduleRepository
import com.flexzone.organizer.domain.repository.SharedImageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ScheduleListViewModel @Inject constructor(
    repository: ScheduleRepository,
    clock: Clock,
) : ViewModel() {
    val today: LocalDate = LocalDate.now(clock)
    val schedules: StateFlow<List<WorkSchedule>?> = repository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Form state. Text fields keep exactly what the user typed until saved. */
data class ScheduleForm(
    val date: String = "",
    val start: String = "",
    val end: String = "",
    val assignee: String = "",
    val yard: String = "",
    val position: String = "",
    val notes: String = "",
    val vehicle: String = "",
    /** Plain text only while the user types or after an explicit "Mostrar"; never persisted as is. */
    val accessCode: String = "",
    val accessCodeEdited: Boolean = false,
)

enum class FormError { DATE, START, END, END_BEFORE_START }

data class ScheduleEditState(
    val loaded: Boolean = false,
    val isNew: Boolean = true,
    val form: ScheduleForm = ScheduleForm(),
    val errors: Set<FormError> = emptySet(),
    val imageId: String? = null,
    val ocrAvailable: Boolean = false,
    val ocr: OcrStatus = OcrStatus.Idle,
    val hasStoredAccessCode: Boolean = false,
    val accessCodeRevealed: Boolean = false,
    val accessCodeError: Boolean = false,
    val saved: Boolean = false,
)

sealed interface OcrStatus {
    data object Idle : OcrStatus
    data object Running : OcrStatus
    /** [filledFields] = how many empty fields received a suggestion. [text] is shown, never logged. */
    data class Done(val filledFields: Int, val text: String) : OcrStatus
    data object Failed : OcrStatus
}

@HiltViewModel
class ScheduleEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ScheduleRepository,
    private val images: SharedImageRepository,
    private val referenceRepository: ReferenceRepository,
    private val recognizer: TextRecognizer,
    private val clock: Clock,
) : ViewModel() {

    private val existingId: String? = savedStateHandle.get<String>(ARG_ID)?.takeIf { it.isNotBlank() }
    private val id: String = existingId ?: repository.newId()

    private val _state = MutableStateFlow(ScheduleEditState())
    val state: StateFlow<ScheduleEditState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val existing = existingId?.let { repository.observeById(it).first() }
            val sharedImage = savedStateHandle.get<String>(ARG_IMAGE_ID)?.takeIf { it.isNotBlank() }
            _state.value = if (existing != null) {
                ScheduleEditState(
                    loaded = true,
                    isNew = false,
                    form = ScheduleForm(
                        date = InputFormats.format(existing.workDate),
                        start = InputFormats.format(existing.startTime),
                        end = InputFormats.format(existing.endTime),
                        assignee = existing.assignee.orEmpty(),
                        yard = existing.yardLabel.orEmpty(),
                        position = existing.positionLabel.orEmpty(),
                        notes = existing.notes.orEmpty(),
                        vehicle = existing.vehicleLabel.orEmpty(),
                    ),
                    hasStoredAccessCode = existing.hasAccessCode,
                    imageId = existing.sourceImageId,
                    ocrAvailable = recognizer.isAvailable,
                )
            } else {
                // Without an image, default to tomorrow (schedules arrive the evening before).
                // With an image, leave the date empty so OCR can propose it first.
                ScheduleEditState(
                    loaded = true,
                    form = ScheduleForm(date = if (sharedImage == null) defaultDate() else ""),
                    imageId = sharedImage,
                    ocrAvailable = recognizer.isAvailable,
                )
            }
            if (existing == null && sharedImage != null) applyOcr()
        }
    }

    private fun defaultDate() = InputFormats.format(LocalDate.now(clock).plusDays(1))

    private fun ScheduleForm.withDefaultDate() = if (date.isBlank()) copy(date = defaultDate()) else this

    fun imageFile(imageId: String): File = images.fileFor(imageId)

    val references: StateFlow<List<WarehouseReference>> = referenceRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Decrypts the stored code only because the user tapped "Mostrar". */
    fun revealAccessCode() {
        val id = existingId ?: return
        viewModelScope.launch {
            val code = runCatching { repository.revealAccessCode(id) }.getOrNull()
            _state.update {
                if (code == null) it.copy(accessCodeError = true)
                else it.copy(form = it.form.copy(accessCode = code, accessCodeEdited = false), accessCodeRevealed = true, accessCodeError = false)
            }
        }
    }

    fun editAccessCode(value: String) =
        _state.update { it.copy(form = it.form.copy(accessCode = value, accessCodeEdited = true), accessCodeRevealed = true) }

    fun update(transform: (ScheduleForm) -> ScheduleForm) =
        _state.update { it.copy(form = transform(it.form), errors = emptySet()) }

    /** Fills ONLY empty date/time fields with OCR suggestions; the user still reviews and saves. */
    fun applyOcr() {
        val imageId = _state.value.imageId ?: return
        if (!recognizer.isAvailable) return
        if (_state.value.ocr == OcrStatus.Running) return
        _state.update { it.copy(ocr = OcrStatus.Running) }
        viewModelScope.launch {
            val text = runCatching { recognizer.recognize(imageId) }.getOrNull()
            if (text == null) {
                _state.update { it.copy(ocr = OcrStatus.Failed, form = it.form.withDefaultDate()) }
                return@launch
            }
            val s = ScheduleTextParser.parse(text.fullText, LocalDate.now(clock))
            val before = _state.value.form
            val after = before.copy(
                date = if (before.date.isBlank() && s.date != null) InputFormats.format(s.date) else before.date,
                start = before.start.ifBlank { InputFormats.format(s.startTime) },
                end = before.end.ifBlank { InputFormats.format(s.endTime) },
            )
            val filled = listOf(before.date to after.date, before.start to after.start, before.end to after.end)
                .count { (b, a) -> b != a }
            _state.update {
                it.copy(form = after.withDefaultDate(), errors = emptySet(), ocr = OcrStatus.Done(filled, text.fullText))
            }
        }
    }

    fun save() {
        val f = _state.value.form
        val date = InputFormats.parseDate(f.date)
        val start = InputFormats.parseTime(f.start)
        val end = InputFormats.parseTime(f.end)
        val errors = buildSet {
            if (date == null) add(FormError.DATE)
            if (start.isFailure) add(FormError.START)
            if (end.isFailure) add(FormError.END)
            val s = start.getOrNull()
            val e = end.getOrNull()
            // Overnight shifts are not expected for this job; an end before start is a typo.
            if (s != null && e != null && e.isBefore(s)) add(FormError.END_BEFORE_START)
        }
        if (errors.isNotEmpty() || date == null) {
            _state.update { it.copy(errors = errors) }
            return
        }
        viewModelScope.launch {
            repository.save(
                WorkSchedule(
                    id = id,
                    workDate = date,
                    startTime = start.getOrNull(),
                    endTime = end.getOrNull(),
                    assignee = f.assignee,
                    yardLabel = f.yard,
                    positionLabel = f.position,
                    notes = f.notes,
                    sourceImageId = _state.value.imageId,
                    vehicleLabel = f.vehicle,
                ),
                when {
                    !f.accessCodeEdited -> AccessCodeChange.Keep
                    f.accessCode.isBlank() -> AccessCodeChange.Clear
                    else -> AccessCodeChange.Set(f.accessCode)
                },
            )
            _state.update { it.copy(saved = true) }
        }
    }

    fun delete() {
        if (existingId == null) return
        viewModelScope.launch {
            repository.delete(existingId)
            _state.update { it.copy(saved = true) }
        }
    }

    companion object {
        const val ARG_ID = "id"
        const val ARG_IMAGE_ID = "imageId"
    }
}
