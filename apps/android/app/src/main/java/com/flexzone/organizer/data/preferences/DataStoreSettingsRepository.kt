package com.flexzone.organizer.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.flexzone.organizer.domain.model.AppSettings
import com.flexzone.organizer.domain.model.ThemeMode
import com.flexzone.organizer.domain.repository.SettingsRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/**
 * Non-sensitive preferences only. Secrets (access codes, tokens) must NEVER be
 * stored here; they will use Keystore-backed encryption (docs/SECURITY.md).
 */
class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data
        // A corrupted/unreadable file must not block startup: fall back to defaults.
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            AppSettings(themeMode = ThemeMode.fromStorageKey(prefs[Keys.THEME_MODE]), myName = prefs[Keys.MY_NAME].orEmpty())
        }

    override suspend fun setMyName(name: String) {
        dataStore.edit { it[Keys.MY_NAME] = name.trim() }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.storageKey }
    }

    internal object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MY_NAME = stringPreferencesKey("my_name")
    }

    companion object {
        const val FILE_NAME = "fzo_settings"
    }
}
