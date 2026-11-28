package app.fluffy.remote

import java.io.InputStream
import java.io.OutputStream

data class RemoteEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long = 0L,
    val modified: Long = 0L
)

interface RemoteFileSystem {
    fun list(dir: String): List<RemoteEntry>
    fun openIn(path: String): InputStream
    fun openOut(path: String): OutputStream
    fun mkdir(path: String): Boolean
    fun delete(path: String): Boolean
    fun rename(from: String, to: String): Boolean
    fun exists(path: String): Boolean
    fun isDirectory(path: String): Boolean
    fun close()
}
