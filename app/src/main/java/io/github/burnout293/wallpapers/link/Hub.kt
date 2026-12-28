package io.github.burnout293.wallpapers.link

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import androidx.core.net.toUri
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/**
 * What an app of the family asks Sindry Core. Without Core, the app goes on alone. While Core is there and does not
 * answer in time, its last answer stands.
 */
object Hub {
    const val CORE = "io.github.burnout293.core"
    const val AUTHORITY = "$CORE.hub"
    val style = "content://$AUTHORITY/style".toUri()

    /** Core may have to start first. */
    private const val WAIT = 4_000L

    /** [style]: GLASS, INK or WALLPAPER. [color]: to use in the place of the colour of the wallpaper. */
    data class Common(val style: String, val color: Int?)

    /** Whether Core takes care of the updates of this app. Waits for the answer: not on the main thread. */
    fun relays(context: Context): Boolean {
        ask(context, "relay") { answer -> putBoolean("relay", answer.getBoolean("on")) }
        return relayed(context)
    }

    /** The look shared by all the apps; null when this one keeps its own. Waits for the answer: not on the main thread. */
    fun look(context: Context): Common? {
        ask(context, "style") { answer ->
            putString("style", if (answer.getBoolean("on")) answer.getString("style") else null)
            if (answer.containsKey("color")) putInt("color", answer.getInt("color")) else remove("color")
        }
        return looked(context)
    }

    /** The last answer to [relays], at once. */
    fun relayed(context: Context) = there(context) && notes(context).getBoolean("relay", false)

    /** The last answer to [look], at once: to draw the first screen. */
    fun looked(context: Context): Common? {
        if (!there(context)) return null
        val notes = notes(context)
        return Common(notes.getString("style", null) ?: return null, if (notes.contains("color")) notes.getInt("color", 0) else null)
    }

    /** Calls [onChange] on the main thread each time the shared look changes. */
    fun watch(context: Context, onChange: () -> Unit) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(self: Boolean) = onChange()
        }
        // Android refuses to watch an app that is not there.
        runCatching { context.contentResolver.registerContentObserver(style, false, observer) }
    }

    /** Neither removed nor turned off, and signed like this app: another one could take its name. */
    private fun there(context: Context) = try {
        val packages = context.packageManager
        packages.getApplicationInfo(CORE, 0).enabled && packages.checkSignatures(context.packageName, CORE) == PackageManager.SIGNATURE_MATCH
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun notes(context: Context) = context.getSharedPreferences("sindry_core", Context.MODE_PRIVATE)

    private fun ask(context: Context, method: String, keep: SharedPreferences.Editor.(Bundle) -> Unit) {
        // Core left: what it said must not come back with it.
        if (!there(context)) return notes(context).edit { clear() }
        val asked = FutureTask {
            // Unstable: this app must survive if Core stops in the middle.
            context.contentResolver.acquireUnstableContentProviderClient(AUTHORITY)?.use { it.call(method, null, null) }
        }
        // On its own thread, left behind when Core takes too long.
        Thread(asked, "core-$method").apply { isDaemon = true }.start()
        val answer = runCatching { asked.get(WAIT, TimeUnit.MILLISECONDS) }.getOrNull()?.takeIf { it.getBoolean("ok") } ?: return
        notes(context).edit { keep(answer) }
    }
}
