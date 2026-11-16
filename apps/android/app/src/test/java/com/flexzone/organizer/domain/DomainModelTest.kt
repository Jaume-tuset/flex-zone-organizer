package com.flexzone.organizer.domain

import com.flexzone.organizer.domain.model.ConnectionStatus
import com.flexzone.organizer.domain.model.NetworkState
import com.flexzone.organizer.domain.model.StatusIndicator
import com.flexzone.organizer.domain.model.SyncState
import com.flexzone.organizer.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {

    @Test
    fun `system mode follows the system setting`() {
        assertTrue(ThemeMode.SYSTEM.isDark(systemInDarkTheme = true))
        assertFalse(ThemeMode.SYSTEM.isDark(systemInDarkTheme = false))
    }

    @Test
    fun `explicit modes ignore the system setting`() {
        assertFalse(ThemeMode.LIGHT.isDark(systemInDarkTheme = true))
        assertTrue(ThemeMode.DARK.isDark(systemInDarkTheme = false))
    }

    @Test
    fun `storage keys round-trip`() {
        ThemeMode.entries.forEach { assertEquals(it, ThemeMode.fromStorageKey(it.storageKey)) }
    }

    @Test
    fun `unknown or missing stored value falls back to system`() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorageKey(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorageKey("purple"))
    }
}

class ConnectionStatusTest {

    @Test
    fun `no outbox rows means idle`() {
        assertEquals(SyncState.Idle, ConnectionStatus.syncStateOf(pendingCount = 0, failedCount = 0))
    }

    @Test
    fun `pending rows produce pending state`() {
        assertEquals(SyncState.Pending(3), ConnectionStatus.syncStateOf(pendingCount = 3, failedCount = 0))
    }

    @Test
    fun `any failed row produces error state`() {
        assertEquals(SyncState.Error(1, 2), ConnectionStatus.syncStateOf(pendingCount = 2, failedCount = 1))
    }

    @Test
    fun `indicator reflects network when nothing is pending`() {
        assertEquals(StatusIndicator.ONLINE, ConnectionStatus(NetworkState.ONLINE, SyncState.Idle).indicator)
        assertEquals(StatusIndicator.OFFLINE, ConnectionStatus(NetworkState.OFFLINE, SyncState.Idle).indicator)
    }

    @Test
    fun `sync error outranks pending and network`() {
        assertEquals(
            StatusIndicator.SYNC_ERROR,
            ConnectionStatus(NetworkState.ONLINE, SyncState.Error(1, 0)).indicator,
        )
        assertEquals(
            StatusIndicator.SYNC_PENDING,
            ConnectionStatus(NetworkState.OFFLINE, SyncState.Pending(1)).indicator,
        )
    }
}
