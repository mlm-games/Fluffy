package app.fluffy.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.fluffy.remote.RemoteConnection
import app.fluffy.remote.RemoteConnectionRepository
import app.fluffy.remote.RemoteProtocol
import app.fluffy.remote.GeneratedSshKeyPair
import app.fluffy.remote.SshKeyGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ConnectionForm(
    val id: String = "",
    val name: String = "",
    val protocol: RemoteProtocol = RemoteProtocol.SFTP,
    val host: String = "",
    val portText: String = "22",
    val username: String = "",
    val password: String = "",
    val share: String = "",
    val domain: String = "",
    val startPath: String = "/",
    val https: Boolean = false,
    val privateKeyPath: String = "",
    val cleartextConfirmed: Boolean = false
)

class ConnectionsViewModel(
    private val repository: RemoteConnectionRepository,
    val remote: app.fluffy.remote.RemoteManager
) : ViewModel() {

    val connections: StateFlow<List<RemoteConnection>> = repository.connections.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    private val _form = MutableStateFlow(ConnectionForm())
    val form: StateFlow<ConnectionForm> = _form

    fun setForm(form: ConnectionForm) {
        _form.value = form
    }

    fun update(
        name: String? = null,
        protocol: RemoteProtocol? = null,
        host: String? = null,
        portText: String? = null,
        username: String? = null,
        password: String? = null,
        share: String? = null,
        domain: String? = null,
        startPath: String? = null,
        https: Boolean? = null,
        privateKeyPath: String? = null,
        cleartextConfirmed: Boolean? = null
    ) {
        val current = _form.value
        setForm(
            current.copy(
                name = name ?: current.name,
                protocol = protocol ?: current.protocol,
                host = host ?: current.host,
                portText = portText ?: current.portText,
                username = username ?: current.username,
                password = password ?: current.password,
                share = share ?: current.share,
                domain = domain ?: current.domain,
                startPath = startPath ?: current.startPath,
                https = https ?: current.https,
                privateKeyPath = privateKeyPath ?: current.privateKeyPath,
                cleartextConfirmed = cleartextConfirmed ?: current.cleartextConfirmed
            )
        )
    }

    fun edit(connection: RemoteConnection) {
        setForm(
            ConnectionForm(
                id = connection.id,
                name = connection.name,
                protocol = connection.protocol,
                host = connection.host,
                portText = connection.port.toString(),
                username = connection.username,
                password = "",
                share = connection.share,
                domain = connection.domain,
                startPath = connection.startPath,
                https = connection.https,
                privateKeyPath = connection.privateKeyPath
            )
        )
    }

    fun clearForm() {
        setForm(ConnectionForm())
    }

    var generatedPublicKey by mutableStateOf<GeneratedSshKeyPair?>(null)
        private set

    var keyMessage by mutableStateOf<String?>(null)
        private set

    fun generateKey(filesDir: File) {
        val current = _form.value
        viewModelScope.launch(Dispatchers.IO) {
            keyMessage = null
            runCatching {
                withContext(Dispatchers.IO) {
                    SshKeyGenerator.generateToDirectory(
                        directory = File(filesDir, "ssh"),
                        baseName = SshKeyGenerator.safeKeyBaseName(
                            current.host.ifBlank { current.name }.ifBlank { current.username }
                        ),
                        comment = listOf(current.username, current.host)
                            .filter { it.isNotBlank() }
                            .joinToString("@")
                            .ifBlank { "fluffy" }
                    )
                }
            }.fold(
                onSuccess = { pair ->
                    generatedPublicKey = pair
                    update(privateKeyPath = pair.privateKeyFile.absolutePath)
                    keyMessage = "Key generated. Save the public key on the server."
                },
                onFailure = { keyMessage = "Key generation failed: ${it.message}" }
            )
        }
    }

    fun clearGeneratedKey() {
        generatedPublicKey = null
        keyMessage = null
    }

    fun save(): Boolean {
        val current = _form.value
        val name = current.name.trim()
        val host = current.host.trim()
        if (name.isEmpty() || host.isEmpty()) return false
        val port = current.portText.trim().toIntOrNull()
            ?: current.protocol.defaultPort(current.https)
        if (port !in 1..65535) return false
        val cleartext = current.protocol == RemoteProtocol.FTP ||
            (current.protocol == RemoteProtocol.WEBDAV && !current.https)
        if (cleartext && !current.cleartextConfirmed) return false
        val connection = RemoteConnection(
            id = current.id,
            name = name,
            protocol = current.protocol,
            host = host,
            port = port,
            username = current.username.trim(),
            password = if (current.id.isNotBlank() && current.password.isEmpty() &&
                current.privateKeyPath.isBlank()
            ) {
                connections.value.firstOrNull { it.id == current.id }?.password.orEmpty()
            } else current.password,
            share = current.share.trim(),
            domain = current.domain.trim(),
            startPath = current.startPath.ifBlank { "/" },
            https = current.https,
            privateKeyPath = current.privateKeyPath.trim()
        )
        viewModelScope.launch(Dispatchers.IO) {
            if (current.id.isNotBlank()) remote.close(current.id)
            repository.add(connection)
        }
        return true
    }

    fun remove(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            remote.close(id)
            repository.remove(id)
        }
    }
}
