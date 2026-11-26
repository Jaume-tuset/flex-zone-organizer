package com.flexzone.organizer.ui.settings

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.flexzone.organizer.R
import com.flexzone.organizer.data.repository.SecureNotesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SecureNotesViewModel @Inject constructor(private val repository: SecureNotesRepository) : ViewModel() {
    val titles: StateFlow<List<Pair<String, String>>?> = repository.observeTitles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun add(title: String, body: String) = viewModelScope.launch { repository.save(null, title, body) }
    suspend fun reveal(id: String): String? = repository.reveal(id)
    fun delete(id: String) = viewModelScope.launch { repository.delete(id) }
}

/** Private notes: content encrypted at rest, hidden until "Mostrar", screenshots blocked on this screen. */
@Composable
fun SecureNotesRoute(viewModel: SecureNotesViewModel = hiltViewModel()) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    val titles by viewModel.titles.collectAsStateWithLifecycle()
    val revealed = remember { mutableStateMapOf<String, String>() }
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(stringResource(R.string.secure_notes_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.secure_notes_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(titles.orEmpty(), key = { it.first }) { (id, noteTitle) ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(noteTitle, style = MaterialTheme.typography.titleMedium)
                    val text = revealed[id]
                    if (text != null) SelectionContainer { Text(text, style = MaterialTheme.typography.bodyLarge) }
                    else Text("••••••••", style = MaterialTheme.typography.bodyLarge)
                    Row {
                        if (text == null) {
                            TextButton(onClick = { scope.launch { revealed[id] = viewModel.reveal(id) ?: context.getString(R.string.secure_note_error) } }) {
                                Text(stringResource(R.string.action_show))
                            }
                        } else {
                            TextButton(onClick = { revealed.remove(id) }) { Text(stringResource(R.string.action_hide)) }
                            TextButton(onClick = { copySensitive(context, text) }) { Text(stringResource(R.string.action_copy)) }
                        }
                        TextButton(onClick = { revealed.remove(id); viewModel.delete(id) }) {
                            Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.secure_notes_new), style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.rule_title)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(body, { body = it }, label = { Text(stringResource(R.string.secure_note_body)) }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Button(onClick = { viewModel.add(title, body); title = ""; body = "" }, enabled = title.isNotBlank() && body.isNotBlank()) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

/** Marks the clip as sensitive so Android 13+ hides it from the clipboard preview. */
private fun copySensitive(context: Context, text: String) {
    val clip = ClipData.newPlainText("FZO", text)
    if (Build.VERSION.SDK_INT >= 33) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
}
