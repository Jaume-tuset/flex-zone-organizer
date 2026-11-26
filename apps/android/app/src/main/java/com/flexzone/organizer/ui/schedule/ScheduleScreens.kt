package com.flexzone.organizer.ui.schedule

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flexzone.organizer.R
import com.flexzone.organizer.domain.model.InputFormats
import com.flexzone.organizer.domain.model.ReferenceKind
import com.flexzone.organizer.domain.model.WarehouseReference
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.flexzone.organizer.domain.model.WorkSchedule
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val SCHEDULE_LIST_TAG = "schedule_list"
const val SCHEDULE_EDIT_TAG = "schedule_edit"

private val dayFormatter = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.forLanguageTag("es-ES"))

fun WorkSchedule.timeRange(): String = listOfNotNull(
    startTime?.let { InputFormats.format(it) },
    endTime?.let { InputFormats.format(it) },
).joinToString(" – ")

@Composable
fun ScheduleListRoute(onOpen: (String?) -> Unit, viewModel: ScheduleListViewModel = hiltViewModel()) {
    val schedules by viewModel.schedules.collectAsStateWithLifecycle()
    ScheduleListScreen(schedules, viewModel.today, onOpen)
}

@Composable
fun ScheduleListScreen(schedules: List<WorkSchedule>?, today: LocalDate, onOpen: (String?) -> Unit) {
    Box(Modifier.fillMaxSize().testTag(SCHEDULE_LIST_TAG)) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.schedule_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.schedule_share_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (schedules != null && schedules.isEmpty()) {
                item { Text(stringResource(R.string.schedule_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(schedules.orEmpty(), key = { it.id }) { s ->
                val past = s.workDate.isBefore(today)
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(s.id) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (s.workDate == today) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                    ),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            dayFormatter.format(s.workDate).replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (past) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        val range = s.timeRange()
                        if (range.isNotEmpty()) Text(range, style = MaterialTheme.typography.bodyLarge)
                        val labels = listOfNotNull(s.yardLabel, s.positionLabel, s.assignee).joinToString(" · ")
                        if (labels.isNotEmpty()) {
                            Text(labels, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { onOpen(null) },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.schedule_new)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@Composable
fun ScheduleEditRoute(onDone: () -> Unit, viewModel: ScheduleEditViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val references by viewModel.references.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onDone() }
    if (!state.loaded) return
    ScheduleEditScreen(
        state = state,
        imageFile = state.imageId?.let(viewModel::imageFile),
        onChange = viewModel::update,
        onApplyOcr = viewModel::applyOcr,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        onCancel = onDone,
        references = references,
        onRevealAccessCode = viewModel::revealAccessCode,
        onAccessCodeChange = viewModel::editAccessCode,
    )
}

@Composable
fun ScheduleEditScreen(
    state: ScheduleEditState,
    imageFile: File?,
    onChange: ((ScheduleForm) -> ScheduleForm) -> Unit,
    onApplyOcr: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
    references: List<WarehouseReference> = emptyList(),
    onRevealAccessCode: () -> Unit = {},
    onAccessCodeChange: (String) -> Unit = {},
) {
    val f = state.form
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).testTag(SCHEDULE_EDIT_TAG),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(if (state.isNew) R.string.schedule_new else R.string.schedule_edit),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        if (imageFile != null) {
            SharedImagePreview(imageFile)
            OcrPanel(state, onApplyOcr)
        }
        Field(stringResource(R.string.field_date), f.date, FormError.DATE in state.errors, R.string.error_date, KeyboardType.Number) {
            v -> onChange { it.copy(date = v) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                Field(stringResource(R.string.field_start), f.start, FormError.START in state.errors, R.string.error_time, KeyboardType.Number) {
                    v -> onChange { it.copy(start = v) }
                }
            }
            Box(Modifier.weight(1f)) {
                val endError = FormError.END in state.errors || FormError.END_BEFORE_START in state.errors
                val endMsg = if (FormError.END_BEFORE_START in state.errors) R.string.error_end_before_start else R.string.error_time
                Field(stringResource(R.string.field_end), f.end, endError, endMsg, KeyboardType.Number) {
                    v -> onChange { it.copy(end = v) }
                }
            }
        }
        Field(stringResource(R.string.field_assignee), f.assignee) { v -> onChange { it.copy(assignee = v) } }
        Field(stringResource(R.string.field_yard), f.yard) { v -> onChange { it.copy(yard = v) } }
        ReferenceChips(references.filter { it.kind == ReferenceKind.YARD }) { v -> onChange { it.copy(yard = v) } }
        Field(stringResource(R.string.field_position), f.position) { v -> onChange { it.copy(position = v) } }
        ReferenceChips(references.filter { it.kind != ReferenceKind.YARD }) { v -> onChange { it.copy(position = v) } }
        Field(stringResource(R.string.field_vehicle), f.vehicle) { v -> onChange { it.copy(vehicle = v) } }
        AccessCodeField(state, onRevealAccessCode, onAccessCodeChange)
        Text(
            stringResource(R.string.labels_not_interpreted),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Field(stringResource(R.string.field_notes), f.notes, singleLine = false) { v -> onChange { it.copy(notes = v) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onSave, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.action_save)) }
            TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
            if (!state.isNew) {
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** Tapping a chip copies the user's own label into the field; nothing is interpreted. */
@Composable
private fun ReferenceChips(refs: List<WarehouseReference>, onPick: (String) -> Unit) {
    if (refs.isEmpty()) return
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        refs.forEach { r -> AssistChip(onClick = { onPick(r.label) }, label = { Text(r.label) }) }
    }
}

/**
 * Access code: masked by default, decrypted only after an explicit "Mostrar".
 * shortcut: no FLAG_SECURE while it is visible, add it if screenshots of codes become a concern.
 */
@Composable
private fun AccessCodeField(state: ScheduleEditState, onReveal: () -> Unit, onChange: (String) -> Unit) {
    var visible by rememberSaveable { mutableStateOf(false) }
    val hiddenStored = state.hasStoredAccessCode && !state.accessCodeRevealed
    OutlinedTextField(
        value = state.form.accessCode,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.field_access_code)) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        trailingIcon = {
            TextButton(onClick = { if (hiddenStored) onReveal(); visible = !visible }) {
                Text(stringResource(if (visible) R.string.action_hide else R.string.action_show))
            }
        },
        supportingText = {
            // Placeholders only show while focused, so the "stored" hint lives in the always-visible supporting text.
            val msg = when {
                state.accessCodeError -> R.string.access_code_error
                hiddenStored -> R.string.access_code_stored
                else -> R.string.access_code_note
            }
            Text(stringResource(msg))
        },
        isError = state.accessCodeError,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun OcrPanel(state: ScheduleEditState, onApplyOcr: () -> Unit) {
    if (!state.ocrAvailable) {
        Text(stringResource(R.string.ocr_unavailable), style = MaterialTheme.typography.bodySmall)
        return
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when (val ocr = state.ocr) {
        OcrStatus.Running -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.ocr_running), style = MaterialTheme.typography.bodyMedium)
        }
        OcrStatus.Failed -> Text(stringResource(R.string.ocr_failed), color = MaterialTheme.colorScheme.error)
        is OcrStatus.Done -> {
            Text(
                if (ocr.filledFields > 0) pluralStringResource(R.plurals.ocr_filled, ocr.filledFields, ocr.filledFields)
                else stringResource(R.string.ocr_nothing_found),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                stringResource(
                    when (ocr.name) {
                        NameStatus.FOUND -> R.string.ocr_name_found
                        NameStatus.NOT_FOUND -> R.string.ocr_name_not_found
                        NameStatus.NOT_CONFIGURED -> R.string.ocr_name_not_configured
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (ocr.name == NameStatus.FOUND) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            if (ocr.text.isNotBlank()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(stringResource(R.string.ocr_detected_text), style = MaterialTheme.typography.labelLarge)
                        SelectionContainer { Text(ocr.text, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
        OcrStatus.Idle -> Unit
    }
    Text(stringResource(R.string.ocr_review_hint), style = MaterialTheme.typography.bodySmall, color = muted)
    if (state.ocr != OcrStatus.Running) {
        OutlinedButton(onClick = onApplyOcr) { Text(stringResource(R.string.ocr_apply)) }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    isError: Boolean = false,
    errorRes: Int? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = isError,
        supportingText = if (isError && errorRes != null) ({ Text(stringResource(errorRes)) }) else null,
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Decodes a downscaled bitmap off the main thread; no image library needed. */
@Composable
private fun SharedImagePreview(file: File) {
    val bitmap by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
    }
    bitmap?.let {
        Image(
            it,
            contentDescription = stringResource(R.string.shared_image_cd),
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
        )
    }
}
