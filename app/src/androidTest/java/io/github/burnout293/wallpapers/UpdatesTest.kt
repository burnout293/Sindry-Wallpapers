package io.github.burnout293.wallpapers

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.burnout293.wallpapers.update.UpdateMode
import io.github.burnout293.wallpapers.update.UpdateSetup
import io.github.burnout293.wallpapers.update.UpdateStep
import io.github.burnout293.wallpapers.update.Updates
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Updates on a real Android, with a pretend GitHub. It runs inside the installed app: the settings are kept
 * apart, and nothing is ever handed over to be installed.
 */
@RunWith(AndroidJUnit4::class)
class UpdatesTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext
    private val room = File(app.cacheDir, "updates-test")
    private val context = object : ContextWrapper(app) {
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = app.getSharedPreferences("$name-test", mode)
        override fun getNoBackupFilesDir(): File = room
    }
    private val jobs get() = app.getSystemService(JobScheduler::class.java)
    private val sessions: List<PackageInstaller.SessionInfo> get() = app.packageManager.packageInstaller.mySessions
    private val file = File(room, "update/new.apk")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // What the pretend GitHub answers.
    private val asked = mutableListOf<String>()
    private var code = 200
    private var tag = "v0.5.0"
    private var bytes = ByteArray(40_000) { (it % 251).toByte() }
    private var address = HOME + "v0.5.0/sindry-wallpapers-0.5.0.apk"
    private var size: Long? = null
    private var digest: String? = "right"

    private var busy = false

    private inner class Fake(address: String) : HttpURLConnection(URL(address)) {
        private val api = url.host == "api.github.com"
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = if (api) code else 200
        override fun getHeaderField(name: String?): String? = null
        override fun getInputStream() = ByteArrayInputStream(if (api) answer() else bytes)
    }

    private fun answer(): ByteArray {
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val file = JSONObject().put("name", "sindry-wallpapers-${tag.removePrefix("v")}.apk").put("browser_download_url", address)
            .put("size", size ?: bytes.size.toLong()).put("digest", if (digest == "right") "sha256:$sha" else digest ?: JSONObject.NULL)
        return JSONObject().put("tag_name", tag).put("body", "Des nouveautés").put("assets", JSONArray().put(file)).toString().encodeToByteArray()
    }

    /** Whether the user let the app install files. Taking it back for real would stop the app, and the test with it. */
    private var agreed = true

    /** What Sindry Core would answer. */
    private var relays = false

    @Before fun prepare() = clean()

    @After fun leave() {
        scope.cancel()
        clean()
        // What the app itself had planned.
        instrumentation.runOnMainSync { (app as WallpapersApp).updates.start() }
    }

    private fun clean() {
        app.getSharedPreferences("updates-test", Context.MODE_PRIVATE).edit().clear().commit()
        room.deleteRecursively()
        jobs.cancel(Updates.CHECK)
        jobs.cancel(Updates.INSTALL)
    }

    private fun updates(version: String = "0.4.0") = Updates(
        context, scope,
        UpdateSetup(
            "Sindry Wallpapers", version, "burnout293/Sindry-Wallpapers", { "sindry-wallpapers-$it.apk" }, R.drawable.ic_image, { false }, { busy },
            { PendingIntent.getActivity(app, 0, android.content.Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE) },
            relays = { relays }, relayed = { relays },
        ),
        { agreed },
    ) { asked += it; Fake(it) }

    private fun Updates.day() = apply { runBlocking { withContext(Dispatchers.Main) { work(Updates.CHECK) } } }

    private fun Updates.look() = apply {
        instrumentation.runOnMainSync { checkNow() }
        rest()
    }

    private fun Updates.install() = apply {
        instrumentation.runOnMainSync { installNow() }
        rest()
    }

    private fun Updates.rest() {
        val end = System.currentTimeMillis() + 60_000
        while (state.value.step != UpdateStep.NONE || (state.value.found == null && state.value.message == null)) {
            assertTrue("too long", System.currentTimeMillis() < end)
            Thread.sleep(20)
        }
    }

    @Test fun aNewVersionIsFoundAndRemembered() {
        val updates = updates().look()
        assertEquals("0.5.0", updates.state.value.found?.version)
        assertEquals("Des nouveautés", updates.state.value.found?.notes)
        assertEquals(1, asked.size)
        assertEquals("0.5.0", updates().state.value.found?.version)
        // The app has become that version.
        file.parentFile!!.mkdirs()
        file.writeText("x")
        updates("0.5.0").run {
            start()
            assertNull(state.value.found)
        }
        assertFalse(file.exists())
    }

    @Test fun nothingNewer() {
        tag = "v0.4.0"
        assertEquals("Tu as la dernière version.", updates().look().state.value.message)
        code = 404 // Nothing was ever published.
        assertEquals("Tu as la dernière version.", updates().look().state.value.message)
        code = 403
        assertEquals("GitHub limite les demandes. Réessaie demain.", updates().look().state.value.message)
    }

    private fun refused(why: String, loads: Boolean = true) {
        asked.clear()
        val updates = updates().look()
        updates.install()
        val end = System.currentTimeMillis() + 60_000
        while (updates.state.value.message == null && System.currentTimeMillis() < end) Thread.sleep(20)
        assertEquals("Mise à jour refusée : $why. Rien n’a été installé.", updates.state.value.message)
        assertEquals("downloaded", loads, asked.size > 1)
        assertFalse("the file is gone", file.exists())
        assertTrue("nothing given to Android", sessions.isEmpty())
    }

    @Test fun refusesWhatIsNotAnnounced() {
        val good = address
        for (bad in listOf("https://example.org/a.apk", "https://github.com/autre/x/releases/download/v0.5.0/a.apk", HOME + "../../../../autre/a.apk")) {
            address = bad
            refused("elle ne vient pas du bon dépôt", loads = false)
        }
        address = good
        size = 39_999
        refused("le fichier n’a pas la bonne taille")
        size = null
        digest = "sha256:" + "0".repeat(64)
        refused("le fichier est abîmé ou a été modifié")
    }

    @Test fun refusesAnotherAppAndTheSameVersion() {
        refused("le fichier contient une autre appli") // Not even an app.
        bytes = File(instrumentation.context.applicationInfo.sourceDir).readBytes()
        refused("le fichier contient une autre appli")
        bytes = File(app.applicationInfo.sourceDir).readBytes()
        refused("elle n’est pas plus récente que la tienne")
    }

    @Test fun tellingDownloadsNothing() {
        val updates = updates()
        assertEquals("the first choice", UpdateMode.TELL, updates.state.value.mode)
        assertFalse(updates.state.value.mobile)
        updates.day()
        assertEquals(1, asked.size)
        assertFalse(file.exists())
    }

    @Test fun withoutTheAgreementNothingIsDownloaded() {
        agreed = false
        val updates = updates()
        updates.choose(UpdateMode.AUTO)
        updates.day()
        assertEquals("0.5.0", updates.state.value.found?.version)
        assertEquals(1, asked.size)
        assertFalse(file.exists())
        assertNull(jobs.getPendingJob(Updates.INSTALL))
    }

    @Test fun doingNothingAsksNothing() {
        val updates = updates()
        updates.start()
        assertNotNull(jobs.getPendingJob(Updates.CHECK))
        updates.choose(UpdateMode.OFF)
        assertNull(jobs.getPendingJob(Updates.CHECK))
        updates.day()
        assertTrue(asked.isEmpty())
        updates().start()
        assertNull("remembered", jobs.getPendingJob(Updates.CHECK))
    }

    @Test fun nothingIsDoneWhileAnotherAppTakesCare() {
        relays = true
        val updates = updates()
        updates.choose(UpdateMode.AUTO)
        updates.start()
        updates.day()
        instrumentation.runOnMainSync {
            updates.checkNow()
            updates.installNow()
        }
        Thread.sleep(500)
        assertTrue(asked.isEmpty())
        assertTrue(updates.state.value.relayed)
        assertEquals(UpdateStep.NONE, updates.state.value.step)
        assertEquals("kept", UpdateMode.AUTO, updates.state.value.mode)
        assertNotNull("to ask again tomorrow", jobs.getPendingJob(Updates.CHECK))
        // Core leaves: the app takes over by itself.
        relays = false
        agreed = false
        updates.day()
        assertFalse(updates.state.value.relayed)
        assertEquals("0.5.0", updates.state.value.found?.version)
    }

    @Test fun aRefusedFileIsNotDownloadedEveryDay() {
        busy = true
        val updates = updates()
        updates.choose(UpdateMode.AUTO)
        updates.day()
        assertEquals(2, asked.size)
        asked.clear()
        updates.day()
        assertEquals(1, asked.size)
        assertTrue(sessions.isEmpty())
    }

    @Test @Suppress("DEPRECATION")
    fun mobileDataOnlyWhenAllowed() {
        fun network() = jobs.getPendingJob(Updates.CHECK)!!.networkType
        val updates = updates()
        updates.choose(UpdateMode.AUTO)
        assertEquals(JobInfo.NETWORK_TYPE_UNMETERED, network())
        updates.useMobile(true)
        assertEquals(JobInfo.NETWORK_TYPE_ANY, network())
        assertTrue(updates().state.value.mobile)
        updates.useMobile(false)
        assertEquals(JobInfo.NETWORK_TYPE_UNMETERED, network())
        updates.choose(UpdateMode.TELL)
        assertEquals(JobInfo.NETWORK_TYPE_ANY, network())
        assertEquals("once a day", 24 * 3_600_000L, jobs.getPendingJob(Updates.CHECK)!!.intervalMillis)
    }

    @Test fun onlyTheNeededPermissions() {
        val wanted = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
            .filter { it.startsWith("android.permission.") }.map { it.removePrefix("android.permission.") }.toSet()
        val expected = setOf(
            "INTERNET", "ACCESS_NETWORK_STATE", "RECEIVE_BOOT_COMPLETED", "POST_NOTIFICATIONS", "REQUEST_INSTALL_PACKAGES", "UPDATE_PACKAGES_WITHOUT_USER_ACTION",
        )
        // The last one comes with the video player.
        assertEquals(expected + "WAKE_LOCK", wanted)
    }

    private companion object {
        const val HOME = "https://github.com/burnout293/Sindry-Wallpapers/releases/download/"
    }
}
