package com.flexzone.organizer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.flexzone.organizer.domain.model.AppSettings
import com.flexzone.organizer.domain.repository.ImageImportResult
import com.flexzone.organizer.domain.repository.SettingsRepository
import com.flexzone.organizer.domain.repository.SharedImageRepository
import com.flexzone.organizer.ui.navigation.AppEvent
import com.flexzone.organizer.ui.navigation.FzoApp
import com.flexzone.organizer.ui.theme.FzoTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class MainViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    private val sharedImages: SharedImageRepository,
) : ViewModel() {
    /** null while DataStore is being read (a few ms) to avoid a light/dark flash. */
    val settings: StateFlow<AppSettings?> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _event = MutableStateFlow<AppEvent?>(null)
    val event: StateFlow<AppEvent?> = _event.asStateFlow()

    /** One or several images shared together (WhatsApp sends the schedule as 1–3 pictures). */
    fun importSharedImages(uris: List<Uri>, mimeType: String?) {
        viewModelScope.launch {
            val results = uris.take(5).map { sharedImages.import(it, mimeType?.takeIf { t -> t != "image/*" }) }
            val ids = results.filterIsInstance<ImageImportResult.Imported>().map { it.image.id }
            _event.value = when {
                ids.isNotEmpty() -> AppEvent.OpenScheduleForImage(ids.joinToString(","))
                results.any { it == ImageImportResult.TooLarge } -> AppEvent.Message(R.string.share_import_too_large)
                results.any { it == ImageImportResult.UnsupportedType } -> AppEvent.Message(R.string.share_import_unsupported)
                else -> AppEvent.Message(R.string.share_import_error)
            }
        }
    }

    fun onEventHandled() { _event.value = null }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only handle the share on first creation, not on configuration changes.
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val event by viewModel.event.collectAsStateWithLifecycle()
            val loaded = settings ?: return@setContent
            FzoTheme(darkTheme = loaded.themeMode.isDark(isSystemInDarkTheme())) {
                Surface { FzoApp(event = event, onEventHandled = viewModel::onEventHandled) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** Receives images the USER explicitly shares (e.g. from WhatsApp). No other access to WhatsApp. */
    private fun handleShare(intent: Intent?) {
        val uris = when (intent?.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return
        }
        if (uris.isNotEmpty()) viewModel.importSharedImages(uris, intent.type)
    }
}
