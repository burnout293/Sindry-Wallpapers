package io.github.burnout293.wallpapers.data

import kotlinx.serialization.Serializable

enum class Kind { VIDEO, GIF, IMAGE, SCENE }

enum class Fit { FILL, CONTAIN }

/** Colours of the animated scenes: a night tone, then three lights (0xRRGGBB). */
enum class Palette(val base: Int, val a: Int, val b: Int, val c: Int) {
    BOREALE(0x071521, 0x1FD6A0, 0x3E8BFF, 0x8E4DFF),
    BRAISE(0x170B14, 0xFF7A2F, 0xF0406B, 0x7A3BE0),
    LAGON(0x04161C, 0x26D0CE, 0x2F7BE8, 0xB9F06A),
    CREPUSCULE(0x120F22, 0x6D7BFF, 0xD45BB0, 0xFFB25C),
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
)

enum class LowBatteryAction { FREEZE, SLOW, IGNORE }

enum class DoubleTap { NEXT, PAUSE, NOTHING }

/** The three appearances shared by the Sindry apps. */
enum class LookStyle { GLASS, INK, WALLPAPER }

@Serializable
data class Settings(
    val lowBatteryAction: LowBatteryAction = LowBatteryAction.FREEZE,
    val lowBatteryPercent: Int = 15,
    val maxFps: Int = 30,
    val doubleTap: DoubleTap = DoubleTap.NEXT,
    val look: LookStyle = LookStyle.GLASS,
)

@Serializable
data class Library(
    /** In display order: imports first, most recent at the top, then the scenes. */
    val wallpapers: List<Wallpaper> = emptyList(),
    val activeId: String? = null,
    val settings: Settings = Settings(),
) {
    val active: Wallpaper? get() = find(activeId) ?: wallpapers.firstOrNull()

    fun find(id: String?): Wallpaper? = wallpapers.firstOrNull { it.id == id }

    fun withWallpaper(id: String, change: (Wallpaper) -> Wallpaper): Library =
        copy(wallpapers = wallpapers.map { if (it.id == id) change(it) else it })

    fun withNextActive(): Library {
        if (wallpapers.size < 2) return this
        val index = wallpapers.indexOfFirst { it.id == active?.id }
        return copy(activeId = wallpapers[(index + 1) % wallpapers.size].id)
    }

    fun without(id: String): Library {
        val next = if (activeId == id) withNextActive().activeId.takeIf { it != id } else activeId
        return copy(wallpapers = wallpapers.filterNot { it.id == id }, activeId = next)
    }

    /** Adds the built-in scenes that are missing, and drops imports whose file is gone. */
    fun repaired(fileExists: (String) -> Boolean): Library {
        val kept = wallpapers.filter {
            if (it.kind == Kind.SCENE) it.id in SCENES else fileExists(it.file)
        }
        val missing = SCENES.keys.filter { id -> kept.none { it.id == id } }
            .map { Wallpaper(id = it, kind = Kind.SCENE, adjustments = SCENES.getValue(it)) }
        return copy(wallpapers = kept + missing)
    }

    companion object {
        const val AURORA = "scene-aurora"
        const val RAIN = "scene-rain"

        private val SCENES = mapOf(
            RAIN to Adjustments(palette = Palette.CREPUSCULE, intensity = 0.55f),
            AURORA to Adjustments(palette = Palette.BOREALE, intensity = 0.6f),
        )
    }
}
