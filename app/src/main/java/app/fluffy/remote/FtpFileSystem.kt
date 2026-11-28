package app.fluffy.remote

import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import java.io.File
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class FtpFileSystem(
    private val connection: RemoteConnection,
    private val cacheDir: File
) : RemoteFileSystem {

    private val lock = Any()
    private val client = FTPClient()

    init {
        val port = if (connection.port > 0) connection.port else FTP.DEFAULT_PORT
        try {
            client.connect(connection.host, port)
            if (!FTPReply.isPositiveCompletion(client.replyCode)) {
                throw RuntimeException("FTP connection to ${connection.host}:$port failed: ${client.replyString}")
            }
            if (!client.login(connection.username, connection.password)) {
                throw RuntimeException("FTP login for ${connection.username}@${connection.host} failed: ${client.replyString}")
            }
            if (!client.setFileType(FTP.BINARY_FILE_TYPE)) {
                throw RuntimeException("FTP binary mode failed: ${client.replyString}")
            }
            client.enterLocalPassiveMode()
            client.setControlKeepAliveTimeout(60)
        } catch (e: RuntimeException) {
            disconnectQuietly()
            throw e
        } catch (e: IOException) {
            disconnectQuietly()
            throw RuntimeException("FTP connection to ${connection.host}:$port failed: ${e.message}", e)
        }
    }

    override fun list(dir: String): List<RemoteEntry> {
        return synchronized(lock) {
            val target = if (dir.isBlank()) "/" else dir
            val files = try {
                client.listFiles(target)
            } catch (e: IOException) {
                null
            } ?: return@synchronized emptyList()
            files.mapNotNull { file ->
                val name = fileNameOf(file)
                if (name.isEmpty() || name == "." || name == "..") return@mapNotNull null
                RemoteEntry(
                    name = name,
                    path = joinPath(target, name),
                    isDir = file.isDirectory,
                    size = file.size.toLong(),
                    modified = file.timestamp?.timeInMillis ?: 0L
                )
            }.sortedWith(compareByDescending<RemoteEntry> { it.isDir }.thenBy { it.name.lowercase() })
        }
    }

    override fun openIn(path: String): InputStream {
        return synchronized(lock) {
            val stream = client.retrieveFileStream(path)
                ?: throw RuntimeException("Cannot open FTP file for reading: $path (${client.replyString})")
            PendingCommandInputStream(stream, lock)
        }
    }

    override fun openOut(path: String): OutputStream {
        return synchronized(lock) {
            val stream = client.storeFileStream(path)
                ?: throw RuntimeException("Cannot open FTP file for writing: $path (${client.replyString})")
            PendingCommandOutputStream(stream, lock)
        }
    }

    override fun mkdir(path: String): Boolean {
        if (path.isBlank()) return false
        return synchronized(lock) {
            try {
                client.makeDirectory(path) || isDirectory(path)
            } catch (e: IOException) {
                false
            }
        }
    }

    override fun delete(path: String): Boolean {
        val target = path.trim().replace('\\', '/').trimEnd('/')
        if (target.isEmpty() || target == "/") return false
        return synchronized(lock) {
            try {
                if (isDirectory(target)) {
                    val children = client.listFiles(target) ?: return@synchronized false
                    for (child in children) {
                        val name = fileNameOf(child)
                        if (name.isEmpty() || name == "." || name == "..") continue
                        val childPath = joinPath(target, name)
                        val deleted = if (child.isDirectory) delete(childPath) else client.deleteFile(childPath)
                        if (!deleted) return@synchronized false
                    }
                    client.removeDirectory(target)
                } else {
                    client.deleteFile(target)
                }
            } catch (e: IOException) {
                false
            }
        }
    }

    override fun rename(from: String, to: String): Boolean {
        return synchronized(lock) {
            try {
                client.rename(from, to)
            } catch (e: IOException) {
                false
            }
        }
    }

    override fun exists(path: String): Boolean {
        return synchronized(lock) {
            val normalized = path.trim().replace('\\', '/').trimEnd('/').ifEmpty { "/" }
            if (normalized == "/") return@synchronized true
            val name = normalized.substringAfterLast('/')
            if (name.isEmpty()) return@synchronized true
            val parent = normalized.substringBeforeLast('/', "").ifEmpty { "." }
            val files = try {
                client.listFiles(parent)
            } catch (e: IOException) {
                null
            }
            if (!files.isNullOrEmpty()) {
                return@synchronized files.any { fileNameOf(it) == name }
            }
            try {
                client.getModificationTime(normalized)
                FTPReply.isPositiveCompletion(client.replyCode)
            } catch (e: IOException) {
                false
            }
        }
    }

    override fun isDirectory(path: String): Boolean {
        return synchronized(lock) {
            val normalized = path.trim().replace('\\', '/').trimEnd('/').ifEmpty { "/" }
            if (normalized == "/") return@synchronized true
            val name = normalized.substringAfterLast('/')
            val files = try {
                client.listFiles(normalized)
            } catch (e: IOException) {
                null
            }
            if (!files.isNullOrEmpty()) {
                if (files.size == 1) {
                    val onlyName = fileNameOf(files[0])
                    if (onlyName == name || onlyName == ".") return@synchronized files[0].isDirectory
                }
                return@synchronized true
            }
            val parent = normalized.substringBeforeLast('/', "").ifEmpty { "." }
            val parentFiles = try {
                client.listFiles(parent)
            } catch (e: IOException) {
                null
            } ?: return@synchronized false
            parentFiles.any { file ->
                val candidate = fileNameOf(file)
                candidate == name && file.isDirectory
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            disconnectQuietly()
        }
    }

    private fun disconnectQuietly() {
        synchronized(lock) {
            try {
                if (client.isConnected) {
                    try {
                        client.logout()
                    } catch (e: IOException) {
                        Unit
                    }
                    client.disconnect()
                }
            } catch (e: Exception) {
                Unit
            }
        }
    }

    private fun fileNameOf(file: FTPFile): String {
        val name: String = file.name ?: return ""
        return name.substringAfterLast('/')
    }

    private fun joinPath(base: String, name: String): String {
        val normalizedBase = base.trim().replace('\\', '/').trimEnd('/')
        val normalizedName = name.trim().replace('\\', '/').trim('/')
        return when {
            normalizedName.isEmpty() -> normalizedBase.ifEmpty { "/" }
            normalizedBase.isEmpty() -> "/$normalizedName"
            else -> "$normalizedBase/$normalizedName"
        }
    }

    private inner class PendingCommandInputStream(source: InputStream, private val lock: Any) : FilterInputStream(source) {
        private var closed = false

        override fun close() {
            synchronized(lock) {
                if (closed) return@synchronized
                closed = true
                try {
                    val buffer = ByteArray(8192)
                    while (`in`.read(buffer) != -1) {
                        Unit
                    }
                } catch (e: IOException) {
                    Unit
                } finally {
                    try {
                        super.close()
                    } catch (e: IOException) {
                        Unit
                    }
                    if (!client.completePendingCommand()) {
                        throw IOException("FTP download did not complete: ${client.replyString}")
                    }
                }
            }
        }
    }

    private inner class PendingCommandOutputStream(sink: OutputStream, private val lock: Any) : FilterOutputStream(sink) {
        private var closed = false

        override fun close() {
            synchronized(lock) {
                if (closed) return@synchronized
                closed = true
                try {
                    flush()
                    super.close()
                } finally {
                    if (!client.completePendingCommand()) {
                        throw IOException("FTP upload did not complete: ${client.replyString}")
                    }
                }
            }
        }
    }
}
