package com.flexzone.organizer.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.flexzone.organizer.data.preferences.DataStoreSettingsRepository
import com.flexzone.organizer.domain.model.ThemeMode
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Pure JVM test against a real DataStore file on disk. */
class DataStoreSettingsRepositoryTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun <T> withRepository(file: File, block: suspend (DataStoreSettingsRepository) -> T): T {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope) { file }
            return runBlocking { block(DataStoreSettingsRepository(store)) }
        } finally {
            scope.cancel() // releases the file so a new instance can open it
        }
    }

    @Test
    fun `defaults to system theme when nothing is stored`() {
        val file = File(tmp.root, "a.preferences_pb")
        val mode = withRepository(file) { it.settings.first().themeMode }
        assertEquals(ThemeMode.SYSTEM, mode)
    }

    @Test
    fun `theme mode persists across repository instances`() {
        val file = File(tmp.root, "b.preferences_pb")
        withRepository(file) { it.setThemeMode(ThemeMode.DARK) }
        // Give the cancelled scope a moment to release the file lock.
        Thread.sleep(100)
        val reloaded = withRepository(file) { it.settings.first().themeMode }
        assertEquals(ThemeMode.DARK, reloaded)
    }

    @Test
    fun `corrupt stored value falls back to default instead of crashing`() {
        val file = File(tmp.root, "c.preferences_pb")
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(scope = scope) { file }
        runBlocking {
            store.edit { it[stringPreferencesKey("theme_mode")] = "not-a-theme" }
            assertEquals(ThemeMode.SYSTEM, DataStoreSettingsRepository(store).settings.first().themeMode)
        }
        scope.cancel()
    }
}
