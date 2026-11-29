package app.fluffy.ui.screens

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.fluffy.R
import app.fluffy.remote.RemoteConnection
import app.fluffy.remote.RemoteProtocol
import app.fluffy.viewmodel.ConnectionsViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ConnectionsScreen(
    onBack: () -> Unit,
    onOpenConnection: (RemoteConnection) -> Unit,
    viewModel: ConnectionsViewModel = koinViewModel()
) {
    val connections by viewModel.connections.collectAsState()
    val form by viewModel.form.collectAsState()
    val generated = viewModel.generatedPublicKey
    val keyMessage = viewModel.keyMessage
    var editing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var pendingSave by remember { mutableStateOf<String?>(null) }
    val saveKeyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val text = pendingSave
        pendingSave = null
        if (uri != null && text != null) {
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Text(
                    text = "Connections",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    viewModel.clearForm()
                    editing = true
                }) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Add connection"
                    )
                }
            }
        }

        if (editing) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)
            ) {
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ConnectionField(
                            value = form.name,
                            onValueChange = { viewModel.update(name = it) },
                            label = stringResource(R.string.name)
                        )
                        ConnectionField(
                            value = form.host,
                            onValueChange = { viewModel.update(host = it) },
                            label = "Host"
                        )
                        ConnectionField(
                            value = form.portText,
                            onValueChange = { viewModel.update(portText = it) },
                            label = "Port",
                            numeric = true
                        )
                        ConnectionField(
                            value = form.username,
                            onValueChange = { viewModel.update(username = it) },
                            label = "Username"
                        )
                        ConnectionField(
                            value = form.password,
                            onValueChange = { viewModel.update(password = it) },
                            label = stringResource(R.string.password_plain),
                            password = true
                        )
                        if (form.protocol == RemoteProtocol.SFTP) {
                            ConnectionField(
                                value = form.privateKeyPath,
                                onValueChange = { viewModel.update(privateKeyPath = it) },
                                label = "Private key path"
                            )
                            Button(
                                onClick = { viewModel.generateKey(context.filesDir) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            ) {
                                Icon(Icons.Default.VpnKey, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Generate key pair")
                            }
                            keyMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                        ConnectionField(
                            value = form.share,
                            onValueChange = { viewModel.update(share = it) },
                            label = stringResource(R.string.share)
                        )
                        ConnectionField(
                            value = form.domain,
                            onValueChange = { viewModel.update(domain = it) },
                            label = "Domain"
                        )
                        ConnectionField(
                            value = form.startPath,
                            onValueChange = { viewModel.update(startPath = it) },
                            label = "Start path"
                        )

                        Text(
                            text = "Protocol",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RemoteProtocol.entries.forEach { protocol ->
                                FilterChip(
                                    selected = form.protocol == protocol,
                                    onClick = { viewModel.update(protocol = protocol) },
                                    label = { Text(protocol.name) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        if (form.protocol == RemoteProtocol.WEBDAV) {
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "HTTPS",
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = form.https,
                                    onCheckedChange = { viewModel.update(https = it) }
                                )
                            }
                        }

                        val cleartext = form.protocol == RemoteProtocol.FTP ||
                            (form.protocol == RemoteProtocol.WEBDAV && !form.https)
                        if (cleartext) {
                            Card(Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Unencrypted connection. Credentials and files can be intercepted.",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Checkbox(
                                        checked = form.cleartextConfirmed,
                                        onCheckedChange = { viewModel.update(cleartextConfirmed = it) }
                                    )
                                }
                            }
                        }

                        generated?.let { key ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Public key (add to server)",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = key.publicKey,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = {
                                            clipboard.setText(AnnotatedString(key.publicKey))
                                        }) {
                                            Icon(Icons.Default.ContentCopy, null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Copy")
                                        }
                                        TextButton(onClick = {
                                            pendingSave = key.publicKey
                                            saveKeyLauncher.launch(key.publicKeyFile.name)
                                        }) {
                                            Icon(Icons.Default.Save, null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Save")
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = { if (viewModel.save()) editing = false },
                                modifier = Modifier.heightIn(min = 56.dp).weight(1f)
                            ) {
                                Text(stringResource(R.string.save))
                            }
                            TextButton(
                                onClick = { editing = false },
                                modifier = Modifier.heightIn(min = 56.dp).weight(1f)
                            ) {
                                Text(stringResource(R.string.cancel))
                            }
                        }
                    }
                }
            }
        } else if (connections.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No connections yet")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(connections, key = { it.id }) { connection ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = connection.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${connection.protocol.name} · ${connection.host}:${connection.port}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { onOpenConnection(connection) },
                                modifier = Modifier.heightIn(min = 56.dp)
                            ) {
                                Icon(
                                    Icons.Default.FolderOpen,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Open")
                            }
                            TextButton(
                                onClick = {
                                    viewModel.edit(connection)
                                    editing = true
                                },
                                modifier = Modifier.heightIn(min = 56.dp)
                            ) {
                                Text(stringResource(R.string.edit))
                            }
                            if (connection.protocol == RemoteProtocol.SFTP) {
                                val fingerprint = viewModel.remote.hostKeyFingerprint(connection.host, connection.port)
                                if (fingerprint != null) {
                                    Text(
                                        text = "Host key: $fingerprint",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    TextButton(onClick = {
                                        viewModel.remote.forgetHost(connection.host, connection.port)
                                    }) { Text("Forget key") }
                                }
                            }
                            TextButton(
                                onClick = { viewModel.remove(connection.id) },
                                modifier = Modifier.heightIn(min = 56.dp)
                            ) {
                                Text(stringResource(R.string.delete))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    password: Boolean = false,
    numeric: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = if (numeric) {
            KeyboardOptions(keyboardType = KeyboardType.Number)
        } else {
            KeyboardOptions.Default
        }
    )
}
