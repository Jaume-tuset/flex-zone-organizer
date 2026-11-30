package com.flexzone.organizer.ui.stops

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import com.flexzone.organizer.domain.model.StopStatus
import com.flexzone.organizer.domain.model.addressKey
import com.flexzone.organizer.domain.model.needsHours
import com.flexzone.organizer.domain.model.streetOf
import com.flexzone.organizer.domain.route.RoutePlanner
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flexzone.organizer.R
import com.flexzone.organizer.domain.model.DeliveryStop
import com.flexzone.organizer.domain.ocr.StopSuggestion
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val STOPS_TAG = "stops_screen"

/** Notices as high-contrast badges, in the user's priority order. */
@Composable
fun NoticeBadges(
    mass: Boolean, urgent: Boolean, password: Boolean,
    hub: Boolean = false, business: Boolean = false, instruction: String? = null, joint: Int = 0,
) {
    if (!mass && !urgent && !password && !hub && !business && instruction == null && joint < 2) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (hub) Badge(stringResource(R.string.notice_hub), Color(0xFF00695C), Color.White)
        if (mass) Badge(stringResource(R.string.notice_mass), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
        if (urgent) Badge(stringResource(R.string.notice_urgent), MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError)
        if (business) Badge(stringResource(R.string.notice_business), Color(0xFF8A5100), Color.White)
        if (password) Badge(stringResource(R.string.notice_password), Color(0xFF6A1B9A), Color.White)
        if (joint >= 2) Badge(stringResource(R.string.notice_joint, joint), Color(0xFF37474F), Color.White)
        instruction?.let { Badge(it.uppercase(), Color(0xFF4E342E), Color.White) }
    }
}

@Composable
private fun Badge(text: String, bg: Color, fg: Color) {
    Surface(color = bg, contentColor = fg, shape = MaterialTheme.shapes.small) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
fun StopsRoute(onOpen: (String) -> Unit, onOpenRules: () -> Unit, viewModel: StopsViewModel = hiltViewModel()) {
    val stops by viewModel.stops.collectAsStateWithLifecycle()
    val import by viewModel.import.collectAsStateWithLifecycle()
    val absentSteps by viewModel.absentSteps.collectAsStateWithLifecycle()
    var confirmNotDelivered by rememberSaveable { mutableStateOf<String?>(null) }
    confirmNotDelivered?.let { id ->
        AlertDialog(
            onDismissRequest = { confirmNotDelivered = null },
            title = { Text(stringResource(R.string.not_delivered_title)) },
            text = { Text(absentSteps ?: stringResource(R.string.not_delivered_no_rules)) },
            confirmButton = { TextButton(onClick = { viewModel.setStatus(id, StopStatus.NOT_DELIVERED); confirmNotDelivered = null }) { Text(stringResource(R.string.not_delivered_confirm)) } },
            dismissButton = { TextButton(onClick = { confirmNotDelivered = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris -> viewModel.importScreenshots(uris) }
    val plan by viewModel.plan.collectAsStateWithLifecycle()
    var byStreet by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voicePrompt = stringResource(R.string.voice_prompt)
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val said = res.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS).orEmpty()
        if (isReorderCommand(said)) viewModel.reorder(context)
    }
    var manual by rememberSaveable { mutableStateOf("") }

    LazyColumn(Modifier.fillMaxSize().testTag(STOPS_TAG), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row {
                Text(stringResource(R.string.stops_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f).semantics { heading() })
                TextButton(onClick = onOpenRules) { Text(stringResource(R.string.rules_title)) }
                TextButton(onClick = {
                    voice.launch(
                        android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
                            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, voicePrompt),
                    )
                }) { Text(stringResource(R.string.voice_reorder)) }
            }
            Text(stringResource(R.string.stops_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val list = stops.orEmpty()
            if (list.isNotEmpty()) {
                Text(
                    stringResource(R.string.stops_progress, list.count { it.status == StopStatus.DELIVERED }, list.size, list.count { it.status == StopStatus.NOT_DELIVERED }),
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        item {
            when (val st = import) {
                ImportState.Reading -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { CircularProgressIndicator(Modifier.heightIn(max = 20.dp)); Text(stringResource(R.string.ocr_running)) }
                is ImportState.Review -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImportReview(st.items, viewModel::updateSuggestion, viewModel::confirmImport, viewModel::cancelImport)
                    var showRaw by rememberSaveable { mutableStateOf(false) }
                    TextButton(onClick = { showRaw = !showRaw }) { Text(stringResource(R.string.ocr_detected_text)) }
                    if (showRaw) Text(st.rawText, style = MaterialTheme.typography.bodySmall)
                }
                ImportState.NothingFound -> ImportMessage(R.string.stops_import_nothing, viewModel::cancelImport)
                ImportState.Failed -> ImportMessage(R.string.stops_import_failed, viewModel::cancelImport)
                ImportState.Idle -> Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text(stringResource(R.string.stops_import))
                }
            }
        }
        if (stops != null && stops!!.isEmpty() && import == ImportState.Idle) {
            item { Text(stringResource(R.string.stops_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (!stops.isNullOrEmpty()) item {
            when (val p = plan) {
                PlanState.Idle -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { viewModel.planRoute(context) }) { Text(stringResource(R.string.route_plan)) }
                    FilterChip(byStreet, { byStreet = !byStreet }, { Text(stringResource(R.string.group_by_street)) })
                }
                PlanState.Locating -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { CircularProgressIndicator(Modifier.heightIn(max = 20.dp)); Text(stringResource(R.string.route_locating)) }
                is PlanState.Ready -> RoutePlanCard(p.plan, onGoPark = { a -> context.startOr(navigateIntent(a), mapSearchIntent(a)) }, onApply = viewModel::applyPlan, onClose = viewModel::closePlan)
            }
        }
        // Joint orders: several stops at the same address, or for the same recipient.
        val all = stops.orEmpty()
        val jointBy: (DeliveryStop) -> Int = { s ->
            maxOf(all.count { addressKey(it.address) == addressKey(s.address) }, s.recipient?.let { r -> all.count { it.recipient.equals(r, true) } } ?: 0)
        }
        val shown = if (byStreet) all.sortedWith(compareBy({ streetOf(it.address) }, { Regex("""\d+""").find(it.address)?.value?.toIntOrNull() ?: Int.MAX_VALUE })) else all
        itemsIndexed(shown, key = { _, s -> s.id }) { i, s ->
            if (byStreet && (i == 0 || streetOf(shown[i - 1].address) != streetOf(s.address))) {
                Text(streetOf(s.address).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
            }
            StopCard(
                s,
                joint = jointBy(s),
                onOpen = { onOpen(s.id) },
                onGo = { context.startOr(navigateIntent(s.address), mapSearchIntent(s.address)) },
                onStreetView = { scope.launch { context.startOr(streetViewIntent(context, s.address) ?: mapSearchIntent(s.address), mapSearchIntent(s.address)) } },
                onDelivered = { viewModel.setStatus(s.id, StopStatus.DELIVERED) },
                onNotDelivered = { confirmNotDelivered = s.id },
                onUndo = { viewModel.setStatus(s.id, StopStatus.PENDING) },
                onSeparate = { viewModel.setSeparate(s.id, !s.separate) },
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(manual, { manual = it }, label = { Text(stringResource(R.string.stops_add_manual)) }, singleLine = true, modifier = Modifier.weight(1f))
                Button(onClick = { viewModel.addManual(manual); manual = "" }, enabled = manual.isNotBlank()) { Text(stringResource(R.string.action_add)) }
            }
        }
    }
}

@Composable
private fun StopCard(
    s: DeliveryStop, joint: Int, onOpen: () -> Unit, onGo: () -> Unit, onStreetView: () -> Unit,
    onDelivered: () -> Unit, onNotDelivered: () -> Unit, onUndo: () -> Unit, onSeparate: () -> Unit,
) {
    val done = s.status != StopStatus.PENDING
    Card(Modifier.fillMaxWidth().alpha(if (done) 0.6f else 1f).clickable(onClick = onOpen), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${s.sequence}. ${s.address}", style = MaterialTheme.typography.titleMedium)
            s.recipient?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            val bag = s.bagCodes?.let { "# $it" } ?: stringResource(R.string.no_bag)
            val meta = listOfNotNull(bag, s.packageCount?.let { stringResourceCount(it) }).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (done) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(if (s.status == StopStatus.DELIVERED) R.string.status_delivered else R.string.status_not_delivered),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (s.status == StopStatus.DELIVERED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onUndo) { Text(stringResource(R.string.action_undo)) }
                }
                return@Column
            }
            NoticeBadges(s.massDelivery, s.urgent, s.needsPassword, s.hub, needsHours(s), s.instruction, joint)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onGo) { Text(stringResource(R.string.action_go)) }
                OutlinedButton(onClick = onStreetView) { Text(stringResource(R.string.action_street_view)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onDelivered) { Text(stringResource(R.string.action_delivered)) }
                OutlinedButton(onClick = onNotDelivered) { Text(stringResource(R.string.action_not_delivered)) }
            }
            if (joint >= 2 || s.separate) {
                TextButton(onClick = onSeparate) {
                    Text(stringResource(if (s.separate) R.string.action_regroup else R.string.action_separate))
                }
            }
        }
    }
}

@Composable
private fun stringResourceCount(n: Int): String = androidx.compose.ui.res.pluralStringResource(R.plurals.packages, n, n)

@Composable
private fun ImportMessage(text: Int, onClose: () -> Unit) {
    Column { Text(stringResource(text)); TextButton(onClick = onClose) { Text(stringResource(R.string.action_cancel)) } }
}

@Composable
private fun ImportReview(items: List<StopSuggestion>, onEdit: (Int, StopSuggestion) -> Unit, onConfirm: () -> Unit, onCancel: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.stops_import_review, items.size), style = MaterialTheme.typography.titleSmall)
            items.forEachIndexed { i, s ->
                OutlinedTextField(s.address, { onEdit(i, s.copy(address = it)) }, label = { Text("# ${s.bagCodes.orEmpty()}") }, modifier = Modifier.fillMaxWidth())
                NoticeBadges(false, false, false, s.hub, s.businessHours, s.instruction)
                s.recipient?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                NoticeToggles(s.massDelivery, s.urgent, s.needsPassword) { m, u, p -> onEdit(i, s.copy(massDelivery = m, urgent = u, needsPassword = p)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onConfirm) { Text(stringResource(R.string.action_save)) }
                TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    }
}

@Composable
fun NoticeToggles(mass: Boolean, urgent: Boolean, password: Boolean, onChange: (Boolean, Boolean, Boolean) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(urgent, { onChange(mass, !urgent, password) }, { Text(stringResource(R.string.notice_urgent)) })
        FilterChip(password, { onChange(mass, urgent, !password) }, { Text(stringResource(R.string.notice_password)) })
        FilterChip(mass, { onChange(!mass, urgent, password) }, { Text(stringResource(R.string.notice_mass)) })
    }
}

@Composable
fun StopDetailRoute(onDone: () -> Unit, viewModel: StopDetailViewModel = hiltViewModel()) {
    val stop by viewModel.stop.collectAsStateWithLifecycle()
    val place by viewModel.place.collectAsStateWithLifecycle()
    val done by viewModel.done.collectAsStateWithLifecycle()
    LaunchedEffect(done) { if (done) onDone() }
    val s = stop ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Camera writes to a private cache file exposed only to the camera app via FileProvider.
    val captureFile = remember { File(context.cacheDir, "camera/place.jpg").apply { parentFile?.mkdirs() } }
    val captureUri = remember { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", captureFile) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) viewModel.setPhoto(captureUri) }
    var notes by rememberSaveable(place?.notes) { mutableStateOf(place?.notes.orEmpty()) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.stop_detail_title, s.sequence), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        NoticeBadges(s.massDelivery, s.urgent, s.needsPassword, s.hub, needsHours(s), s.instruction)
        s.recipient?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        if (needsHours(s)) OutlinedButton(onClick = { context.startOr(hoursSearchIntent(s), null) }) { Text(stringResource(R.string.action_search_hours)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { context.startOr(navigateIntent(s.address), mapSearchIntent(s.address)) }) { Text(stringResource(R.string.action_go)) }
            OutlinedButton(onClick = { scope.launch { context.startOr(streetViewIntent(context, s.address) ?: mapSearchIntent(s.address), mapSearchIntent(s.address)) } }) {
                Text(stringResource(R.string.action_street_view))
            }
        }
        Text(stringResource(R.string.place_photo_title), style = MaterialTheme.typography.titleMedium)
        place?.photoId?.let { PhotoPreview(viewModel.photoFile(it)) } ?: Text(stringResource(R.string.place_photo_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { camera.launch(captureUri) }) { Text(stringResource(if (place?.photoId == null) R.string.place_photo_take else R.string.place_photo_replace)) }
        OutlinedTextField(notes, { notes = it }, label = { Text(stringResource(R.string.place_notes)) }, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = { viewModel.setNotes(notes) }, enabled = notes != place?.notes.orEmpty()) { Text(stringResource(R.string.place_notes_save)) }

        Text(stringResource(R.string.stop_edit_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        OutlinedTextField(s.address, { v -> viewModel.edit { it.copy(address = v) } }, label = { Text(stringResource(R.string.stop_address)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(s.bagCodes.orEmpty(), { v -> viewModel.edit { it.copy(bagCodes = v) } }, label = { Text(stringResource(R.string.stop_bags)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (needsHours(s)) OutlinedTextField(
            s.shopHours.orEmpty(), { v -> viewModel.edit { it.copy(shopHours = v) } },
            label = { Text(stringResource(R.string.stop_shop_hours)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            s.packageCount?.toString().orEmpty(), { v -> viewModel.edit { it.copy(packageCount = v.filter(Char::isDigit).take(3).toIntOrNull()) } },
            label = { Text(stringResource(R.string.stop_packages)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
        )
        NoticeToggles(s.massDelivery, s.urgent, s.needsPassword) { m, u, p -> viewModel.edit { it.copy(massDelivery = m, urgent = u, needsPassword = p) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { viewModel.save() }, enabled = s.address.isNotBlank()) { Text(stringResource(R.string.action_save)) }
            TextButton(onClick = onDone) { Text(stringResource(R.string.action_cancel)) }
            TextButton(onClick = { viewModel.delete() }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun PhotoPreview(file: File) {
    val bmp by produceState<ImageBitmap?>(null, file, file.lastModified()) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, b)
                var sample = 1
                while (b.outWidth / sample > 1600 || b.outHeight / sample > 1600) sample *= 2
                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
    }
    bmp?.let { Image(it, stringResource(R.string.place_photo_title), contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) }
}


/** Park-and-walk plan: where to park, which bags to take, walking order, totals vs the 6 h limit. */
@Composable
private fun RoutePlanCard(plan: RoutePlanner.Plan, onGoPark: (String) -> Unit, onApply: () -> Unit, onClose: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = if (plan.overLimit) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val h = (plan.minutes / 60).toInt()
            val m = (plan.minutes % 60).toInt()
            Text(stringResource(R.string.route_summary, h, m, plan.parkings.size, plan.driveKm, plan.walkKm), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(if (plan.overLimit) R.string.route_over_limit else R.string.route_estimate_note), style = MaterialTheme.typography.bodySmall)
            if (plan.withoutLocation.isNotEmpty()) Text(stringResource(R.string.route_unlocated, plan.withoutLocation.size), color = MaterialTheme.colorScheme.error)
            plan.parkings.forEachIndexed { i, p ->
                Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(stringResource(R.string.route_parking, i + 1, p.parkAt.address), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.route_bags, p.bags.ifEmpty { listOf(stringResource(R.string.no_bag)) }.joinToString(", "), p.packages), style = MaterialTheme.typography.bodyMedium)
                    p.stops.forEach { s -> Text("· ${s.address}", style = MaterialTheme.typography.bodySmall) }
                    TextButton(onClick = { onGoPark(p.parkAt.address) }) { Text(stringResource(R.string.route_go_park)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onApply) { Text(stringResource(R.string.route_apply)) }
                TextButton(onClick = onClose) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    }
}
