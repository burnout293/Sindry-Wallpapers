package io.github.burnout293.wallpapers.tiles

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.burnout293.wallpapers.MainActivity
import io.github.burnout293.wallpapers.WallpapersApp
import io.github.burnout293.wallpapers.data.TileAction
import io.github.burnout293.wallpapers.engine.Battery
import io.github.burnout293.wallpapers.engine.SystemWallpaper
import io.github.burnout293.wallpapers.engine.batteryFlow
import io.github.burnout293.wallpapers.engine.batteryNow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Android remembers a tile by the name of its class: these four must never be renamed.
class FirstTile : SlotTile(0)

class SecondTile : SlotTile(1)

class ThirdTile : SlotTile(2)

class FourthTile : SlotTile(3)

/** One place in the quick settings; the app's settings say what it does. */
abstract class SlotTile(private val slot: Int) : TileService() {
    private val app get() = application as WallpapersApp
    private val store get() = app.store
    private var scope: CoroutineScope? = null

    private fun now(battery: Battery) = Situation(
        store.library.value, store.paused.value, battery, SystemWallpaper.isInPlace(this), locked = isLocked,
    )

    override fun onTileAdded() {
        app.tileSlots.setAdded(slot, true)
        show(batteryNow(this))
    }

    override fun onTileRemoved() = app.tileSlots.setAdded(slot, false)

    /** The panel is open: follow every change until it closes. */
    override fun onStartListening() {
        scope?.cancel()
        scope = MainScope().also { scope ->
            scope.launch {
                combine(store.library, store.paused, batteryFlow(this@SlotTile)) { _, _, battery -> battery }.collect(::show)
            }
        }
    }

    override fun onStopListening() {
        scope?.cancel()
        scope = null
    }

    override fun onDestroy() {
        scope?.cancel()
        super.onDestroy()
    }

    private fun show(battery: Battery) {
        val tile = qsTile ?: return
        val config = store.library.value.settings.tile(slot)
        val view = viewOf(config.action, now(battery))
        tile.label = config.shownName(resources)
        tile.icon = Icon.createWithResource(this, config.drawable)
        tile.state = when (view.status) {
            Status.ON -> Tile.STATE_ACTIVE
            Status.OFF -> Tile.STATE_INACTIVE
            Status.UNAVAILABLE -> Tile.STATE_UNAVAILABLE
        }
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = view.note?.invoke(resources).orEmpty()
        tile.updateTile()
    }

    override fun onClick() {
        val action = store.library.value.settings.tile(slot).action
        // A press can come before the first news of [batteryFlow]: Android may have just woken the tile up.
        val battery = batteryNow(this)
        val view = viewOf(action, now(battery))
        when {
            view.status == Status.UNAVAILABLE -> show(battery)
            view.opens != null -> open(view.opens)
            else -> act(action)
        }
    }

    private fun act(action: TileAction) {
        when (action) {
            TileAction.NEXT -> store.activateNext()
            TileAction.PREVIOUS -> store.change { it.withPreviousActive() }
            TileAction.RANDOM -> store.change { it.withRandomActive() }
            TileAction.LIST -> store.change { it.withNextList() }
            TileAction.FAVORITE -> store.change { all ->
                val active = all.active ?: return@change all
                all.withWallpaper(active.id) { it.copy(favorite = !it.favorite) }
            }
            TileAction.MOTION -> store.paused.update { !it }
            TileAction.SOUND -> store.change { all ->
                val active = all.active ?: return@change all
                all.withWallpaper(active.id) { it.withSoundToggled() }
            }
            TileAction.ECO -> store.changeSettings { it.withEcoToggled() }
            TileAction.NONE -> Unit
        }
    }

    /** On a locked phone, Android asks to unlock it first. */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun open(route: Route) {
        val intent = MainActivity.intentFor(this, route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, route.ordinal, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            startActivityAndCollapse(intent)
        }
    }
}
