package com.flexzone.organizer.ui.stops

import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flexzone.organizer.data.repository.StopsRepository
import com.flexzone.organizer.domain.model.DeliveryStop
import com.flexzone.organizer.domain.model.PlaceInfo
import com.flexzone.organizer.domain.model.StopStatus
import kotlinx.coroutines.flow.map
import com.flexzone.organizer.domain.ocr.ItineraryTextParser
import com.flexzone.organizer.domain.ocr.StopSuggestion
import com.flexzone.organizer.domain.ocr.TextRecognizer
import com.flexzone.organizer.domain.repository.ImageImportResult
import com.flexzone.organizer.domain.repository.SharedImageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ImportState {
    data object Idle : ImportState
    data object Reading : ImportState
    data class Review(val items: List<StopSuggestion>) : ImportState
    data object NothingFound : ImportState
    data object Failed : ImportState
}

@HiltViewModel
class StopsViewModel @Inject constructor(
    private val repository: StopsRepository,
    private val images: SharedImageRepository,
    private val recognizer: TextRecognizer,
    clock: Clock,
) : ViewModel() {
    val today: LocalDate = LocalDate.now(clock)
    val stops: StateFlow<List<DeliveryStop>?> = repository.observeDay(today)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _import = MutableStateFlow<ImportState>(ImportState.Idle)
    val import: StateFlow<ImportState> = _import.asStateFlow()

    /** Reads an itinerary screenshot on-device. The screenshot copy is deleted right after (customer data). */
    fun importScreenshot(uri: Uri) {
        _import.value = ImportState.Reading
        viewModelScope.launch {
            val imported = images.import(uri, null) as? ImageImportResult.Imported
            if (imported == null) { _import.value = ImportState.Failed; return@launch }
            val text = runCatching { recognizer.recognize(imported.image.id) }.getOrNull()
            images.delete(imported.image.id)
            val items = text?.let { ItineraryTextParser.parse(it.fullText) }
            _import.value = when {
                items == null -> ImportState.Failed
                items.isEmpty() -> ImportState.NothingFound
                else -> ImportState.Review(items)
            }
        }
    }

    fun updateSuggestion(index: Int, s: StopSuggestion) {
        val cur = _import.value as? ImportState.Review ?: return
        _import.value = ImportState.Review(cur.items.toMutableList().also { it[index] = s })
    }

    fun confirmImport() {
        val cur = _import.value as? ImportState.Review ?: return
        viewModelScope.launch { repository.addAll(today, cur.items); _import.value = ImportState.Idle }
    }

    fun cancelImport() { _import.value = ImportState.Idle }

    /** First rule whose title mentions an absent customer: shown before marking "No entregada". */
    val absentSteps: StateFlow<String?> = repository.observeRules()
        .map { rules -> rules.firstOrNull { it.title.contains("no está", ignoreCase = true) || it.title.contains("ausente", ignoreCase = true) }?.body }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setStatus(id: String, status: StopStatus) = viewModelScope.launch { repository.setStatus(id, status) }

    fun addManual(address: String) = viewModelScope.launch {
        repository.addAll(today, listOf(StopSuggestion(address, null, null, false, false, false)))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StopDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: StopsRepository,
    private val images: SharedImageRepository,
) : ViewModel() {
    private val id: String = checkNotNull(savedStateHandle["id"])

    private val _stop = MutableStateFlow<DeliveryStop?>(null)
    val stop: StateFlow<DeliveryStop?> = _stop.asStateFlow()

    val place: StateFlow<PlaceInfo?> = _stop
        .flatMapLatest { s -> s?.let { repository.observePlace(it.address) } ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    init { viewModelScope.launch { _stop.value = repository.find(id) } }

    fun edit(transform: (DeliveryStop) -> DeliveryStop) { _stop.value = _stop.value?.let(transform) }

    fun save() = viewModelScope.launch { _stop.value?.let { repository.save(it) }; _done.value = true }

    fun delete() = viewModelScope.launch { repository.delete(id); _done.value = true }

    fun photoFile(photoId: String): File = images.fileFor(photoId)

    /** Stores the camera capture as this address's photo; the previous photo file is removed. */
    fun setPhoto(captured: Uri) = viewModelScope.launch {
        val address = _stop.value?.address ?: return@launch
        val imported = images.import(captured, "image/jpeg") as? ImageImportResult.Imported ?: return@launch
        repository.setPlacePhoto(address, imported.image.id)?.let { images.delete(it) }
    }

    fun setNotes(notes: String) = viewModelScope.launch { _stop.value?.address?.let { repository.setPlaceNotes(it, notes) } }
}

/** Opens Google Maps turn-by-turn navigation; falls back to any map app. */
fun navigateIntent(address: String): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(address)))
        .setPackage("com.google.android.apps.maps")

fun mapSearchIntent(address: String): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address)))

/**
 * Street View needs coordinates: the system Geocoder (Google backend, needs network)
 * resolves the address on demand only. Returns null when it cannot.
 */
@Suppress("DEPRECATION") // sync API works on every supported version; called off the main thread.
suspend fun streetViewIntent(context: Context, address: String): Intent? = withContext(Dispatchers.IO) {
    if (!Geocoder.isPresent()) return@withContext null
    val loc = runCatching { Geocoder(context).getFromLocationName(address, 1)?.firstOrNull() }.getOrNull()
        ?: return@withContext null
    Intent(Intent.ACTION_VIEW, Uri.parse("google.streetview:cbll=${loc.latitude},${loc.longitude}"))
        .setPackage("com.google.android.apps.maps")
}

/** Starts [intent], or [fallback] if no app handles it. */
fun Context.startOr(intent: Intent, fallback: Intent?) {
    runCatching { startActivity(intent) }.onFailure { fallback?.let { f -> runCatching { startActivity(f) } } }
}
