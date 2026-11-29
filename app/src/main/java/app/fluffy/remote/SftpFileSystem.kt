package app.fluffy.remote

import android.util.Base64
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpException
import com.jcraft.jsch.UserInfo
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

class SftpFileSystem(
    private val connection: RemoteConnection,
    private val knownHostsFile: File
) : RemoteFileSystem {

    private val jsch = JSch()
    private val identityAdded = java.util.concurrent.atomic.AtomicBoolean(false)
    private val knownHosts = KnownHostsStore(knownHostsFile)
    private val lock = Any()
    private var session: Session
    private var channel: ChannelSftp
    private var closed = false

    private val userInfo = object : UserInfo {
        override fun getPassword(): String? = connection.password
        override fun getPassphrase(): String? = null
        override fun promptPassword(message: String?): Boolean = false
        override fun promptPassphrase(message: String?): Boolean = false
        override fun promptYesNo(message: String?): Boolean =
            message?.contains("REMOTE HOST IDENTIFICATION HAS CHANGED", ignoreCase = true) != true
        override fun showMessage(message: String?) = Unit
    }

    init {
        jsch.hostKeyRepository = knownHosts
        try {
            session = createSession()
            channel = openChannel(session)
        } catch (e: JSchException) {
            throw RuntimeException(
                "Unable to connect SFTP to ${connection.host}:${connection.port}: ${e.message}",
                e
            )
        }
    }

    override fun list(dir: String): List<RemoteEntry> = operate("list $dir") { rawList(dir) }

    override fun openIn(path: String): InputStream = operate("read $path") { channel.get(path) }

    override fun openOut(path: String): OutputStream = operate("write $path") { channel.put(path) }

    override fun mkdir(path: String): Boolean = operateBoolean("create $path") {
        try {
            channel.mkdir(path)
            try {
                channel.chmod(0x1ED, path)
            } catch (_: SftpException) {
            }
            true
        } catch (e: SftpException) {
            try {
                if (channel.stat(path).isDir) true else throw e
            } catch (_: SftpException) {
                throw e
            }
        }
    }

    override fun delete(path: String): Boolean = operateBoolean("delete $path") { rawDelete(path) }

    override fun rename(from: String, to: String): Boolean =
        operateBoolean("rename $from to $to") {
            channel.rename(from, to)
            true
        }

    override fun exists(path: String): Boolean = synchronized(lock) {
        try {
            channel.stat(path)
            true
        } catch (_: SftpException) {
            false
        } catch (_: JSchException) {
            false
        }
    }

    override fun isDirectory(path: String): Boolean = operate("stat $path") { channel.stat(path).isDir }

    override fun close() {
        synchronized(lock) {
            closed = true
            disconnect(session, channel)
        }
    }

    private fun createSession(): Session {
        val s = jsch.getSession(connection.username, connection.host, connection.port)
        val keyPath = connection.privateKeyPath
        if (keyPath.isNotBlank()) {
            val key = File(keyPath)
            require(key.exists()) { "Private key not found: $keyPath" }
            if (identityAdded.compareAndSet(false, true)) {
                jsch.addIdentity(key.absolutePath, connection.password.ifBlank { null })
            }
        } else {
            s.setPassword(connection.password.toByteArray(Charsets.UTF_8))
        }
        s.userInfo = userInfo
        s.setConfig("StrictHostKeyChecking", "ask")
        s.timeout = 15_000
        s.connect(15_000)
        return s
    }

    private fun openChannel(s: Session): ChannelSftp {
        val c = s.openChannel("sftp") as? ChannelSftp
            ?: throw RuntimeException(
                "Unable to open SFTP channel to ${connection.host}:${connection.port}"
            )
        c.connect()
        return c
    }

    private fun disconnect(s: Session, c: ChannelSftp) {
        try {
            c.disconnect()
        } catch (_: Exception) {
        }
        try {
            s.disconnect()
        } catch (_: Exception) {
        }
    }

    private fun reconnect() {
        if (closed) throw RuntimeException("SFTP connection is closed")
        disconnect(session, channel)
        session = createSession()
        channel = openChannel(session)
    }

    private fun reconnectOrThrow(operation: String) {
        try {
            reconnect()
        } catch (e: Exception) {
            throw RuntimeException(
                "SFTP $operation failed and reconnect failed: ${e.message}",
                e
            )
        }
    }

    private fun <T> operate(operation: String, block: () -> T): T {
        var attempt = 0
        while (true) {
            try {
                return synchronized(lock) { block() }
            } catch (e: JSchException) {
                if (attempt++ == 0 && !closed) {
                    reconnectOrThrow(operation)
                    continue
                }
                throw RuntimeException("SFTP $operation failed: ${e.message}", e)
            } catch (e: SftpException) {
                if (attempt++ == 0 && !closed) {
                    reconnectOrThrow(operation)
                    continue
                }
                throw RuntimeException("SFTP $operation failed: ${e.message}", e)
            }
        }
    }

    private fun operateBoolean(operation: String, block: () -> Boolean): Boolean {
        var attempt = 0
        while (true) {
            try {
                return synchronized(lock) { block() }
            } catch (e: SftpException) {
                if (attempt++ == 0 && !closed) {
                    reconnectOrThrow(operation)
                    continue
                }
                return false
            } catch (e: JSchException) {
                if (attempt++ == 0 && !closed) {
                    reconnectOrThrow(operation)
                    continue
                }
                throw RuntimeException("SFTP $operation failed: ${e.message}", e)
            }
        }
    }

    private fun rawList(dir: String): List<RemoteEntry> {
        val result = channel.ls(dir).map { entry ->
            val attrs = entry.attrs
            RemoteEntry(
                entry.filename,
                joinPath(dir, entry.filename),
                attrs.isDir,
                attrs.size,
                attrs.mTime * 1000L
            )
        }.filter { it.name != "." && it.name != ".." }.toMutableList()
        result.sortWith(compareBy<RemoteEntry> { !it.isDir }.thenBy { it.name.lowercase(Locale.ROOT) })
        return result
    }

    private fun rawDelete(path: String): Boolean {
        val attrs = channel.lstat(path)
        if (attrs.isLink) {
            channel.rm(path)
        } else if (attrs.isDir) {
            for (entry in rawList(path)) {
                if (!rawDelete(entry.path)) return false
            }
            channel.rmdir(path)
        } else {
            channel.rm(path)
        }
        return true
    }

    private fun normalize(path: String): String {
        val collapsed = path.trim().replace(Regex("/{2,}"), "/")
        return when {
            collapsed.isEmpty() -> "/"
            collapsed.startsWith("/") -> collapsed
            else -> "/$collapsed"
        }
    }

    private fun joinPath(base: String, name: String): String {
        val parent = normalize(base)
        val child = name.trim().replace(Regex("/{2,}"), "/").trim('/')
        if (child.isEmpty()) return parent
        return if (parent == "/") "/$child" else "$parent/$child"
    }

    private class KnownHostsStore(private val file: File) : HostKeyRepository {

        private data class StoredKey(val host: String, val type: String, val key: ByteArray)

        private val entries = mutableListOf<StoredKey>()

        init {
            load()
        }

        private fun canonicalHost(host: String): String {
            val lower = host.lowercase(Locale.ROOT)
            return if (lower.startsWith("[")) {
                val bare = lower.removePrefix("[").substringBefore("]")
                val storedPort = lower.substringAfter("]", "").removePrefix(":").ifBlank { "22" }
                "[$bare]:$storedPort"
            } else {
                val bare = lower.substringBefore(":")
                val storedPort = if (lower.contains(":")) lower.substringAfter(":") else "22"
                "[$bare]:$storedPort"
            }
        }

        private fun keyTypeToInt(type: String): Int = when (type) {
            "ssh-dss" -> HostKey.SSHDSS
            "ssh-rsa" -> HostKey.SSHRSA
            "ecdsa-sha2-nistp256" -> HostKey.ECDSA256
            "ecdsa-sha2-nistp384" -> HostKey.ECDSA384
            "ecdsa-sha2-nistp521" -> HostKey.ECDSA521
            "ssh-ed25519" -> HostKey.ED25519
            "ssh-ed448" -> HostKey.ED448
            else -> HostKey.UNKNOWN
        }

        private fun StoredKey.toHostKey(): HostKey = HostKey(host, keyTypeToInt(type), key.copyOf())

        private fun load() {
            if (!file.exists()) return
            try {
                file.readLines().forEach { line ->
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
                    val parts = trimmed.split(Regex("\\s+"), limit = 3)
                    if (parts.size < 3) return@forEach
                    val bytes = try {
                        Base64.decode(parts[2], Base64.DEFAULT)
                    } catch (_: IllegalArgumentException) {
                        return@forEach
                    }
                    val host = canonicalHost(parts[0])
                    if (entries.any { it.host == host }) return@forEach
                    entries.add(StoredKey(host, parts[1], bytes))
                }
            } catch (_: IOException) {
            }
        }

        private fun save() {
            try {
                file.parentFile?.mkdirs()
                val text = buildString {
                    entries.forEach { entry ->
                        append(entry.host)
                        append(' ')
                        append(entry.type)
                        append(' ')
                        append(Base64.encodeToString(entry.key, Base64.NO_WRAP))
                        append('\n')
                    }
                }
                file.writeText(text)
            } catch (_: IOException) {
            }
        }

        override fun check(host: String, key: ByteArray?): Int {
            if (key == null) return HostKeyRepository.NOT_INCLUDED
            val target = canonicalHost(host)
            return synchronized(this) {
                val existing = entries.firstOrNull { it.host == target }
                when {
                    existing == null -> HostKeyRepository.NOT_INCLUDED
                    existing.key.contentEquals(key) -> HostKeyRepository.OK
                    else -> HostKeyRepository.CHANGED
                }
            }
        }

        override fun add(hostkey: HostKey?, ui: UserInfo?) {
            if (hostkey == null) return
            val target = canonicalHost(hostkey.host)
            val bytes = (hostkey.key as ByteArray).copyOf()
            synchronized(this) {
                if (entries.any { it.host == target }) return
                entries.add(StoredKey(target, hostkey.type, bytes))
                save()
            }
        }

        override fun remove(host: String?, type: String?) {
            val target = host?.let { canonicalHost(it) } ?: return
            synchronized(this) {
                entries.removeAll { it.host == target && (type == null || it.type == type) }
                save()
            }
        }

        override fun remove(host: String?, type: String?, key: ByteArray?) {
            val target = host?.let { canonicalHost(it) } ?: return
            synchronized(this) {
                entries.removeAll { entry ->
                    entry.host == target &&
                        (type == null || entry.type == type) &&
                        (key == null || entry.key.contentEquals(key))
                }
                save()
            }
        }

        override fun getKnownHostsRepositoryID(): String = file.absolutePath

        override fun getHostKey(): Array<HostKey> = synchronized(this) {
            entries.map { it.toHostKey() }.toTypedArray()
        }

        override fun getHostKey(host: String?, type: String?): Array<HostKey> {
            val target = host?.let { canonicalHost(it) }
            return synchronized(this) {
                entries.filter {
                    (target == null || it.host == target) && (type == null || it.type == type)
                }.map { it.toHostKey() }.toTypedArray()
            }
        }
    }
}
