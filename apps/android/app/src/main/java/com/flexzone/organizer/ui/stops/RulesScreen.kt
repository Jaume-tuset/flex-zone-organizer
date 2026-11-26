package com.flexzone.organizer.ui.stops

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.flexzone.organizer.data.repository.StopsRepository
import com.flexzone.organizer.domain.model.RuleNote
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val RULES_TAG = "rules_screen"

/** Summarised from the DMS sheets the user shared (procedures of their employer, editable). */
val DMS_RULES = listOf(
    "Cliente no está en casa" to
        "1. Llamar al cliente (la llamada debe durar más de 10 segundos para que cuente como contacto).\n" +
        "2. Enviar la notificación de llegada desde la app de reparto.\n" +
        "3. Enviar el SMS general (siempre, aunque no respondan).\n" +
        "4. Proceder con la entrega según el tipo (buzón, recepcionista, puerta…).\n" +
        "Negocios: llamar y avisar igual aunque esté cerrado.",
    "Fotos de entrega" to
        "En mano: paquete en el suelo, que no se vea la etiqueta blanca.\n" +
        "Recepcionista/portero: paquete en el suelo, sin etiqueta visible, una foto por paquete (no agrupar vecinos).\n" +
        "Buzón: foto del buzón con el paquete dentro; puede verse nombre y dirección.\n" +
        "Puerta principal: NUNCA en el felpudo, aunque el cliente lo pida.\n" +
        "No omitir nunca la foto: sin foto la entrega no queda registrada.",
)

@HiltViewModel
class RulesViewModel @Inject constructor(private val repository: StopsRepository) : ViewModel() {
    val rules: StateFlow<List<RuleNote>?> = repository.observeRules().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun add(title: String, body: String) = viewModelScope.launch { repository.addRules(listOf(title to body)) }
    fun loadDms() = viewModelScope.launch { repository.addRules(DMS_RULES) }
    fun save(rule: RuleNote) = viewModelScope.launch { repository.saveRule(rule) }
    fun delete(id: String) = viewModelScope.launch { repository.deleteRule(id) }
}

@Composable
fun RulesRoute(viewModel: RulesViewModel = hiltViewModel()) {
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    var newTitle by rememberSaveable { mutableStateOf("") }
    var newBody by rememberSaveable { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().testTag(RULES_TAG), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(stringResource(R.string.rules_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.rules_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (rules != null && rules!!.isEmpty()) item { OutlinedButton(onClick = viewModel::loadDms) { Text(stringResource(R.string.rules_load_dms)) } }
        items(rules.orEmpty(), key = { it.id }) { r -> RuleCard(r, viewModel::save, viewModel::delete) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.rules_new), style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(newTitle, { newTitle = it }, label = { Text(stringResource(R.string.rule_title)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(newBody, { newBody = it }, label = { Text(stringResource(R.string.rule_body)) }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Button(onClick = { viewModel.add(newTitle, newBody); newTitle = ""; newBody = "" }, enabled = newTitle.isNotBlank()) { Text(stringResource(R.string.action_add)) }
            }
        }
    }
}

@Composable
private fun RuleCard(rule: RuleNote, onSave: (RuleNote) -> Unit, onDelete: (String) -> Unit) {
    var editing by rememberSaveable(rule.id) { mutableStateOf(false) }
    var title by rememberSaveable(rule.id, rule.title) { mutableStateOf(rule.title) }
    var body by rememberSaveable(rule.id, rule.body) { mutableStateOf(rule.body) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (editing) {
                OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.rule_title)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(body, { body = it }, label = { Text(stringResource(R.string.rule_body)) }, minLines = 3, modifier = Modifier.fillMaxWidth())
            } else {
                Text(rule.title, style = MaterialTheme.typography.titleMedium)
                Text(rule.body, style = MaterialTheme.typography.bodyMedium)
            }
            Row {
                if (editing) TextButton(onClick = { onSave(rule.copy(title = title, body = body)); editing = false }, enabled = title.isNotBlank()) { Text(stringResource(R.string.action_save)) }
                else TextButton(onClick = { editing = true }) { Text(stringResource(R.string.rules_edit)) }
                TextButton(onClick = { onDelete(rule.id) }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
