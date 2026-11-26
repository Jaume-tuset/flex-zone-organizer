package com.flexzone.organizer.domain.repository

import com.flexzone.organizer.domain.model.AppSettings
import com.flexzone.organizer.domain.model.NetworkState
import com.flexzone.organizer.domain.model.SyncState
import com.flexzone.organizer.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

/** Local application preferences (DataStore). */
interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setMyName(name: String)
}

/** Observes OS connectivity. Read-only: it never performs network requests. */
interface NetworkMonitor {
    val networkState: Flow<NetworkState>
}

/** Exposes the real state of the local outbox. No remote sync exists yet. */
interface SyncStatusRepository {
    val syncState: Flow<SyncState>
}
