package io.github.burnout293.wallpapers

import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.burnout293.wallpapers.data.LookStyle
import io.github.burnout293.wallpapers.link.Crashes
import io.github.burnout293.wallpapers.link.Hub
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** What Sindry Core and this app say to each other. */
@RunWith(AndroidJUnit4::class)
class CoreTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WallpapersApp

    /** As Core asks it. */
    private fun ask(method: String, file: File? = null, mode: Int = ParcelFileDescriptor.MODE_READ_ONLY): Bundle {
        val extras = file?.let { Bundle().apply { putParcelable("file", ParcelFileDescriptor.open(it, mode)) } }
        return app.contentResolver.call(Uri.parse("content://${app.packageName}.core"), method, null, extras)!!
    }

    private fun Bundle.ok() = getBoolean("ok").also { if (!it) assertTrue(getString("message")!!.isNotEmpty()) }

    private fun restore(text: String) = ask("restore", File(app.cacheDir, "in").apply { writeText(text) }).ok()

    @Test fun answersToEverythingItAnnounces() {
        val hello = ask("hello")
        assertTrue(hello.ok())
        assertEquals(1, hello.getInt("contract"))
        assertEquals(listOf("hello", "may_install", "status", "clear_crashes", "export", "restore"), hello.getStringArray("methods")!!.toList())
        assertFalse(ask("dance").ok())
        assertFalse("without its file", ask("export").ok())
    }

    @Test fun waitsForACut() {
        assertTrue(ask("may_install").ok())
        app.trimming = true
        try {
            assertEquals("une découpe est ouverte", ask("may_install").getString("message"))
        } finally {
            app.trimming = false
        }
        assertTrue(ask("may_install").ok())
    }

    @Test fun theReportHoldsNothingPersonal() {
        val list = app.store.createPlaylist("Liste secrète")
        val had = Crashes.read(app)
        try {
            Crashes.write(app, "0.5.0", IllegalStateException("/data/secret.mp4"))
            val status = ask("status")
            val lines = status.getStringArray("lines")!!.toList()
            assertTrue("$lines", lines.size in 2..4 && lines.all { " : " in it })
            assertFalse("secr" in (lines + status.getString("crashes")!!).joinToString().lowercase())
            assertTrue(ask("clear_crashes").ok())
            assertEquals("[]", ask("status").getString("crashes"))
        } finally {
            app.store.change { it.withoutPlaylist(list) }
            if (had != "[]") File(app.noBackupFilesDir, "crashes.json").writeText(had)
        }
    }

    @Test fun settingsGoAndComeBack() {
        val before = app.store.library.value
        try {
            app.store.changeSettings { it.copy(look = LookStyle.INK) }
            val out = File(app.cacheDir, "out")
            assertTrue(ask("export", out, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE).ok())
            assertEquals("the same text as the backup of the app", app.backups.export(), out.readText())
            app.store.changeSettings { it.copy(look = LookStyle.WALLPAPER) }
            val changed = app.store.library.value
            listOf("", "{}", "texte", out.readText().dropLast(5)).forEach {
                assertFalse(it, restore(it))
                assertEquals("nothing changed", changed, app.store.library.value)
            }
            assertTrue(restore(out.readText()))
            assertEquals(LookStyle.INK, app.store.library.value.settings.look)
            assertEquals(changed.active?.id, app.store.library.value.active?.id)
        } finally {
            app.store.change { before }
        }
    }

    @Test fun withoutCoreNothingChanges() {
        assumeTrue(signature() == PackageManager.SIGNATURE_UNKNOWN_PACKAGE)
        ignored()
    }

    /** To run with an app installed under the name of Core and signed with another key. */
    @Test fun anotherAppUnderTheNameOfCoreIsIgnored() {
        assumeTrue(signature() == PackageManager.SIGNATURE_NO_MATCH)
        ignored()
    }

    private fun signature() = app.packageManager.checkSignatures(app.packageName, Hub.CORE)

    private fun ignored() {
        val notes = app.getSharedPreferences("sindry_core", 0)
        // What the true one said last must not count either.
        notes.edit().putBoolean("relay", true).putString("style", "INK").commit()
        assertFalse(Hub.relayed(app))
        assertNull(Hub.looked(app))
        assertFalse(Hub.relays(app))
        assertNull(Hub.look(app))
        assertTrue("forgotten", notes.all.isEmpty())
    }
}
