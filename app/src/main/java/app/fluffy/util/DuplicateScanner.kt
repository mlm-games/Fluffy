package app.fluffy.util

import android.net.Uri
import app.fluffy.io.SafIo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.ArrayDeque

object DuplicateScanner {
    data class DuplicateGroup(
        val size: Long,
        val files: List<Uri>,
        val names: List<String>
    )

    data class ScanResult(
        val groups: List<DuplicateGroup>,
        val visited: Int,
        val limited: Boolean
    )

    private val excludedFolders = listOf(".trash", ".recycle", ".fluffy-trash", ".git", "Android")

    suspend fun scan(
        root: Uri,
        io: SafIo,
        maxFiles: Int = 100_000,
        maxEntries: Int = 200_000
    ): ScanResult = withContext(Dispatchers.IO) {
        val bySize = HashMap<Long, MutableList<Pair<Uri, String>>>()
        val pending = ArrayDeque<Uri>()
        pending.add(root)
        var visited = 0
        var fileCount = 0
        var limited = false

        while (pending.isNotEmpty() && !limited) {
            ensureActive()
            val dir = pending.removeLast()
            val children = runCatching { io.listChildRefs(dir) }.getOrDefault(emptyList())
            for (child in children) {
                ensureActive()
                visited++
                if (visited >= maxEntries) {
                    limited = true
                    break
                }
                if (child.isDir) {
                    if (excludedFolders.none { child.name.equals(it, ignoreCase = true) }) {
                        pending.add(child.uri)
                    }
                } else {
                    val size = sizeOf(child.uri, io) ?: continue
                    bySize.getOrPut(size) { mutableListOf() } += child.uri to child.name
                    fileCount++
                    if (fileCount >= maxFiles) {
                        limited = true
                        break
                    }
                }
            }
        }

        val groups = mutableListOf<DuplicateGroup>()
        for ((size, candidates) in bySize) {
            if (candidates.size < 2) continue
            ensureActive()
            val byHash = LinkedHashMap<String, MutableList<Pair<Uri, String>>>()
            for ((uri, name) in candidates) {
                ensureActive()
                val hash = hash(uri, io) ?: continue
                byHash.getOrPut(hash) { mutableListOf() } += uri to name
            }
            byHash.values.filter { it.size > 1 }.forEach { matching ->
                groups += DuplicateGroup(
                    size = size,
                    files = matching.map { it.first },
                    names = matching.map { it.second }
                )
            }
        }

        ScanResult(
            groups = groups.sortedByDescending { it.size * (it.files.size - 1) },
            visited = visited,
            limited = limited
        )
    }

    private fun sizeOf(uri: Uri, io: SafIo): Long? = runCatching {
        when (uri.scheme) {
            "file" -> java.io.File(requireNotNull(uri.path)).length()
            "root", "shizuku" -> null
            else -> io.docFileFromUri(uri)?.length()
        }
    }.getOrNull()

    fun verifyGroup(group: DuplicateGroup, io: SafIo): Boolean {
        if (group.files.size < 2) return false
        val hashes = group.files.map { hash(it, io) ?: return false }
        return hashes.all { it == hashes.first() } &&
            group.files.all { sizeOf(it, io) == group.size }
    }

    private fun hash(uri: Uri, io: SafIo): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        io.openIn(uri).use { input ->
            val buffer = ByteArray(64 * 1024)
            var read = input.read(buffer)
            while (read != -1) {
                if (read > 0) digest.update(buffer, 0, read)
                read = input.read(buffer)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()
}
