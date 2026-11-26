package com.flexzone.organizer.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.flexzone.organizer.BuildConfig
import com.flexzone.organizer.R
import com.flexzone.organizer.domain.model.ThemeMode
import com.flexzone.organizer.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val SETTINGS_SCREEN_TAG = "settings_screen"

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = settingsRepository.settings
        .map { it.themeMode }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.DEFAULT)

    val myName: StateFlow<String> = settingsRepository.settings.map { it.myName }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    fun onMyNameChanged(name: String) {
        viewModelScope.launch { settingsRepository.setMyName(name) }
    }

    fun onThemeModeSelected(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }
}

@Composable
fun SettingsRoute(onOpenReferences: () -> Unit = {}, onOpenSecureNotes: () -> Unit = {}, viewModel: SettingsViewModel = hiltViewModel()) {
    val mode by viewModel.themeMode.collectAsStateWithLifecycle()
    val myName by viewModel.myName.collectAsStateWithLifecycle()
    SettingsScreen(
        themeMode = mode, onThemeModeSelected = viewModel::onThemeModeSelected, onOpenReferences = onOpenReferences,
        onOpenSecureNotes = onOpenSecureNotes, myName = myName, onMyNameChanged = viewModel::onMyNameChanged,
    )
}

@StringRes
fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeSelected: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
    onOpenReferences: () -> Unit = {},
    onOpenSecureNotes: () -> Unit = {},
    myName: String = "",
    onMyNameChanged: (String) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag(SETTINGS_SCREEN_TAG),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.settings_appearance),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
        )
        Column(Modifier.selectableGroup()) {
            ThemeMode.entries.forEach { mode ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(
                            selected = mode == themeMode,
                            onClick = { onThemeModeSelected(mode) },
                            role = Role.RadioButton,
                        ),
                ) {
                    RadioButton(selected = mode == themeMode, onClick = null)
                    Text(stringResource(mode.labelRes()), modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
        var nameDraft by androidx.compose.runtime.saveable.rememberSaveable(myName) { androidx.compose.runtime.mutableStateOf(myName) }
        androidx.compose.material3.OutlinedTextField(
            value = nameDraft,
            onValueChange = { nameDraft = it },
            label = { Text(stringResource(R.string.settings_my_name)) },
            supportingText = { Text(stringResource(R.string.settings_my_name_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        androidx.compose.material3.TextButton(onClick = { onMyNameChanged(nameDraft) }, enabled = nameDraft.trim() != myName) {
            Text(stringResource(R.string.action_save))
        }
        androidx.compose.material3.OutlinedButton(onClick = onOpenReferences, modifier = Modifier.padding(top = 8.dp)) {
            Text(stringResource(R.string.settings_references))
        }
        androidx.compose.material3.OutlinedButton(onClick = onOpenSecureNotes) {
            Text(stringResource(R.string.settings_secure_notes))
        }
        Text(
            stringResource(R.string.settings_about),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 16.dp).semantics { heading() },
        )
        Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME))
        Text(
            stringResource(R.string.settings_storage_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
