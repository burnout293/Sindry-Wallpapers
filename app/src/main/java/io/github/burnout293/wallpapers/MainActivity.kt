package io.github.burnout293.wallpapers

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import io.github.burnout293.wallpapers.ui.Studio
import io.github.burnout293.wallpapers.ui.WallpapersTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as WallpapersApp
        // After a rotation the intent is still there: do not import the same files again.
        if (savedInstanceState == null) importShared(intent)
        setContent { WallpapersTheme { Studio(app.store, app.importer) } }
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
