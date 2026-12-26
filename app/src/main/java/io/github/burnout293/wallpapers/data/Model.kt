package io.github.burnout293.wallpapers.data

import kotlin.random.Random
import kotlinx.serialization.Serializable

enum class Kind { VIDEO, GIF, IMAGE, SCENE }

enum class Fit { FILL, CONTAIN }

/** Colours of the animated scenes: a night tone, then three lights (0xRRGGBB). */
enum class Palette(val base: Int, val a: Int, val b: Int, val c: Int) {
    BOREALE(0x071521, 0x1FD6A0, 0x3E8BFF, 0x8E4DFF),
    BRAISE(0x170B14, 0xFF7A2F, 0xF0406B, 0x7A3BE0),
    LAGON(0x04161C, 0x26D0CE, 0x2F7BE8, 0xB9F06A),
    CREPUSCULE(0x120F22, 0x6D7BFF, 0xD45BB0, 0xFFB25C);

    /** The light that colours the interface: the first one, but the pink of the dusk rather than its blue. */
    val main get() = if (this == CREPUSCULE) b else a
}

/** Everything a person can tune on one wallpaper. The defaults change nothing. */
@Serializable
data class Adjustments(
    val fit: Fit = Fit.FILL,
    val zoom: Float = 1f,
    /** -1 aligns the left (or bottom) edges of picture and screen, 1 the right (or top) ones. */
    val panX: Float = 0f,
    val panY: Float = 0f,
    val quarterTurns: Int = 0,
    val mirrored: Boolean = false,
    /** -1..1, 0 = untouched. */
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val speed: Float = 1f,
    val volume: Float = 0f,
    val trimStartMs: Long = 0,
    /** The extract starts on a key frame: it can then loop without restarting the decoder. */
    val trimOnKeyFrame: Boolean = true,
    /** 0 = up to the end. */
    val trimEndMs: Long = 0,
    val palette: Palette = Palette.BOREALE,
    val intensity: Float = 0.6f,
)

@Serializable
data class Wallpaper(
    val id: String,
    val kind: Kind,
    val title: String = "",
    /** File name inside the media folder; empty for a scene. */
    val file: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0,
    val hasAudio: Boolean = false,
    val sizeBytes: Long = 0,
    val adjustments: Adjustments = Adjustments(),
    val favorite: Boolean = false,
    /** What the sound tile turns back on. */
    val volumeBefore: Float = 0.5f,
) {
    fun withSoundToggled(): Wallpaper {
        val volume = adjustments.volume
        return if (volume > 0f) copy(volumeBefore = volume, adjustments = adjustments.copy(volume = 0f))
        else copy(adjustments = adjustments.copy(volume = volumeBefore))
    }
}

/** Wallpapers put together by hand, in the order they were picked. */
@Serializable
data class Playlist(val id: String, val name: String, val wallpaperIds: List<String> = emptyList())

enum class LowBatteryAction { FREEZE, SLOW, IGNORE }

enum class DoubleTap { NEXT, PAUSE, NOTHING }

/** The three appearances shared by the Sindry apps. */
enum class LookStyle { GLASS, INK, WALLPAPER }

/** What a tile of the quick settings can do. */
enum class TileAction { NEXT, PREVIOUS, RANDOM, LIST, FAVORITE, MOTION, SOUND, ECO, NONE }

enum class TileIcon { NEXT, PREVIOUS, SHUFFLE, LIST, HEART, PAUSE, SOUND, LEAF, STAR, IMAGE, FILM, MOON, SUN, RAIN, WAVES, MOUNTAIN, ZAP }

/** An empty [name] or no [icon]: those of the action. */
@Serializable
data class TileConfig(val action: TileAction = TileAction.NONE, val name: String = "", val icon: TileIcon? = null)

@Serializable
data class Settings(
    val lowBatteryAction: LowBatteryAction = LowBatteryAction.FREEZE,
    val lowBatteryPercent: Int = 15,
    val maxFps: Int = 30,
    val doubleTap: DoubleTap = DoubleTap.NEXT,
    val look: LookStyle = LookStyle.GLASS,
    /** What the "eco" tile goes back to. */
    val usualFps: Int = 30,
    val tiles: List<TileConfig> = DEFAULT_TILES,
) {
    val eco: Boolean get() = maxFps <= ECO_FPS

    fun withFps(fps: Int): Settings = copy(
        maxFps = fps,
        usualFps = if (fps > ECO_FPS) fps else if (!eco) maxFps else usualFps,
    )

    fun withEcoToggled(): Settings = withFps(if (eco) usualFps else ECO_FPS)

    fun tile(slot: Int): TileConfig = tiles.getOrNull(slot) ?: TileConfig()

    fun withTile(slot: Int, tile: TileConfig): Settings =
        copy(tiles = List(TILE_SLOTS) { if (it == slot) tile else tile(it) })

    companion object {
        const val ECO_FPS = 15
        const val TILE_SLOTS = 4
        val DEFAULT_TILES = listOf(TileAction.NEXT, TileAction.ECO, TileAction.SOUND, TileAction.NONE).map { TileConfig(it) }
    }
}

@Serializable
data class Library(
    /** In display order: imports first, most recent at the top, then the scenes. */
    val wallpapers: List<Wallpaper> = emptyList(),
    val activeId: String? = null,
    val settings: Settings = Settings(),
    val playlists: List<Playlist> = emptyList(),
    /** The list that "next wallpaper" goes through: [ALL], [FAVORITES] or a playlist. */
    val rotation: String = ALL,
) {
    val active: Wallpaper? get() = find(activeId) ?: wallpapers.firstOrNull()

    fun find(id: String?): Wallpaper? = wallpapers.firstOrNull { it.id == id }

    fun withWallpaper(id: String, change: (Wallpaper) -> Wallpaper): Library =
        copy(wallpapers = wallpapers.map { if (it.id == id) change(it) else it })

    fun playlist(id: String?): Playlist? = playlists.firstOrNull { it.id == id }

    fun members(listId: String): List<Wallpaper> = when (listId) {
        ALL -> wallpapers
        FAVORITES -> wallpapers.filter { it.favorite }
        else -> playlist(listId)?.wallpaperIds.orEmpty().mapNotNull(::find)
    }

    /** False when the list holds nothing but the wallpaper already there. */
    val canMoveOn: Boolean get() = members(rotation).any { it.id != active?.id }

    fun withNextActive(): Library = stepped(1)

    fun withPreviousActive(): Library = stepped(-1)

    private fun stepped(by: Int): Library {
        if (!canMoveOn) return this
        val list = members(rotation)
        val index = list.indexOfFirst { it.id == active?.id }
        // From outside the list, enter by the end that comes first.
        val target = if (index < 0) (if (by > 0) 0 else list.lastIndex) else (index + by).mod(list.size)
        return copy(activeId = list[target].id)
    }

    fun withRandomActive(random: Random = Random): Library {
        val others = members(rotation).filter { it.id != active?.id }
        return if (others.isEmpty()) this else copy(activeId = others.random(random).id)
    }

    /** Lists worth going through, in display order. */
    val filledLists: List<String> get() = (listOf(ALL, FAVORITES) + playlists.map { it.id }).filter { members(it).isNotEmpty() }

    /** Goes through the next list, showing one of its wallpapers at once. */
    fun withNextList(): Library {
        val lists = filledLists
        if (lists.isEmpty()) return this
        val list = lists[(lists.indexOf(rotation) + 1) % lists.size]
        val shown = active?.id
        return copy(rotation = list, activeId = if (members(list).any { it.id == shown }) activeId else members(list).first().id)
    }

    fun withMembership(listId: String, wallpaperId: String, member: Boolean): Library = when (listId) {
        ALL -> this
        FAVORITES -> withWallpaper(wallpaperId) { it.copy(favorite = member) }
        else -> withPlaylist(listId) {
            it.copy(wallpaperIds = it.wallpaperIds - wallpaperId + if (member) listOf(wallpaperId) else emptyList())
        }
    }

    fun withPlaylist(id: String, change: (Playlist) -> Playlist): Library =
        copy(playlists = playlists.map { if (it.id == id) change(it) else it })

    fun withoutPlaylist(id: String): Library =
        copy(playlists = playlists.filterNot { it.id == id }, rotation = if (rotation == id) ALL else rotation)

    fun without(id: String): Library {
        val next = if (activeId == id) copy(rotation = ALL).withNextActive().activeId.takeIf { it != id } else activeId
        return copy(
            wallpapers = wallpapers.filterNot { it.id == id },
            activeId = next,
            playlists = playlists.map { it.copy(wallpaperIds = it.wallpaperIds - id) },
        )
    }

    /** Adds the built-in scenes that are missing, and drops imports whose file is gone. */
    fun repaired(fileExists: (String) -> Boolean): Library {
        val kept = wallpapers.filter {
            if (it.kind == Kind.SCENE) it.id in SCENES else fileExists(it.file)
        }
        val missing = SCENES.keys.filter { id -> kept.none { it.id == id } }
            .map { Wallpaper(id = it, kind = Kind.SCENE, adjustments = SCENES.getValue(it)) }
        val all = kept + missing
        val ids = all.mapTo(HashSet()) { it.id }
        return copy(
            wallpapers = all,
            playlists = playlists.map { list -> list.copy(wallpaperIds = list.wallpaperIds.filter { it in ids }) },
            rotation = rotation.takeIf { it == FAVORITES || playlist(it) != null } ?: ALL,
        )
    }

    companion object {
        const val AURORA = "scene-aurora"
        const val RAIN = "scene-rain"
        const val ALL = "all"
        const val FAVORITES = "favorites"

        private val SCENES = mapOf(
            RAIN to Adjustments(palette = Palette.CREPUSCULE, intensity = 0.55f),
            AURORA to Adjustments(palette = Palette.BOREALE, intensity = 0.6f),
        )
    }
}
