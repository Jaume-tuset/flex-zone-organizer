package com.flexzone.organizer.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flexzone.organizer.domain.model.ChecklistEntry
import com.flexzone.organizer.domain.model.ChecklistItem
import com.flexzone.organizer.domain.model.ConnectionStatus
import com.flexzone.organizer.domain.model.NetworkState
import com.flexzone.organizer.domain.model.SyncState
import com.flexzone.organizer.domain.model.ThemeMode
import com.flexzone.organizer.domain.model.WorkSchedule
import com.flexzone.organizer.ui.checklist.ChecklistScreen
import com.flexzone.organizer.ui.dashboard.DashboardScreen
import com.flexzone.organizer.ui.dashboard.TodaySummary
import com.flexzone.organizer.ui.schedule.OcrStatus
import com.flexzone.organizer.ui.schedule.ScheduleEditScreen
import com.flexzone.organizer.ui.schedule.ScheduleEditState
import com.flexzone.organizer.ui.schedule.ScheduleForm
import com.flexzone.organizer.ui.schedule.ScheduleListScreen
import com.flexzone.organizer.ui.settings.SettingsScreen
import com.flexzone.organizer.ui.theme.FzoTheme
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the REAL Compose screens to PNG for visual review on a PC (no device needed).
 * Sample values below are illustrative preview data, not real operational data.
 * Opt-in: runs only with -Dfzo.screenshots=true, writes to app/build/screenshots/.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotGenerator {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.of(2026, 11, 16)
    private val outDir = File("build/screenshots")

    private fun shoot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        assumeTrue(System.getProperty("fzo.screenshots") == "true")
        compose.setContent {
            FzoTheme(darkTheme = dark) { Surface(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize()) { content() } } }
        }
        // Let async work (e.g. image decoding on Dispatchers.IO) finish before drawing.
        repeat(10) { compose.waitForIdle(); Thread.sleep(50) }
        outDir.mkdirs()
        // Draw the real view hierarchy into a software canvas (captureToImage waits for a
        // frame callback that Robolectric's paused looper never delivers).
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val sampleShift = WorkSchedule(
        "1", today.plusDays(1), LocalTime.of(7, 30), LocalTime.of(15, 0), null, "Norte A-B", "N1", null, null,
    )
    private val summary = TodaySummary(sampleShift, checklistDone = 4, checklistTotal = 11)
    private val offline = ConnectionStatus(NetworkState.OFFLINE, SyncState.Idle)

    @Test fun s1_dashboard() = shoot("1_inicio") { DashboardScreen(offline, summary = summary) }

    @Test fun s1_dashboard_dark() = shoot("1b_inicio_oscuro", dark = true) {
        DashboardScreen(ConnectionStatus(NetworkState.ONLINE, SyncState.Idle), summary = summary)
    }

    @Test fun s2_schedule_list() = shoot("2_horario") {
        ScheduleListScreen(
            listOf(
                sampleShift.copy(id = "0", workDate = today, yardLabel = "Sur Y-Z", positionLabel = "A17"),
                sampleShift,
                sampleShift.copy(id = "2", workDate = today.plusDays(2), startTime = LocalTime.of(8, 0), endTime = LocalTime.of(16, 0)),
            ),
            today,
        ) {}
    }

    @Test fun s3_schedule_edit_after_ocr() = shoot("3_editor_tras_ocr") {
        ScheduleEditScreen(
            state = ScheduleEditState(
                loaded = true,
                form = ScheduleForm(date = "17/11/2026", start = "07:30", end = "15:00"),
                imageId = null,
                ocrAvailable = true,
                ocr = OcrStatus.Done(3, "Martes 17/11/2026\nHorario 07:30 - 15:00\nPatio Norte · N1"),
            ),
            imageFile = sampleScheduleImage(), onChange = {}, onApplyOcr = {}, onSave = {}, onDelete = {}, onCancel = {},
        )
    }

    /** Draws an illustrative "shared screenshot" so the editor shows the image + OCR panel. */
    private fun sampleScheduleImage(): File {
        val bmp = Bitmap.createBitmap(900, 420, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(android.graphics.Color.rgb(236, 229, 221))
        val p = android.graphics.Paint().apply { textSize = 46f; isAntiAlias = true; color = android.graphics.Color.BLACK }
        listOf("Martes 17/11/2026", "Horario 07:30 - 15:00", "Patio Norte · N1", "(imagen de ejemplo)")
            .forEachIndexed { i, line -> c.drawText(line, 40f, 90f + i * 90f, p) }
        return File(outDir.apply { mkdirs() }, "sample_shared.png").apply {
            outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private val items = listOf(
        "Llegar al aparcamiento asignado", "Recoger sobre / documentación", "Localizar furgoneta y llaves",
        "Enviar fotos del vehículo a la oficina (procedimiento de la empresa)", "Revisar estado del vehículo",
        "Revisar combustible", "Leer código de acceso e identificar el patio",
    ).mapIndexed { i, t -> ChecklistItem("$i", t, i, true) }

    @Test fun s4_checklist() = shoot("4_checklist") {
        ChecklistScreen(items.map { ChecklistEntry(it, it.position < 4) }, items, { _, _ -> }, {}, {}, { _, _ -> }, { _, _ -> }, {}, { _, _ -> })
    }

    @Test fun s5_settings_dark() = shoot("5_ajustes_oscuro", dark = true) { SettingsScreen(ThemeMode.DARK, {}) }
}
