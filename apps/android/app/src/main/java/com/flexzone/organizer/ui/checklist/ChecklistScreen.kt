package com.flexzone.organizer.ui.checklist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.flexzone.organizer.R
import com.flexzone.organizer.domain.model.ChecklistEntry
import com.flexzone.organizer.domain.model.ChecklistItem
import com.flexzone.organizer.domain.repository.ChecklistRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val CHECKLIST_TAG = "checklist_screen"

@HiltViewModel
class ChecklistViewModel @Inject constructor(
    private val repository: ChecklistRepository,
    clock: Clock,
) : ViewModel() {
    val today: LocalDate = LocalDate.now(clock)

    val day: StateFlow<List<ChecklistEntry>?> = repository.observeDay(today)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val items: StateFlow<List<ChecklistItem>?> = repository.observeItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun go(block: suspend ChecklistRepository.() -> Unit) { viewModelScope.launch { repository.block() } }

    fun toggle(itemId: String, checked: Boolean) = go { setChecked(today, itemId, checked) }
    fun add(title: String) = go { addItem(title) }
    fun addSuggested(titles: List<String>) = go { addItems(titles) }
    fun rename(id: String, title: String) = go { rename(id, title) }
    fun setEnabled(id: String, enabled: Boolean) = go { setEnabled(id, enabled) }
    fun delete(id: String) = go { delete(id) }
    fun move(id: String, up: Boolean) = go { move(id, up) }
}

@Composable
fun ChecklistRoute(viewModel: ChecklistViewModel = hiltViewModel()) {
    val day by viewModel.day.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val suggested = stringArrayResource(R.array.checklist_suggested).toList()
    ChecklistScreen(
        day = day,
        items = items,
        onToggle = viewModel::toggle,
        onAdd = viewModel::add,
        onAddSuggested = { viewModel.addSuggested(suggested) },
        onRename = viewModel::rename,
        onSetEnabled = viewModel::setEnabled,
        onDelete = viewModel::delete,
        onMove = viewModel::move,
    )
}

@Composable
fun ChecklistScreen(
    day: List<ChecklistEntry>?,
    items: List<ChecklistItem>?,
    onToggle: (String, Boolean) -> Unit,
    onAdd: (String) -> Unit,
    onAddSuggested: () -> Unit,
    onRename: (String, String) -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onMove: (String, Boolean) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag(CHECKLIST_TAG),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.checklist_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                FilterChip(selected = editing, onClick = { editing = !editing }, label = { Text(stringResource(R.string.checklist_edit)) })
            }
        }
        if (items != null && items.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(stringResource(R.string.checklist_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = onAddSuggested) { Text(stringResource(R.string.checklist_add_suggested)) }
                }
            }
        }
        if (!editing) {
            val entries = day.orEmpty()
            if (entries.isNotEmpty()) {
                item {
                    val done = entries.count { it.checked }
                    Text(stringResource(R.string.checklist_progress, done, entries.size), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(
                        progress = { done.toFloat() / entries.size },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                }
            }
            items(entries, key = { it.item.id }) { e ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = e.checked, role = Role.Checkbox, onValueChange = { onToggle(e.item.id, it) }),
                ) {
                    Checkbox(checked = e.checked, onCheckedChange = null)
                    Text(e.item.title, modifier = Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        } else {
            val list = items.orEmpty()
            items(list, key = { it.id }) { item ->
                EditableRow(
                    item = item,
                    isFirst = item == list.first(),
                    isLast = item == list.last(),
                    onRename = onRename,
                    onSetEnabled = onSetEnabled,
                    onDelete = onDelete,
                    onMove = onMove,
                )
            }
            item { AddItemRow(onAdd) }
        }
    }
}

@Composable
private fun EditableRow(
    item: ChecklistItem,
    isFirst: Boolean,
    isLast: Boolean,
    onRename: (String, String) -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onMove: (String, Boolean) -> Unit,
) {
    var text by rememberSaveable(item.id, item.title) { mutableStateOf(item.title) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; onRename(item.id, it) },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = item.enabled, onCheckedChange = { onSetEnabled(item.id, it) })
        IconButton(onClick = { onMove(item.id, true) }, enabled = !isFirst) {
            Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.action_move_up))
        }
        IconButton(onClick = { onMove(item.id, false) }, enabled = !isLast) {
            Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.action_move_down))
        }
        IconButton(onClick = { onDelete(item.id) }) {
            Icon(Icons.Filled.Delete, stringResource(R.string.action_delete))
        }
    }
}

@Composable
private fun AddItemRow(onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.checklist_new_item)) },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = { onAdd(text); text = "" },
            enabled = text.isNotBlank(),
            modifier = Modifier.padding(start = 8.dp),
        ) { Text(stringResource(R.string.action_add)) }
    }
}
