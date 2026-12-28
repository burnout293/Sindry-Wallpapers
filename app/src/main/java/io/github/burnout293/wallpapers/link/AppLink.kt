package io.github.burnout293.wallpapers.link

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.Log
import androidx.core.os.BundleCompat
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** What an app of the family lets Sindry Core ask: see docs/CONTRAT.md. Everything here is called outside the main thread. */
abstract class AppLink : ContentProvider() {
    /** What closing the app now would cut; null when nothing. Without a capital nor a full stop, "une lecture est en cours": Core writes "Pas maintenant : une lecture est en cours." */
    protected abstract fun busy(): String?

    /** The state of the app, "Name: value". Never anything personal: it is made to be copied elsewhere. */
    protected open fun lines(): List<String> = emptyList()

    /** The settings, without any password, key or token. */
    protected abstract fun export(): String

    /** Reads everything first, then replaces all at once. False, and nothing changed, when the text is not a backup of this app. */
    protected abstract fun restore(text: String): Boolean

    final override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        if (!family(context!!)) throw SecurityException("Not an app of the family")
        return try {
            answer(method, extras)
        } catch (e: Exception) {
            Log.w("AppLink", "$method failed", e)
            no("L’appli n’a pas pu répondre.")
        }
    }

    private fun answer(method: String, extras: Bundle?): Bundle = when (method) {
        "hello" -> yes().apply {
            putInt("contract", CONTRACT)
            putStringArray("methods", METHODS)
        }
        "may_install" -> busy()?.let(::no) ?: yes()
        "status" -> yes().apply {
            putStringArray("lines", lines().toTypedArray())
            putString("crashes", Crashes.read(context!!))
        }
        "clear_crashes" -> yes().also { Crashes.clear(context!!) }
        "export" -> {
            ParcelFileDescriptor.AutoCloseOutputStream(file(extras)).use { it.write(export().encodeToByteArray()) }
            yes()
        }
        "restore" -> {
            val text = ParcelFileDescriptor.AutoCloseInputStream(file(extras)).use { it.text(MOST) }
            if (text != null && restore(text)) yes() else no("Ce fichier ne va pas à cette appli.")
        }
        else -> no("Cette version ne sait pas faire ça.")
    }

    private fun file(extras: Bundle?) = requireNotNull(extras?.let { BundleCompat.getParcelable(it, "file", ParcelFileDescriptor::class.java) })

    private fun yes() = Bundle().apply { putBoolean("ok", true) }

    private fun no(why: String) = Bundle().apply {
        putBoolean("ok", false)
        putString("message", why)
    }

    final override fun onCreate() = true
    final override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null
    final override fun getType(uri: Uri): String? = null
    final override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    final override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    final override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0

    companion object {
        const val CONTRACT = 1

        /** The longest settings an app gives or takes, in bytes. */
        const val MOST = 16 * 1024 * 1024
        private val METHODS = arrayOf("hello", "may_install", "status", "clear_crashes", "export", "restore")

        /**
         * Whether the caller is signed with the same key as this app. To ask at once, before anything hides who calls.
         * No permission of our own: Android can take it away from all the apps when the one that brought it leaves.
         */
        fun family(context: Context) = context.packageManager.checkSignatures(Process.myUid(), Binder.getCallingUid()) == PackageManager.SIGNATURE_MATCH

        /** The whole text, or null when it is longer than [most]. */
        fun InputStream.text(most: Int): String? {
            val all = ByteArrayOutputStream()
            val part = ByteArray(32 * 1024)
            while (true) {
                val count = read(part)
                if (count < 0) return all.toString("UTF-8")
                if (all.size() + count > most) return null
                all.write(part, 0, count)
            }
        }
    }
}
