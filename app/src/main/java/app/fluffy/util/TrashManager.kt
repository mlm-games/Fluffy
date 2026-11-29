package app.fluffy.util

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class TrashManager(private val storageRoots: () -> List<File>) {

    data class Entry(
        val id: String,
        val name: String,
        val origin: String,
        val trashedAt: Long,
        val root: File,
        val payload: File
    )

    fun trash(files: List<File>): Int {
        var moved = 0
        for (file in files) {
            val root = rootFor(file) ?: continue
            val canonical = runCatching { file.canonicalFile }.getOrNull() ?: continue
            if (canonical.name.isEmpty() || canonical == root) continue
            if (canonical.path.split(File.separator).contains(TRASH_DIR)) continue
            val origin = canonical.relativeTo(root).path
            if (origin.startsWith("..")) continue
            val id = java.util.UUID.randomUUID().toString()
            val container = File(File(root, TRASH_DIR), id)
            if (!container.mkdirs()) continue
            val payload = File(container, canonical.name)
            if (move(canonical, payload)) {
                if (runCatching {
                        File(container, META_NAME).writeText(
                            "$origin\n${System.currentTimeMillis()}\n${canonical.name}\n"
                        )
                    }.isSuccess) {
                    moved++
                } else {
                    if (!move(payload, canonical)) {
                        runCatching {
                            File(container, META_NAME).writeText(
                                "$origin\n${System.currentTimeMillis()}\n${canonical.name}\n"
                            )
                        }
                    } else {
                        runCatching { container.deleteRecursively() }
                    }
                }
            } else {
                runCatching { container.deleteRecursively() }
            }
        }
        return moved
    }

    fun list(): List<Entry> = buildList<Entry> {
        storageRoots().forEach { root ->
            val trash = File(root, TRASH_DIR)
            val containers: Array<File> = runCatching {
                trash.listFiles()?.filter { it.isDirectory }?.toTypedArray() ?: emptyArray()
            }.getOrDefault(emptyArray())
            containers.forEach { container ->
                val meta: List<String>? = runCatching { File(container, META_NAME).readLines() }.getOrNull()
                if (meta.isNullOrEmpty()) return@forEach
                val origin = meta[0]
                val time = meta.getOrNull(1)?.toLongOrNull() ?: 0L
                val expectedName = origin.substringAfterLast('/')
                val storedName = meta.getOrNull(2)?.takeIf { it.isNotBlank() } ?: expectedName
                if (storedName != expectedName || storedName.contains('/')) return@forEach
                val payload = File(container, storedName)
                if (!payload.exists()) return@forEach
                add(
                    Entry(
                        id = container.name,
                        name = payload.name,
                        origin = origin,
                        trashedAt = time,
                        root = root,
                        payload = payload
                    )
                )
            }
        }
    }.sortedByDescending { it.trashedAt }

    fun restore(entry: Entry): Boolean {
        val destination = File(entry.root, entry.origin)
        val rootPath = runCatching { entry.root.canonicalPath }.getOrNull() ?: return false
        val destinationPath = runCatching { destination.canonicalPath }.getOrNull() ?: return false
        if (destinationPath != rootPath && !destinationPath.startsWith(rootPath + File.separator)) return false
        if (destination.exists()) return false
        if (destination.parentFile?.let { it.exists() || it.mkdirs() } == false) return false
        if (!move(entry.payload, destination)) return false
        return runCatching { File(File(entry.root, TRASH_DIR), entry.id).deleteRecursively() }
            .getOrDefault(false)
    }

    fun delete(entry: Entry): Boolean =
        runCatching { File(File(entry.root, TRASH_DIR), entry.id).deleteRecursively() }
            .getOrDefault(false)

    fun empty(): Boolean {
        var ok = true
        storageRoots().forEach { root ->
            val trash = File(root, TRASH_DIR)
            if (trash.exists() && !runCatching { trash.deleteRecursively() }.getOrDefault(false)) ok = false
        }
        return ok
    }

    private fun rootFor(file: File): File? {
        val path = runCatching { file.canonicalPath }.getOrNull() ?: return null
        return storageRoots()
            .filter { root ->
                val rootPath = runCatching { root.canonicalPath }.getOrNull() ?: return@filter false
                path == rootPath || path.startsWith(rootPath + File.separator)
            }
            .maxByOrNull { it.canonicalPath.length }
    }

    private fun move(source: File, destination: File): Boolean {
        if (source.renameTo(destination)) return true
        val copied = if (source.isDirectory) copyDir(source, destination) else
            runCatching {
                FileInputStream(source).use { input ->
                    FileOutputStream(destination).use { output -> input.copyTo(output) }
                }
                true
            }.getOrDefault(false)
        if (copied) source.deleteRecursively()
        return copied
    }

    private fun copyDir(source: File, destination: File): Boolean {
        if (!destination.mkdirs()) return false
        source.listFiles()?.forEach { child ->
            if (child.isSymlink()) return@forEach
            val target = File(destination, child.name)
            val ok = if (child.isDirectory) copyDir(child, target) else
                runCatching {
                    FileInputStream(child).use { input ->
                        FileOutputStream(target).use { output -> input.copyTo(output) }
                    }
                    true
                }.getOrDefault(false)
            if (!ok) return false
        }
        return true
    }

    private companion object {
        const val TRASH_DIR = ".fluffy-trash"
        const val META_NAME = ".origin"
    }
}
