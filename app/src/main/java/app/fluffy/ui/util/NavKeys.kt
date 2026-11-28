package app.fluffy.ui.util

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface ScreenKey : NavKey {
    @Serializable data object Files : ScreenKey
    @Serializable data class Archive(val uri: String, val id: String = java.util.UUID.randomUUID().toString()) : ScreenKey
    @Serializable data class Search(val scope: String) : ScreenKey
    @Serializable data class Duplicates(val scope: String) : ScreenKey
    @Serializable data object Connections : ScreenKey
    @Serializable data object Trash : ScreenKey
    @Serializable data object Tasks : ScreenKey
    @Serializable data object Settings : ScreenKey
}