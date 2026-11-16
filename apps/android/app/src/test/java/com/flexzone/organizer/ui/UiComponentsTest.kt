package com.flexzone.organizer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import com.flexzone.organizer.ui.components.STATUS_CHIP_TAG
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flexzone.organizer.domain.model.ConnectionStatus
import com.flexzone.organizer.domain.model.NetworkState
import com.flexzone.organizer.domain.model.SyncState
import com.flexzone.organizer.domain.model.ThemeMode
import com.flexzone.organizer.ui.components.StatusChip
import com.flexzone.organizer.ui.dashboard.DASHBOARD_SCREEN_TAG
import com.flexzone.organizer.ui.dashboard.DashboardScreen
import com.flexzone.organizer.ui.settings.SettingsScreen
import com.flexzone.organizer.ui.theme.FzoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiComponentsTest {

    @get:Rule val compose = createComposeRule()

    @Test
    fun themeAppliesDifferentLightAndDarkSchemes() {
        var light = Color.Unspecified
        var dark = Color.Unspecified
        compose.setContent {
            FzoTheme(darkTheme = false) { light = MaterialTheme.colorScheme.background }
            FzoTheme(darkTheme = true) { dark = MaterialTheme.colorScheme.background }
        }
        compose.waitForIdle()
        assertEquals(Color(0xFFF7F9FC), light)
        assertEquals(Color(0xFF0F1419), dark)
        assertNotEquals(light, dark)
    }

    @Test
    fun statusChipShowsEachStateWithItsOwnLabel() {
        val cases = listOf(
            ConnectionStatus(NetworkState.ONLINE, SyncState.Idle) to "En línea",
            ConnectionStatus(NetworkState.OFFLINE, SyncState.Idle) to "Sin conexión",
            ConnectionStatus(NetworkState.ONLINE, SyncState.Pending(2)) to "Sincronización pendiente (2)",
            ConnectionStatus(NetworkState.OFFLINE, SyncState.Error(1, 0)) to "Error de sincronización (1)",
        )
        var current by mutableStateOf(cases.first().first)
        compose.setContent { FzoTheme(false) { StatusChip(current) } }
        cases.forEach { (status, label) ->
            current = status
            compose.onNodeWithText(label, useUnmergedTree = true).assertExists()
        }
    }

    @Test
    fun dashboardShowsStatusAndLabelledPlaceholders() {
        compose.setContent {
            FzoTheme(false) { DashboardScreen(ConnectionStatus(NetworkState.OFFLINE, SyncState.Idle)) }
        }
        compose.onNodeWithText("Panel del día").assertExists()
        // Shown twice on purpose: in the status chip and in the "Red" detail row.
        compose.onNode(
            hasText("Sin conexión") and hasAnyAncestor(hasTestTag(STATUS_CHIP_TAG)),
            useUnmergedTree = true,
        ).assertExists()
        compose.onNodeWithText("Sin cambios pendientes").assertExists()
        compose.onNodeWithTag(DASHBOARD_SCREEN_TAG).performScrollToNode(hasText("Entregas"))
        compose.onNodeWithText("Próximamente · Sprint 7").assertExists()
    }

    @Test
    fun settingsReportsSelectedThemeMode() {
        val selections = mutableListOf<ThemeMode>()
        compose.setContent {
            FzoTheme(false) { SettingsScreen(ThemeMode.SYSTEM, onThemeModeSelected = { selections += it }) }
        }
        compose.onNodeWithText("Según el sistema").assertIsSelected()
        compose.onNodeWithText("Oscuro").performClick()
        compose.onNodeWithText("Claro").performClick()
        assertEquals(listOf(ThemeMode.DARK, ThemeMode.LIGHT), selections)
    }
}
