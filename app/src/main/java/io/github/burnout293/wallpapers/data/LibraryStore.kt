package io.github.burnout293.wallpapers.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * The library, its adjustments and the settings, in one JSON file.
 *
 * The wallpaper service and the app run in the same process and share this object:
 * a slider moved in the app is seen at once by the wallpaper in place.
 */
class LibraryStore(context: Context, scope: CoroutineScope) {
    private val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
    private val thumbDir = File(context.filesDir, "thumbs").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val file = AtomicFile(File(context.filesDir, "library.json"))

    private val _library = MutableStateFlow(load())
    val library: StateFlow<Library> = _library.asStateFlow()

    /** Frozen by a double tap or a tile, until the wallpaper changes. */
    val paused = MutableStateFlow(false)

    init {
        scope.launch {
            library.map { all -> all.active?.let { it.id to it.adjustments.palette } }
                .distinctUntilChanged().drop(1).collect { paused.value = false }
        }
        removeOrphans(_library.value)
        scope.launch(Dispatchers.IO) {
            _library.drop(1).collectLatest { latest ->
                // A slider sends dozens of values per second: only write the last one.
                delay(250)
                withContext(NonCancellable) { save(latest) }
            }
        }
    }

    fun mediaFile(wallpaper: Wallpaper) = File(mediaDir, wallpaper.file)

    fun mediaFile(name: String) = File(mediaDir, name)

    fun thumbFile(id: String) = File(thumbDir, "$id.jpg")

    fun freeBytes(): Long = mediaDir.usableSpace

    fun add(wallpaper: Wallpaper) = _library.update { it.copy(wallpapers = listOf(wallpaper) + it.wallpapers) }

    fun adjust(id: String, change: (Adjustments) -> Adjustments) =
        _library.update { all -> all.withWallpaper(id) { it.copy(adjustments = change(it.adjustments)) } }

    fun rename(id: String, title: String) =
        _library.update { all -> all.withWallpaper(id) { it.copy(title = title) } }

    fun activate(id: String) = _library.update { it.copy(activeId = id) }

    fun activateNext() = _library.update { it.withNextActive() }

    fun change(how: (Library) -> Library) = _library.update(how)

    fun createPlaylist(name: String, wallpaperIds: List<String> = emptyList()): String {
        val playlist = Playlist(UUID.randomUUID().toString(), name, wallpaperIds)
        _library.update { it.copy(playlists = it.playlists + playlist) }
        return playlist.id
    }

    fun changeSettings(change: (Settings) -> Settings) =
        _library.update { it.copy(settings = change(it.settings)) }

    fun delete(id: String) {
        val wallpaper = _library.value.find(id)?.takeIf { it.kind != Kind.SCENE } ?: return
        _library.update { it.without(id) }
        // A player may still hold the file open: on Linux, reading simply goes on until it closes it.
        mediaFile(wallpaper).delete()
        thumbFile(id).delete()
    }

    private fun load(): Library {
        val stored = try {
            if (file.baseFile.exists()) json.decodeFromString<Library>(file.readFully().decodeToString()) else Library()
        } catch (e: Exception) {
            Log.w("LibraryStore", "Unreadable library, starting from an empty one", e)
            Library()
        }
        return stored.repaired { File(mediaDir, it).exists() }
    }

    private fun save(library: Library) {
        val stream = file.startWrite()
        try {
            stream.write(json.encodeToString(Library.serializer(), library).encodeToByteArray())
            file.finishWrite(stream)
        } catch (e: java.io.IOException) {
            Log.e("LibraryStore", "Library not saved", e)
            file.failWrite(stream)
        }
    }

    /** Files left by an import that was cut short. */
    private fun removeOrphans(library: Library) {
        val files = library.wallpapers.mapTo(HashSet()) { it.file }
        val thumbs = library.wallpapers.mapTo(HashSet()) { "${it.id}.jpg" }
        mediaDir.listFiles()?.filter { it.name !in files }?.forEach { it.delete() }
        thumbDir.listFiles()?.filter { it.name !in thumbs }?.forEach { it.delete() }
    }
}
