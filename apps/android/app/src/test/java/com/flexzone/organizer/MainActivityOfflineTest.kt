package com.flexzone.organizer

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.flexzone.organizer.data.connectivity.toNetworkState
import com.flexzone.organizer.domain.model.NetworkState
import com.flexzone.organizer.domain.model.ThemeMode
import com.flexzone.organizer.domain.repository.SettingsRepository
import com.flexzone.organizer.ui.components.STATUS_CHIP_TAG
import com.flexzone.organizer.ui.dashboard.DASHBOARD_SCREEN_TAG
import com.flexzone.organizer.ui.settings.SETTINGS_SCREEN_TAG
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import org.junit.rules.TestRule
import org.junit.runners.model.Statement

/**
 * Launches the real MainActivity with the real Hilt graph (Room + DataStore + network
 * monitor) while the device reports NO network. Proves offline startup end to end.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class)
class MainActivityOfflineTest {

    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)

    /** Removes every network BEFORE the activity rule launches MainActivity. */
    @get:Rule(order = 1) val noNetwork = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val cm = ApplicationProvider.getApplicationContext<Context>()
                    .getSystemService(ConnectivityManager::class.java)
                shadowOf(cm).setDefaultNetworkActive(false)
                shadowOf(cm).setActiveNetworkInfo(null)
                base.evaluate()
            }
        }
    }

    @get:Rule(order = 2) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var settingsRepository: SettingsRepository

    @Before
    fun setUp() {
        hilt.inject()
        // MainActivity renders nothing until DataStore has been read (avoids a theme flash).
        checkNotNull(
            awaitIdleUntil { compose.onAllNodesWithTag(DASHBOARD_SCREEN_TAG).fetchSemanticsNodes().firstOrNull() },
        ) { "Dashboard was not rendered within the timeout" }
    }

    @Test
    fun startsOfflineAndShowsDashboardWithOfflineStatus() {
        compose.onNodeWithTag(DASHBOARD_SCREEN_TAG).assertExists()
        compose.onNodeWithText("Panel del día").assertExists()
        // The status arrives asynchronously (Room flow on a background thread).
        val offlineChip = hasText("Sin conexión") and hasAnyAncestor(hasTestTag(STATUS_CHIP_TAG))
        awaitIdleUntil {
            compose.onAllNodes(offlineChip, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
        }
        compose.onNode(offlineChip, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Sin cambios pendientes").assertExists()
    }

    @Test
    fun bottomNavigationReachesSettingsAndBack() {
        compose.onNodeWithText("Ajustes").performClick()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertExists()
        compose.onNodeWithText("Inicio").performClick()
        compose.onNodeWithTag(DASHBOARD_SCREEN_TAG).assertExists()
    }

    @Test
    fun choosingDarkThemePersistsInDataStore() {
        compose.onNodeWithText("Ajustes").performClick()
        compose.onNodeWithText("Oscuro").performClick()
        // The write hops Main (paused Robolectric looper) -> IO. waitUntil{} would block the
        // looper, so idle it explicitly between polls until the persisted value lands.
        assertEquals(ThemeMode.DARK, awaitIdleUntil { storedTheme().takeIf { it == ThemeMode.DARK } } ?: storedTheme())
        compose.waitForIdle()
        compose.onNodeWithText("Oscuro").assertIsSelected()
    }

    private fun storedTheme(): ThemeMode = runBlocking { settingsRepository.settings.first().themeMode }

    /** Polls [probe] while letting the main looper and background dispatchers progress. */
    private fun <T : Any> awaitIdleUntil(timeoutMs: Long = 5_000, probe: () -> T?): T? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            probe()?.let { return it }
            Thread.sleep(50)
        }
        return null
    }
}

@RunWith(RobolectricTestRunner::class)
class NetworkCapabilitiesMappingTest {

    @Test
    fun onlineRequiresInternetAndValidated() {
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        assertEquals(NetworkState.OFFLINE, caps.toNetworkState())

        shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        assertEquals(NetworkState.ONLINE, caps.toNetworkState())
    }

    @Test
    fun missingCapabilitiesMeansOffline() {
        assertEquals(NetworkState.OFFLINE, (null as NetworkCapabilities?).toNetworkState())
    }
}
