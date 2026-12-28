package io.github.burnout293.wallpapers

import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import io.github.burnout293.wallpapers.tiles.Route
import io.github.burnout293.wallpapers.tiles.TileSlots
import io.github.burnout293.wallpapers.tiles.home
import io.github.burnout293.wallpapers.ui.Studio
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** Where a tile asked to go; the studio clears it once there. */
    private val route = MutableStateFlow<Route?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // The interface is dark whatever the theme of the phone: the icons of the system bars stay light.
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        // The tray already lies behind the buttons: Android's own veil would only grey it.
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        val app = application as WallpapersApp
        // After a rotation the intent is still there: do not import the same files again.
        if (savedInstanceState == null) follow(intent)
        setContent { Studio(app.store, app.importer, app.tileSlots, app.updates, app.guard, app.backups, app.sharedLook, route) { app.trimming = it } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    private fun follow(intent: Intent) {
        importShared(intent)
        when (intent.action) {
            ACTION_OPEN -> route.value = Route.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_ROUTE) }
            // A long press on one of our tiles.
            TileService.ACTION_QS_TILE_PREFERENCES -> {
                val tile = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_COMPONENT_NAME, ComponentName::class.java)
                val slot = TileSlots.slotOf(tile)
                val settings = (application as WallpapersApp).store.library.value.settings
                route.value = if (slot == null) Route.TILES else settings.tile(slot).action.home
            }
        }
    }

    private fun importShared(intent: Intent) {
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return
        }
        // Another app must not be able to point us at our own private files.
        (application as WallpapersApp).importer.fromUris(uris.filter { it.scheme == ContentResolver.SCHEME_CONTENT })
    }

    companion object {
        private const val ACTION_OPEN = "io.github.burnout293.wallpapers.OPEN"
        private const val EXTRA_ROUTE = "route"

        fun intentFor(context: Context, route: Route): Intent =
            Intent(context, MainActivity::class.java).setAction(ACTION_OPEN).putExtra(EXTRA_ROUTE, route.name)
    }
}
