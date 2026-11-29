package app.fluffy.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.fluffy.R
import app.fluffy.util.DuplicateScanner
import app.fluffy.viewmodel.DuplicatesViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun DuplicatesScreen(
    scopeLabel: String,
    onBack: () -> Unit,
    onDeleteSelected: (List<android.net.Uri>) -> Unit,
    viewModel: DuplicatesViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.find_duplicates),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = scopeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = viewModel::rescan, enabled = !state.isScanning) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.rescan)
                    )
                }
                if (state.isScanning) {
                    IconButton(onClick = viewModel::cancel) {
                        Icon(
                            Icons.Default.Stop,
                            contentDescription = stringResource(R.string.cancel)
                        )
                    }
                }
            }
        }

        if (state.isScanning) {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(4.dp))
        } else {
            Spacer(Modifier.fillMaxWidth().height(4.dp))
        }

        val result = state.result
        if (!state.isScanning && result != null) {
            val fileCount = result.groups.sumOf { it.files.size }
            Text(
                text = stringResource(
                    R.string.duplicates_summary,
                    result.groups.size,
                    fileCount,
                    result.visited
                ) + if (result.limited) " " + stringResource(R.string.duplicates_limited) else "",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        if (!state.isScanning && result?.groups.isNullOrEmpty()) {
            Box(
                Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.duplicates_empty))
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(result?.groups.orEmpty(), key = { it.files.first().toString() }) { group ->
                    DuplicateGroupCard(
                        group = group,
                        selected = state.selected,
                        formattedSize = Formatter.formatFileSize(context, group.size),
                        onToggle = viewModel::toggle,
                        onKeepFirst = { viewModel.keepFirst(group) }
                    )
                }
            }
        }

        Surface(color = MaterialTheme.colorScheme.primaryContainer) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.duplicates_selected, state.selected.size),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { confirmDelete = true },
                    enabled = state.selected.isNotEmpty()
                ) {
                    Icon(Icons.Default.Delete, null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text(stringResource(R.string.delete))
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete)) },
            text = {
                Text(
                    stringResource(
                        R.string.delete_entries_confirm,
                        state.selected.size
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val selected = state.selected.toList()
                    confirmDelete = false
                    onDeleteSelected(selected)
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateScanner.DuplicateGroup,
    selected: Set<android.net.Uri>,
    formattedSize: String,
    onToggle: (android.net.Uri) -> Unit,
    onKeepFirst: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.duplicates_group_size, formattedSize),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onKeepFirst) {
                    Text(stringResource(R.string.duplicates_keep_first))
                }
            }
            group.files.forEachIndexed { index, uri ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = uri in selected,
                        onCheckedChange = { onToggle(uri) }
                    )
                    Text(
                        text = group.names.getOrNull(index) ?: uri.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                }
            }
        }
    }
}
