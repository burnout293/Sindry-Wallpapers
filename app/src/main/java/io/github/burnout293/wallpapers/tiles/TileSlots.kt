package io.github.burnout293.wallpapers.tiles

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import androidx.core.content.getSystemService
import io.github.burnout293.wallpapers.data.Settings
import io.github.burnout293.wallpapers.data.TileAction
import io.github.burnout293.wallpapers.data.TileConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The four tiles as Android sees them: offered or not, and already in the panel or not. */
class TileSlots(private val context: Context) {
    private val prefs = context.getSharedPreferences("tiles", Context.MODE_PRIVATE)
    private val _added = MutableStateFlow((0 until Settings.TILE_SLOTS).filter { prefs.getBoolean("$it", false) }.toSet())
    val added: StateFlow<Set<Int>> = _added.asStateFlow()

    @Synchronized
    fun setAdded(slot: Int, added: Boolean) {
        prefs.edit { putBoolean("$slot", added) }
        _added.value = if (added) _added.value + slot else _added.value - slot
    }

    /** A tile that does nothing is not offered by Android at all. */
    fun follow(tiles: List<TileConfig>) = CLASSES.forEachIndexed { slot, type ->
        val wanted = (tiles.getOrNull(slot)?.action ?: TileAction.NONE) != TileAction.NONE
        val component = ComponentName(context, type)
        val manager = context.packageManager
        val offered = when (manager.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> slot != DISABLED_IN_MANIFEST
            else -> false
        }
        if (wanted == offered) return@forEachIndexed
        val state = if (wanted) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        manager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
        if (!wanted) setAdded(slot, false)
    }

    /** Android asks the person; [onRefused] when they decline, or when Android no longer asks. */
    @RequiresApi(33)
    fun ask(slot: Int, tile: TileConfig, onRefused: () -> Unit) {
        val bar = context.getSystemService<StatusBarManager>() ?: return onRefused()
        bar.requestAddTileService(
            ComponentName(context, CLASSES[slot]), tile.shownName(context.resources),
            Icon.createWithResource(context, tile.drawable), context.mainExecutor,
        ) { result ->
            when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED,
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED,
                -> setAdded(slot, true)
                else -> onRefused()
            }
        }
    }

    companion object {
        private val CLASSES = listOf(FirstTile::class.java, SecondTile::class.java, ThirdTile::class.java, FourthTile::class.java)
        private const val DISABLED_IN_MANIFEST = 3

        val canAsk: Boolean get() = Build.VERSION.SDK_INT >= 33

        fun slotOf(component: ComponentName?): Int? =
            CLASSES.indexOfFirst { it.name == component?.className }.takeIf { it >= 0 }
    }
}
