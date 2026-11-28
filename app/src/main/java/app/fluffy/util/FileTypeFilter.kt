package app.fluffy.util

import app.fluffy.R
import app.fluffy.search.SearchHit
import java.util.Locale

enum class FileTypeFilter(val labelRes: Int) {
    ALL(R.string.filter_all),
    FOLDERS(R.string.filter_folders),
    IMAGES(R.string.filter_images),
    VIDEOS(R.string.filter_videos),
    AUDIO(R.string.filter_audio),
    DOCUMENTS(R.string.filter_documents),
    ARCHIVES(R.string.filter_archives),
    APPS(R.string.filter_apps);

    companion object {
        private val images = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "heic", "heif", "dng"
        )
        private val videos = setOf(
            "mp4", "mkv", "webm", "avi", "mov", "3gp", "flv", "ts", "m4v"
        )
        private val audio = setOf(
            "mp3", "wav", "flac", "ogg", "opus", "m4a", "aac", "wma", "amr"
        )
        private val documents = setOf(
            "txt", "log", "md", "markdown", "pdf", "doc", "docx", "xls", "xlsx",
            "ppt", "pptx", "odt", "ods", "odp", "rtf", "csv"
        )
        private val apps = setOf("apk", "aab", "apks", "xapk")

        fun matches(hit: SearchHit, filter: FileTypeFilter): Boolean {
            if (filter == ALL) return true
            if (filter == FOLDERS) return hit.isDir
            if (hit.isDir) return false
            val ext = hit.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return when (filter) {
                IMAGES -> ext in images
                VIDEOS -> ext in videos
                AUDIO -> ext in audio
                DOCUMENTS -> ext in documents
                ARCHIVES -> ArchiveTypes.isArchive(hit.name)
                APPS -> ext in apps
                ALL, FOLDERS -> true
            }
        }
    }
}
