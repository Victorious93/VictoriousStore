package com.victorious.store.ui

import android.app.Application
import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.victorious.store.extensions.Example
import com.victorious.store.extensions.examples
import com.victorious.store.extensions.exportOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ExtensionsViewModel(app: Application) : AndroidViewModel(app) {
    var entries by mutableStateOf(emptyList<Example>())
        private set
    var status by mutableStateOf("Checking bundled examples…")
        private set
    var busy by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            try {
                entries = withContext(Dispatchers.IO) { examples { app.assets.open(it) } }
                status = ""
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = "Bundled examples failed validation. Export is disabled."
            }
        }
    }

    fun pickerUnavailable() {
        status = "No document picker is available. Enable a document provider to save files."
    }

    fun save(filename: String?, uri: Uri?) {
        if (busy || uri == null) return
        val item = entries.singleOrNull { it.filename == filename }
        if (uri.scheme != "content" || item == null) {
            status = "Please select the example and destination again."
            return
        }
        busy = true
        status = "Saving and checking $filename…"
        viewModelScope.launch {
            try {
                val resolver = getApplication<Application>().contentResolver
                withContext(Dispatchers.IO) {
                    item.export(
                        { checkNotNull(resolver.openOutputStream(uri, "wt")) },
                        { checkNotNull(resolver.openInputStream(uri)).buffered() },
                    )
                }
                status = "Saved $filename and verified its contents."
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = "Could not verify $filename. Discard any partial copy and try another location."
            } finally {
                busy = false
            }
        }
    }
}

@Composable
internal fun ExtensionsScreen(vm: ExtensionsViewModel = viewModel()) {
    var query by rememberSaveable { mutableStateOf("") }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        vm.save(pending, it)
        pending = null
    }
    val entries = vm.entries
    val shown = entries.filter { it.matches(query) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search by host, package or capability") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (vm.status.isNotEmpty()) Text(vm.status, Modifier.padding(vertical = 8.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            item {
                Text("Offline extension examples", style = MaterialTheme.typography.titleLarge)
                Text("These unsigned files grant no access. Keep their filenames and select all required files together for review in the host app.")
            }
            if (shown.isEmpty() && entries.isNotEmpty()) item { Text("No matches. Try a different search.") }
            items(shown, key = { it.filename }) { entry ->
                val m = entry.manifest
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(m.host, color = MaterialTheme.colorScheme.primary)
                        Text(m.name + " · " + m.version, style = MaterialTheme.typography.titleLarge)
                        Text(m.id)
                        Text("Requests  " + m.requests.joinToString().ifEmpty { "None" })
                        Text("Requires  " + m.requires.entries.joinToString { it.key + " " + it.value }.ifEmpty { "None" })
                        SelectionContainer {
                            Text("SHA-256\n" + m.sha256, style = MaterialTheme.typography.bodySmall)
                        }
                        val order = exportOrder(entries, entry)
                        if (order.size > 1) Text("Save both files in this order")
                        order.forEach { file ->
                            OutlinedButton(
                                enabled = !vm.busy && pending == null,
                                onClick = {
                                    pending = file.filename
                                    try {
                                        picker.launch(file.filename)
                                    } catch (_: ActivityNotFoundException) {
                                        pending = null
                                        vm.pickerUnavailable()
                                    }
                                },
                            ) { Text("Save " + file.filename) }
                        }
                    }
                }
            }
        }
    }
}
