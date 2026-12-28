package io.github.burnout293.wallpapers.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The settings, favorites and lists in one text. The wallpapers themselves stay on the phone: only their numbers are written. */
@Serializable
data class Backup(
    val format: String = "",
    val version: Int = 0,
    val settings: Settings? = null,
    /** What to do of new versions, and whether mobile data may be used: kept apart from [settings] by the app. */
    val updates: String = "",
    val mobile: Boolean = false,
    val favorites: List<String> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val rotation: String = Library.ALL,
) {
    fun write(): String = json.encodeToString(serializer(), this)

    /** How many wallpapers it speaks of that are not in [library]. */
    fun missing(library: Library): Int = (favorites + playlists.flatMap { it.wallpaperIds }).toSet().count { library.find(it) == null }

    /** [library] with these settings. The wallpaper in place stays, and what is not on this phone is left out. */
    fun over(library: Library): Library {
        val here = library.wallpapers.mapTo(HashSet()) { it.id }
        val lists = playlists.filter { it.id.isNotBlank() && it.name.isNotBlank() && it.id != Library.ALL && it.id != Library.FAVORITES }.distinctBy { it.id }
            .map { list -> list.copy(wallpaperIds = list.wallpaperIds.filter { it in here }.distinct()) }
        return library.copy(
            // Without one chosen, the first of the list is shown: it must not change either.
            activeId = library.active?.id,
            wallpapers = library.wallpapers.map { it.copy(favorite = it.id in favorites) },
            settings = settings?.sound() ?: library.settings,
            playlists = lists,
            rotation = rotation.takeIf { it == Library.FAVORITES || lists.any { list -> list.id == it } } ?: Library.ALL,
        )
    }

    companion object {
        private const val FORMAT = "sindry-wallpapers"
        private const val VERSION = 1
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

        fun of(library: Library, updates: String, mobile: Boolean) = Backup(
            FORMAT, VERSION, library.settings, updates, mobile,
            library.members(Library.FAVORITES).map { it.id }, library.playlists, library.rotation,
        )

        /** Null when [text] is not a backup of this app, or comes from a version that writes them another way. */
        fun read(text: String): Backup? = try {
            json.decodeFromString(serializer(), text).takeIf { it.format == FORMAT && it.version == VERSION && it.settings != null }
        } catch (_: IllegalArgumentException) {
            null
        }

        private const val NAME_LENGTH = 24

        /** Only values that the settings can show. */
        private fun Settings.sound() = copy(
            lowBatteryPercent = (lowBatteryPercent.coerceIn(5, 50) + 2) / 5 * 5,
            maxFps = maxFps.takeIf { it in listOf(Settings.ECO_FPS, 30, 60) } ?: 30,
            usualFps = usualFps.takeIf { it == 60 } ?: 30,
            tiles = List(Settings.TILE_SLOTS) { slot -> tile(slot).let { it.copy(name = it.name.take(NAME_LENGTH)) } },
        )
    }
}
