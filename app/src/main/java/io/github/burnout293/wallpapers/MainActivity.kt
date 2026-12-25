package io.github.burnout293.wallpapers

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import io.github.burnout293.wallpapers.ui.Studio

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The interface is dark whatever the theme of the phone: the icons of the system bars stay light.
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        // The tray already lies behind the buttons: Android's own veil would only grey it.
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        val app = application as WallpapersApp
        // After a rotation the intent is still there: do not import the same files again.
        if (savedInstanceState == null) importShared(intent)
        setContent { Studio(app.store, app.importer) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        importShared(intent)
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
}
