package com.flexzone.organizer.ui.references

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.flexzone.organizer.R
import com.flexzone.organizer.domain.model.ReferenceKind
import com.flexzone.organizer.domain.model.WarehouseReference
import com.flexzone.organizer.domain.repository.ReferenceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val REFERENCES_TAG = "references_screen"

@HiltViewModel
class ReferencesViewModel @Inject constructor(private val repository: ReferenceRepository) : ViewModel() {
    val references: StateFlow<List<WarehouseReference>?> = repository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(kind: ReferenceKind, label: String, notes: String) =
        viewModelScope.launch { repository.add(listOf(Triple(kind, label, notes))) }

    fun addKnown(items: List<Triple<ReferenceKind, String, String?>>) = viewModelScope.launch { repository.add(items) }

    fun delete(id: String) = viewModelScope.launch { repository.delete(id) }
}

@Composable
fun ReferencesRoute(viewModel: ReferencesViewModel = hiltViewModel()) {
    val refs by viewModel.references.collectAsStateWithLifecycle()
    // References the product owner described (§4.3). Meanings of A17/N1 are explicitly unconfirmed.
    val unconfirmed = stringResource(R.string.reference_meaning_unconfirmed)
    val known = listOf(
        Triple(ReferenceKind.YARD, "Patio Norte (A-B)", null),
        Triple(ReferenceKind.YARD, "Patio Sur (Y-Z)", null),
        Triple(ReferenceKind.OTHER, "A17", unconfirmed),
        Triple(ReferenceKind.OTHER, "N1", unconfirmed),
    )
    ReferencesScreen(refs, viewModel::add, { viewModel.addKnown(known) }, viewModel::delete)
}

@Composable
fun ReferencesScreen(
    references: List<WarehouseReference>?,
    onAdd: (ReferenceKind, String, String) -> Unit,
    onAddKnown: () -> Unit,
    onDelete: (String) -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(ReferenceKind.YARD) }
    var label by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag(REFERENCES_TAG),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                stringResource(R.string.references_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.references_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (references != null && references.isEmpty()) {
            item { OutlinedButton(onClick = onAddKnown) { Text(stringResource(R.string.references_add_known)) } }
        }
        items(references.orEmpty(), key = { it.id }) { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.label, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        listOfNotNull(stringResource(r.kind.labelRes()), r.notes).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onDelete(r.id) }) { Icon(Icons.Filled.Delete, stringResource(R.string.action_delete)) }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
                Text(stringResource(R.string.references_new), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReferenceKind.entries.forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(stringResource(k.labelRes())) })
                    }
                }
                OutlinedTextField(label, { label = it }, label = { Text(stringResource(R.string.reference_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text(stringResource(R.string.reference_notes)) }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = { onAdd(kind, label, notes); label = ""; notes = "" },
                    enabled = label.isNotBlank(),
                ) { Text(stringResource(R.string.action_add)) }
            }
        }
    }
}

fun ReferenceKind.labelRes(): Int = when (this) {
    ReferenceKind.YARD -> R.string.reference_kind_yard
    ReferenceKind.POSITION -> R.string.reference_kind_position
    ReferenceKind.OTHER -> R.string.reference_kind_other
}
