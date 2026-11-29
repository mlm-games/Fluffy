package app.fluffy.remote

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2Dialect
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File as SmbFile
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.EnumSet

class SmbFileSystem(private val connection: RemoteConnection) : RemoteFileSystem {
    private val client: SMBClient
    private val smbConnection: Connection
    private val session: Session
    private val share: DiskShare

    init {
        val shareName = connection.share.trim().trim('/', '\\')
        if (shareName.isBlank()) {
            throw RuntimeException("SMB share name is required for connection '${connection.name}'")
        }
        val config = SmbConfig.builder().withDialects(
            SMB2Dialect.SMB_2_1, SMB2Dialect.SMB_3_0, SMB2Dialect.SMB_3_0_2, SMB2Dialect.SMB_3_1_1
        ).build()
        val smbClient = SMBClient(config)
        val conn = try {
            smbClient.connect(connection.host, connection.port)
        } catch (e: IOException) {
            runCatching { smbClient.close() }
            throw RuntimeException("Unable to connect to SMB host '${connection.host}': ${e.message}", e)
        }
        val auth = AuthenticationContext(
            connection.username,
            connection.password.toCharArray(),
            if (connection.domain.isBlank()) "" else connection.domain.trim()
        )
        val sess = try {
            conn.authenticate(auth)
        } catch (t: Throwable) {
            runCatching { conn.close() }
            runCatching { smbClient.close() }
            throw RuntimeException("SMB authentication failed for '${connection.username}': ${t.message}", t)
        }
        val diskShare = try {
            sess.connectShare(shareName) as? DiskShare
                ?: throw RuntimeException("SMB share '$shareName' is not a disk share")
        } catch (t: Throwable) {
            runCatching { sess.close() }
            runCatching { conn.close() }
            runCatching { smbClient.close() }
            throw t
        }
        client = smbClient
        smbConnection = conn
        session = sess
        share = diskShare
    }

    override fun list(dir: String): List<RemoteEntry> {
        val path = normalize(dir)
        return share.list(path).mapNotNull { entry ->
            val name = entry.getFileName()
            if (name == "." || name == ".." || name.contains("$")) return@mapNotNull null
            val isDir = EnumWithValue.EnumUtils.isSet(
                entry.getFileAttributes(),
                FileAttributes.FILE_ATTRIBUTE_DIRECTORY
            )
            val size = if (isDir) 0L else entry.getEndOfFile()
            val modified = runCatching { entry.getLastWriteTime().toEpochMillis() }.getOrDefault(0L)
            RemoteEntry(name, joinPath(path, name), isDir, size, modified)
        }.sortedWith(compareBy<RemoteEntry> { !it.isDir }.thenBy { it.name.lowercase() })
    }

    override fun openIn(path: String): InputStream {
        val file = openEntry(normalize(path), false, SMB2CreateDisposition.FILE_OPEN)
        return object : FilterInputStream(file.getInputStream()) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    file.close()
                }
            }
        }
    }

    override fun openOut(path: String): OutputStream {
        val file = openEntry(normalize(path), true, SMB2CreateDisposition.FILE_OVERWRITE_IF)
        return object : FilterOutputStream(file.getOutputStream()) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    file.close()
                }
            }
        }
    }

    override fun mkdir(path: String): Boolean = try {
        share.mkdir(normalize(path))
        true
    } catch (e: SMBApiException) {
        false
    }

    override fun delete(path: String): Boolean = try {
        val target = normalize(path)
        if (isDirectory(target)) {
            share.list(target).forEach { entry ->
                val name = entry.getFileName()
                if (name != "." && name != "..") {
                    runCatching { delete(joinPath(target, name)) }
                }
            }
            share.rmdir(target, false)
        } else {
            share.rm(target)
        }
        true
    } catch (e: SMBApiException) {
        false
    }

    override fun rename(from: String, to: String): Boolean = try {
        val source = normalize(from)
        val target = normalize(to).trimStart('/').replace('/', '\\')
        val options = if (isDirectory(source)) {
            SMB2CreateOptions.FILE_DIRECTORY_FILE
        } else {
            SMB2CreateOptions.FILE_NON_DIRECTORY_FILE
        }
        val entry = share.open(
            source,
            EnumSet.of(AccessMask.FILE_WRITE_ATTRIBUTES, AccessMask.DELETE),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            EnumSet.of(options)
        )
        try {
            entry.rename(target, false)
        } finally {
            entry.close()
        }
        true
    } catch (e: SMBApiException) {
        false
    }

    override fun exists(path: String): Boolean {
        val target = normalize(path)
        return runCatching { share.fileExists(target) }.getOrDefault(false) ||
            runCatching { share.folderExists(target) }.getOrDefault(false)
    }

    override fun isDirectory(path: String): Boolean {
        val target = normalize(path)
        runCatching {
            share.getFileInformation(target).getStandardInformation().isDirectory()
        }.getOrNull()?.let { return it }
        return runCatching { share.folderExists(target) }.getOrDefault(false)
    }

    override fun close() {
        runCatching { share.close() }
        runCatching { session.close() }
        runCatching { smbConnection.close() }
        runCatching { client.close() }
    }

    private fun openEntry(
        path: String,
        write: Boolean,
        disposition: SMB2CreateDisposition
    ): SmbFile {
        val access = if (write) {
            EnumSet.of(
                AccessMask.FILE_WRITE_DATA,
                AccessMask.FILE_APPEND_DATA,
                AccessMask.FILE_WRITE_ATTRIBUTES
            )
        } else {
            EnumSet.of(AccessMask.FILE_READ_DATA, AccessMask.FILE_READ_ATTRIBUTES)
        }
        return share.openFile(
            path,
            access,
            null,
            SMB2ShareAccess.ALL,
            disposition,
            EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
        )
    }

    private fun normalize(path: String): String {
        val replaced = path.trim().replace('\\', '/')
        val rooted = if (replaced.startsWith("/")) replaced else "/$replaced"
        val collapsed = rooted.replace(Regex("/+"), "/")
        return if (collapsed.length > 1 && collapsed.endsWith("/")) collapsed.dropLast(1) else collapsed
    }

    private fun joinPath(base: String, name: String): String {
        val parent = normalize(base)
        val child = name.replace('\\', '/').trim('/')
        return if (parent == "/") "/$child" else "$parent/$child"
    }
}
