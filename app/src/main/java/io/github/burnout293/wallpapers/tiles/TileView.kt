package io.github.burnout293.wallpapers.tiles

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.TileAction
import io.github.burnout293.wallpapers.data.TileConfig
import io.github.burnout293.wallpapers.data.TileIcon
import io.github.burnout293.wallpapers.engine.Battery
import io.github.burnout293.wallpapers.engine.paceFor
import io.github.burnout293.wallpapers.ui.listName
import io.github.burnout293.wallpapers.ui.titleOf
import kotlin.math.roundToInt

/** Places of the app a tile or a notification can lead to. */
enum class Route { SET_WALLPAPER, LISTS, SOUND, BATTERY, UPDATES, TILES }

/** Everything the tiles depend on. */
data class Situation(
    val library: Library,
    val paused: Boolean = false,
    val battery: Battery = Battery(),
    val inPlace: Boolean = true,
    val locked: Boolean = false,
)

enum class Status { ON, OFF, UNAVAILABLE }

/** [opens]: a press cannot act yet, and leads to what is missing instead. */
data class TileView(val status: Status, val note: ((Resources) -> String)? = null, val opens: Route? = null)

private fun said(@StringRes id: Int, vararg values: Any): (Resources) -> String = { it.getString(id, *values) }

fun viewOf(action: TileAction, now: Situation): TileView {
    val active = now.library.active
    if (!now.inPlace || active == null) return TileView(Status.OFF, said(R.string.tile_not_in_place), Route.SET_WALLPAPER)
    return when (action) {
        TileAction.NEXT, TileAction.PREVIOUS, TileAction.RANDOM -> TileView(
            Status.OFF,
            // Names are personal: not on a locked phone.
            if (now.locked) null else { resources -> titleOf(resources, active) },
            if (now.library.canMoveOn) null else Route.LISTS,
        )
        TileAction.LIST -> TileView(
            Status.OFF,
            if (now.locked) null else { resources -> listName(resources, now.library, now.library.rotation) },
            if (now.library.filledLists.any { it != now.library.rotation }) null else Route.LISTS,
        )
        TileAction.FAVORITE -> TileView(if (active.favorite) Status.ON else Status.OFF, said(if (active.favorite) R.string.yes else R.string.no))
        TileAction.MOTION -> when {
            active.kind == Kind.IMAGE -> TileView(Status.UNAVAILABLE, said(R.string.tile_still))
            !paceFor(now.library.settings, now.battery).moving -> TileView(Status.OFF, said(R.string.tile_battery), Route.BATTERY)
            now.paused -> TileView(Status.OFF, said(R.string.tile_frozen))
            else -> TileView(Status.ON, said(R.string.tile_moving))
        }
        TileAction.SOUND -> {
            val volume = active.adjustments.volume
            when {
                !active.hasAudio -> TileView(Status.UNAVAILABLE, said(R.string.tile_no_sound))
                volume > 0f -> TileView(Status.ON, said(R.string.percent, (volume * 100).roundToInt()))
                else -> TileView(Status.OFF, said(R.string.volume_off))
            }
        }
        TileAction.ECO -> TileView(
            if (now.library.settings.eco) Status.ON else Status.OFF, said(R.string.tile_fps, now.library.settings.maxFps),
        )
        TileAction.NONE -> TileView(Status.UNAVAILABLE)
    }
}

/** Where a long press on the tile leads. */
val TileAction.home: Route
    get() = when (this) {
        TileAction.SOUND -> Route.SOUND
        TileAction.MOTION, TileAction.ECO -> Route.BATTERY
        TileAction.NONE -> Route.TILES
        else -> Route.LISTS
    }

@get:StringRes
val TileAction.label: Int
    get() = when (this) {
        TileAction.NEXT -> R.string.tile_next
        TileAction.PREVIOUS -> R.string.tile_previous
        TileAction.RANDOM -> R.string.tile_random
        TileAction.LIST -> R.string.tile_list
        TileAction.FAVORITE -> R.string.tile_favorite
        TileAction.MOTION -> R.string.tile_motion
        TileAction.SOUND -> R.string.tile_sound
        TileAction.ECO -> R.string.tile_eco
        TileAction.NONE -> R.string.tile_none
    }

@get:StringRes
val TileAction.explanation: Int
    get() = when (this) {
        TileAction.NEXT -> R.string.tile_next_hint
        TileAction.PREVIOUS -> R.string.tile_previous_hint
        TileAction.RANDOM -> R.string.tile_random_hint
        TileAction.LIST -> R.string.tile_list_hint
        TileAction.FAVORITE -> R.string.tile_favorite_hint
        TileAction.MOTION -> R.string.tile_motion_hint
        TileAction.SOUND -> R.string.tile_sound_hint
        TileAction.ECO -> R.string.tile_eco_hint
        TileAction.NONE -> R.string.tile_none_hint
    }

private val TileAction.icon: TileIcon?
    get() = when (this) {
        TileAction.NEXT -> TileIcon.NEXT
        TileAction.PREVIOUS -> TileIcon.PREVIOUS
        TileAction.RANDOM -> TileIcon.SHUFFLE
        TileAction.LIST -> TileIcon.LIST
        TileAction.FAVORITE -> TileIcon.HEART
        TileAction.MOTION -> TileIcon.PAUSE
        TileAction.SOUND -> TileIcon.SOUND
        TileAction.ECO -> TileIcon.LEAF
        TileAction.NONE -> null
    }

val TileConfig.shownIcon: TileIcon? get() = icon ?: action.icon

@get:DrawableRes
val TileConfig.drawable: Int get() = shownIcon?.drawable ?: R.drawable.ic_off

fun TileConfig.shownName(resources: Resources): String = name.ifBlank { resources.getString(action.label) }

@get:DrawableRes
val TileIcon.drawable: Int
    get() = when (this) {
        TileIcon.NEXT -> R.drawable.ic_next
        TileIcon.PREVIOUS -> R.drawable.ic_previous
        TileIcon.SHUFFLE -> R.drawable.ic_shuffle
        TileIcon.LIST -> R.drawable.ic_list
        TileIcon.HEART -> R.drawable.ic_heart
        TileIcon.PAUSE -> R.drawable.ic_pause
        TileIcon.SOUND -> R.drawable.ic_sound
        TileIcon.LEAF -> R.drawable.ic_leaf
        TileIcon.STAR -> R.drawable.ic_star
        TileIcon.IMAGE -> R.drawable.ic_image
        TileIcon.FILM -> R.drawable.ic_film
        TileIcon.MOON -> R.drawable.ic_moon
        TileIcon.SUN -> R.drawable.ic_sun
        TileIcon.RAIN -> R.drawable.ic_rain
        TileIcon.WAVES -> R.drawable.ic_waves
        TileIcon.MOUNTAIN -> R.drawable.ic_mountain
        TileIcon.ZAP -> R.drawable.ic_zap
    }
