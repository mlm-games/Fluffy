package app.fluffy.remote

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.InputStream
import java.io.OutputStream

class RemoteManager(
    private val repository: RemoteConnectionRepository,
    private val filesDir: File
) {
    private val cache = HashMap<String, Pair<String, RemoteFileSystem>>()

    private fun fingerprint(connection: RemoteConnection): String = listOf(
        connection.id, connection.protocol.name, connection.host, connection.port.toString(),
        connection.username, connection.password, connection.share, connection.domain,
        connection.startPath, connection.https.toString()
    ).joinToString("\u0000")

    fun isRemote(uri: Uri): Boolean = RemoteProtocol.fromScheme(uri.scheme) != null

    fun connectionFor(uri: Uri): RemoteConnection? {
        val protocol = RemoteProtocol.fromScheme(uri.scheme) ?: return null
        val id = uri.host ?: return null
        return connections().firstOrNull { it.id == id && it.protocol == protocol }
    }

    private fun connections(): List<RemoteConnection> =
        runBlocking(Dispatchers.IO) { repository.connections.first() }

    private fun fileSystem(uri: Uri): RemoteFileSystem {
        val connection = connectionFor(uri)
            ?: throw IllegalStateException("Unknown remote connection: ${uri.host}")
        val key = fingerprint(connection)
        synchronized(cache) {
            val cached = cache[connection.id]
            if (cached != null && cached.first == key) return cached.second
            cached?.second?.let { runCatching { it.close() } }
            val fs: RemoteFileSystem = when (connection.protocol) {
                RemoteProtocol.SFTP -> SftpFileSystem(connection, File(filesDir, "known_hosts"))
                RemoteProtocol.FTP -> FtpFileSystem(connection, filesDir)
                RemoteProtocol.SMB -> SmbFileSystem(connection)
                RemoteProtocol.WEBDAV -> WebDavFileSystem(connection)
            }
            cache[connection.id] = key to fs
            return fs
        }
    }

    fun path(uri: Uri): String {
        val raw = uri.path ?: "/"
        return normalize(raw)
    }

    fun rootUri(connection: RemoteConnection): Uri {
        var builder = Uri.Builder()
            .scheme(connection.protocol.scheme)
            .encodedAuthority(connection.id)
        val path = normalize(connection.startPath)
        path.split('/').filter { it.isNotEmpty() }.forEach { builder = builder.appendPath(it) }
        return builder.build()
    }

    fun child(uri: Uri, name: String): Uri {
        var builder = Uri.Builder()
            .scheme(uri.scheme)
            .encodedAuthority(uri.host.orEmpty())
        val parts = (path(uri).split('/').filter { it.isNotEmpty() } + name)
        parts.forEach { builder = builder.appendPath(it) }
        return builder.build()
    }

    fun parent(uri: Uri): Uri? {
        val parts = path(uri).split('/').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        var builder = Uri.Builder()
            .scheme(uri.scheme)
            .encodedAuthority(uri.host.orEmpty())
        parts.dropLast(1).forEach { builder = builder.appendPath(it) }
        return builder.build()
    }

    fun nameOf(uri: Uri): String = path(uri).substringAfterLast('/').ifBlank { "/" }

    fun list(uri: Uri): List<RemoteEntry> = fileSystem(uri).list(path(uri))

    fun openIn(uri: Uri): InputStream = fileSystem(uri).openIn(path(uri))

    fun openOut(uri: Uri): OutputStream = fileSystem(uri).openOut(path(uri))

    fun mkdir(uri: Uri): Boolean = fileSystem(uri).mkdir(path(uri))

    fun delete(uri: Uri): Boolean = fileSystem(uri).delete(path(uri))

    fun rename(from: Uri, to: Uri): Boolean =
        fileSystem(from).rename(path(from), path(to))

    fun exists(uri: Uri): Boolean = fileSystem(uri).exists(path(uri))

    fun isDirectory(uri: Uri): Boolean = fileSystem(uri).isDirectory(path(uri))

    fun knownHostLine(host: String, port: Int): String? {
        val bare = host.removePrefix("[").substringBefore("]")
        val file = File(filesDir, "known_hosts")
        if (!file.exists()) return null
        return runCatching {
            file.readLines().firstOrNull { line ->
                val parts = line.trim().split(Regex("\\s+"), limit = 3)
                parts.size >= 3 && parts[0] == "[$bare]:$port"
            }
        }.getOrNull()
    }

    fun hostKeyFingerprint(host: String, port: Int): String? {
        val bare = host.removePrefix("[").substringBefore("]")
        val line = knownHostLine(bare, port) ?: return null
        val key = line.trim().split(Regex("\\s+"), limit = 3).getOrNull(2) ?: return null
        val bytes = runCatching { android.util.Base64.decode(key, android.util.Base64.DEFAULT) }.getOrNull()
            ?: return null
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    fun forgetHost(host: String, port: Int) {
        val bare = host.removePrefix("[").substringBefore("]")
        val file = File(filesDir, "known_hosts")
        if (!file.exists()) return
        val remaining = runCatching {
            file.readLines().filterNot { line ->
                val parts = line.trim().split(Regex("\\s+"), limit = 3)
                parts.size >= 3 && parts[0] == "[$bare]:$port"
            }
        }.getOrDefault(emptyList())
        file.writeText(remaining.joinToString("\n", postfix = if (remaining.isEmpty()) "" else "\n"))
        synchronized(cache) {
            cache.entries.removeIf { it.value.first.contains(host) && it.value.first.contains(port.toString()) }
        }
    }

    fun close(connectionId: String) {
        synchronized(cache) {
            cache.remove(connectionId)?.second?.let { runCatching { it.close() } }
        }
    }

    fun closeAll() {
        synchronized(cache) {
            cache.values.forEach { runCatching { it.second.close() } }
            cache.clear()
        }
    }

    fun normalize(raw: String): String {
        val parts = mutableListOf<String>()
        raw.replace('\\', '/').split('/').filter { it.isNotEmpty() }.forEach { part ->
            when (part) {
                "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts += part
            }
        }
        return "/" + parts.joinToString("/")
    }
}
