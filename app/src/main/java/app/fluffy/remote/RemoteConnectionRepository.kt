package app.fluffy.remote

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.remoteConnectionsDataStore by preferencesDataStore(name = "remote_connections")

@Serializable
private data class StoredConnection(
    val id: String,
    val name: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
    val share: String,
    val domain: String,
    val startPath: String,
    val https: Boolean,
    val privateKeyPath: String = ""
)

class RemoteConnectionRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val cipher = RemoteCredentialCipher(context)

    val connections: Flow<List<RemoteConnection>> = context.remoteConnectionsDataStore.data.map { prefs ->
        decode(prefs[KEY]).map { it.toConnection(cipher) }
    }

    private fun decode(raw: String?): List<StoredConnection> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<StoredConnection>>(raw) }.getOrDefault(emptyList())
    }

    private suspend fun save(list: List<StoredConnection>) {
        context.remoteConnectionsDataStore.edit { it[KEY] = json.encodeToString(list) }
    }

    suspend fun add(connection: RemoteConnection) {
        val current = decodeCurrent().toMutableList()
        current.removeAll { it.id == connection.id }
        current += connection.toStored(cipher)
        save(current)
    }

    suspend fun update(connection: RemoteConnection) = add(connection)

    suspend fun remove(id: String) {
        save(decodeCurrent().filterNot { it.id == id })
    }

    private suspend fun decodeCurrent(): List<StoredConnection> {
        var result: List<StoredConnection> = emptyList()
        context.remoteConnectionsDataStore.edit { result = decode(it[KEY]) }
        return result
    }

    private fun StoredConnection.toConnection(cipher: RemoteCredentialCipher): RemoteConnection {
        val protocol = runCatching { RemoteProtocol.valueOf(protocol) }.getOrDefault(RemoteProtocol.SFTP)
        val path = startPath.ifBlank { "/" }
        return RemoteConnection(
            id = id,
            name = name,
            protocol = protocol,
            host = host,
            port = port,
            username = username,
            password = cipher.decrypt(password),
            share = share,
            domain = domain,
            startPath = if (path.startsWith("/")) path else "/$path",
            https = https,
            privateKeyPath = privateKeyPath
        )
    }

    private fun RemoteConnection.toStored(cipher: RemoteCredentialCipher): StoredConnection {
        val path = startPath.ifBlank { "/" }
        return StoredConnection(
            id = id.ifBlank { UUID.randomUUID().toString() },
            name = name.trim(),
            protocol = protocol.name,
            host = host.trim(),
            port = port,
            username = username.trim(),
            password = cipher.encrypt(password),
            share = share.trim(),
            domain = domain.trim(),
            startPath = if (path.startsWith("/")) path else "/$path",
            https = https,
            privateKeyPath = privateKeyPath.trim()
        )
    }

    companion object {
        private val KEY = stringPreferencesKey("connections")
    }
}
