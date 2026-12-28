package io.github.burnout293.wallpapers.link

import android.content.Context
import android.os.Build
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Keeps the last crashes on the phone. The messages of the errors are left out: they can hold the name of a file or an address. */
object Crashes {
    private const val MOST = 5
    private const val FRAMES = 25

    /** To call first in Application.onCreate. */
    fun watch(context: Context, version: String) {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(context, version, error) } // The crash itself must go on as usual.
            before?.uncaughtException(thread, error)
        }
    }

    internal fun write(context: Context, version: String, error: Throwable) {
        val all = list(read(context))
        val crash = JSONObject().put("time", System.currentTimeMillis()).put("version", version).put("android", Build.VERSION.SDK_INT).put("trace", trace(error))
        val kept = JSONArray((listOf(crash) + all).take(MOST))
        val file = file(context)
        val new = File(file.path + ".new")
        new.writeText(kept.toString())
        new.renameTo(file)
    }

    private fun trace(error: Throwable) = buildString {
        generateSequence(error) { it.cause }.take(4).forEachIndexed { i, one ->
            if (i > 0) append("Causé par ")
            append(one.javaClass.name).append('\n')
            one.stackTrace.take(FRAMES).forEach { append("  ").append(it).append('\n') }
        }
    }

    fun read(context: Context): String = try {
        file(context).readText()
    } catch (_: IOException) {
        "[]"
    }

    fun clear(context: Context) {
        file(context).delete()
    }

    private fun list(text: String): List<JSONObject> = try {
        JSONArray(text).let { all -> (0 until all.length()).map(all::getJSONObject) }
    } catch (_: JSONException) {
        emptyList()
    }

    private fun file(context: Context) = File(context.noBackupFilesDir, "crashes.json")
}
