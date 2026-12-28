package io.github.burnout293.wallpapers.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException

enum class UpdateMode(val label: String) { AUTO("Automatique"), TELL("Prévenir"), OFF("Ne rien faire") }

enum class UpdateStep { NONE, CHECKING, LOADING, INSTALLING }

data class UpdateState(
    val mode: UpdateMode = UpdateMode.TELL,
    /** Mobile data may be used, in [UpdateMode.AUTO]. */
    val mobile: Boolean = false,
    /** A version newer than this one. */
    val found: Release? = null,
    val step: UpdateStep = UpdateStep.NONE,
    /** Part of the file already there, in percent. */
    val percent: Int = 0,
    /** What came out of the last request, in a sentence for the user. */
    val message: String? = null,
    /** Another app takes care of the updates of this one, which then does nothing. */
    val relayed: Boolean = false,
)

/** What changes from one app to the next. Nothing else in this folder knows which app it is in. */
class UpdateSetup(
    val appName: String,
    /** Version of the app that is running. */
    val version: String,
    /** "owner/name" on GitHub. */
    val repository: String,
    /** Exact name of the file to install, for a version. */
    val fileName: (String) -> String,
    /** Small white icon of the notifications. */
    val icon: Int,
    /** True while a screen of the app is shown. */
    val visible: () -> Boolean,
    /** True while closing the app would cut something. */
    val busy: () -> Boolean,
    /** Opens the settings of the updates. */
    val page: () -> PendingIntent,
    /** Whether another app takes care of the updates. Can wait for its answer: never called on the main thread. */
    val relays: () -> Boolean = { false },
    /** Its last answer, at once. */
    val relayed: () -> Boolean = { false },
)

/** The application of [UpdateWork] and [UpdateReceiver]. */
interface UpdateHost {
    val updates: Updates
}

/** Looks for a new version on GitHub, checks it and hands it to Android. */
class Updates(
    private val context: Context, private val scope: CoroutineScope, private val setup: UpdateSetup,
    private val agreed: () -> Boolean = context.packageManager::canRequestPackageInstalls,
    open: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection },
) {
    private val notes = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val jobs = context.getSystemService(JobScheduler::class.java)
    private val notices = context.getSystemService(NotificationManager::class.java)
    private val github = Github(setup.appName.filterNot(Char::isWhitespace), open)
    private val checks = Checks(context.packageManager, context.packageName, setup.repository)
    private val file = File(context.noBackupFilesDir, "update/new.apk")
    private val lock = Mutex()

    private val _state = MutableStateFlow(
        UpdateState(
            UpdateMode.entries.find { it.name == notes.getString("mode", null) } ?: UpdateMode.TELL, notes.getBoolean("mobile", false),
            notes.getString("found", null)?.let(Release::fromJson)?.takeIf { Release.newer(it.version, setup.version) },
            relayed = setup.relayed(),
        ),
    )
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** Whether the user let this app install files. Android asks for it once. */
    val allowed: Boolean get() = agreed()

    /** To call when the app starts. */
    fun start() {
        // The version that was waiting is the one running now.
        if (state.value.found == null) forget()
        plan()
        askRelay()
    }

    /** To call each time the app comes back too: who takes care of the updates can change at any time. */
    fun askRelay() {
        scope.launch { relayed() }
    }

    /** The daily job stays planned: it only asks this, and takes over again by itself the day the other app leaves. */
    private suspend fun relayed(): Boolean {
        val on = withContext(Dispatchers.IO) { setup.relays() }
        if (on) {
            notices.cancel(NOTICE)
            jobs.cancel(INSTALL)
        }
        _state.update { it.copy(relayed = on) }
        return on
    }

    fun choose(mode: UpdateMode) {
        notes.edit { putString("mode", mode.name) }
        _state.update { it.copy(mode = mode) }
        if (mode == UpdateMode.OFF) notices.cancel(NOTICE)
        plan()
    }

    fun useMobile(on: Boolean) {
        notes.edit { putBoolean("mobile", on) }
        _state.update { it.copy(mobile = on) }
        plan()
    }

    private fun plan() {
        val now = state.value
        if (now.mode != UpdateMode.AUTO) jobs.cancel(INSTALL)
        if (now.mode == UpdateMode.OFF) return jobs.cancel(CHECK)
        val network = if (now.mode == UpdateMode.AUTO && !now.mobile) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY
        // Planning the same job again would start its day afresh each time the app opens.
        @Suppress("DEPRECATION")
        if (jobs.getPendingJob(CHECK)?.networkType == network) return
        jobs.schedule(job(CHECK).setPeriodic(DAY).setRequiredNetworkType(network).setRequiresBatteryNotLow(true).setPersisted(true).build())
    }

    private fun job(id: Int) = JobInfo.Builder(id, ComponentName(context, UpdateWork::class.java))

    /** What a job does, once a day or while a version waits for the app to be closed. */
    internal suspend fun work(id: Int) {
        val mode = state.value.mode
        if (mode == UpdateMode.OFF) return
        if (id == CHECK) check() else relayed()
        if (state.value.relayed) return
        val found = state.value.found ?: return
        // Without the agreement of the user, Android would only ask for it, then forget the file.
        if (mode == UpdateMode.TELL || !allowed) return tell(found)
        // A file refused once would be refused every day, and a question already asked is not asked again.
        if (notes.getString("refused", null) != found.toJson() && notes.getString("asked", null) != found.version) install(alone = true)
    }

    /** Asked for by the user. */
    fun checkNow() {
        scope.launch { check() }
    }

    fun installNow() {
        scope.launch { install(alone = false) }
    }

    private suspend fun check() = lock.withLock {
        _state.update { it.copy(step = UpdateStep.CHECKING, message = null) }
        if (relayed()) return@withLock _state.update { it.copy(step = UpdateStep.NONE) }
        var found = state.value.found
        val message = try {
            val latest = withContext(Dispatchers.IO) { Release.read(github.latest(setup.repository), setup.fileName) }
            found = latest?.takeIf { Release.newer(it.version, setup.version) }
            if (found == null) UP_TO_DATE else null
        } catch (e: Github.Refused) {
            when (e.code) {
                404 -> UP_TO_DATE.also { found = null }
                403, 429 -> "GitHub limite les demandes. Réessaie demain."
                else -> "GitHub ne répond pas correctement. Réessaie plus tard."
            }
        } catch (e: IOException) {
            Log.i(TAG, "No answer: $e")
            "GitHub ne répond pas. Vérifie ta connexion."
        } catch (e: JSONException) {
            Log.w(TAG, "Unexpected answer", e)
            "GitHub ne répond pas correctement. Réessaie plus tard."
        } finally {
            _state.update { it.copy(step = UpdateStep.NONE) }
        }
        if (found != state.value.found) forget()
        notes.edit { putString("found", found?.toJson()) }
        _state.update { it.copy(found = found, message = message) }
    }

    private suspend fun install(alone: Boolean) = lock.withLock {
        val release = state.value.found ?: return@withLock
        _state.update { it.copy(step = UpdateStep.LOADING, percent = 0, message = null) }
        try {
            if (relayed()) return@withLock
            val refusal = checks.announced(release) ?: run {
                if (file.length() != release.size) load(release)
                withContext(Dispatchers.IO) { checks.file(file, release) }
            }
            if (refusal != null) return@withLock refuse(release, refusal)
            if (alone) {
                if (state.value.mode != UpdateMode.AUTO) return@withLock
                if (setup.visible() || setup.busy()) {
                    jobs.schedule(job(INSTALL).setMinimumLatency(QUARTER).setPersisted(true).build())
                    return@withLock
                }
            }
            // The download can take a while.
            if (relayed()) return@withLock
            _state.update { it.copy(step = UpdateStep.INSTALLING, message = null) }
            withContext(Dispatchers.IO) { hand(release) }
        } catch (e: Github.TooLong) {
            Log.w(TAG, "The file is too long", e)
            refuse(release, Refusal.SIZE)
        } catch (e: IOException) {
            Log.i(TAG, "Not installed: $e")
            say("Le téléchargement a échoué. Réessaie plus tard.")
        } catch (e: SecurityException) {
            Log.w(TAG, "Android refused", e)
            say("Android a refusé l’installation.")
        } finally {
            // Android answers UpdateReceiver, unless it closes the app first.
            if (state.value.step == UpdateStep.LOADING) _state.update { it.copy(step = UpdateStep.NONE) }
        }
    }

    private suspend fun load(release: Release) {
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            var whole = false
            try {
                github.download(release, file) { done ->
                    ensureActive()
                    _state.update { it.copy(percent = (done * 100 / release.size).toInt()) }
                }
                whole = true
            } finally {
                if (!whole) file.delete()
            }
        }
    }

    private fun refuse(release: Release, refusal: Refusal) {
        Log.w(TAG, "${release.version} refused: $refusal")
        file.delete()
        notes.edit { putString("refused", release.toJson()) }
        say("Mise à jour refusée : ${refusal.why}. Rien n’a été installé.")
    }

    /** Gives the file to Android, which checks its signature once more and answers [UpdateReceiver]. */
    private fun hand(release: Release) {
        val installer = context.packageManager.packageInstaller
        installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
        val wish = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        wish.setAppPackageName(context.packageName)
        wish.setSize(release.size)
        if (Build.VERSION.SDK_INT >= 31) wish.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(wish)
        installer.openSession(id).use { session ->
            session.openWrite("app.apk", 0, release.size).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // Android writes its answer in this intent: it cannot be immutable.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            session.commit(PendingIntent.getBroadcast(context, id, Intent(context, UpdateReceiver::class.java).setAction(UpdateReceiver.ANSWER), flags).intentSender)
        }
    }

    /** What Android answered. [question]: the page where the user confirms, when Android wants it. */
    internal fun answered(status: Int, question: Intent?) {
        val version = state.value.found?.version
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                if (question == null) return say("Android a refusé l’installation.")
                say(null)
                question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (setup.visible()) return context.startActivity(question)
                notes.edit { putString("asked", version) }
                val open = PendingIntent.getActivity(context, 0, question, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                notify("${setup.appName} $version est prête", "Touche ici pour l’installer.", open)
            }
            PackageInstaller.STATUS_SUCCESS -> say(null)
            PackageInstaller.STATUS_FAILURE_ABORTED -> say("Installation annulée.")
            PackageInstaller.STATUS_FAILURE_STORAGE -> say("Il n’y a pas assez de place sur le téléphone.")
            else -> say("Android a refusé l’installation.")
        }
    }

    private fun say(message: String?) = _state.update { it.copy(step = UpdateStep.NONE, message = message) }

    /** Once for each version. */
    private fun tell(release: Release) {
        // Android would throw it away: it will be told the day it can be heard.
        if (!notices.areNotificationsEnabled() || notes.getString("told", null) == release.version) return
        notes.edit { putString("told", release.version) }
        notify("${setup.appName} ${release.version} est disponible", release.notes.ifEmpty { "Touche ici pour voir la mise à jour." }, setup.page())
    }

    private fun notify(title: String, text: String, open: PendingIntent) {
        notices.createNotificationChannel(NotificationChannel(CHANNEL, "Mises à jour", NotificationManager.IMPORTANCE_LOW))
        notices.notify(
            NOTICE,
            Notification.Builder(context, CHANNEL).setSmallIcon(setup.icon).setContentTitle(title).setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build(),
        )
    }

    /** Nothing kept for a version is worth anything for another. */
    private fun forget() {
        file.delete()
        notices.cancel(NOTICE)
        jobs.cancel(INSTALL)
        notes.edit { remove("found").remove("refused").remove("asked") }
    }

    companion object {
        // Far from the numbers an app gives to its own jobs and notifications.
        const val CHECK = 9001
        const val INSTALL = 9002
        const val NOTICE = 9001
        const val CHANNEL = "updates"
        private const val DAY = 24 * 3_600_000L
        private const val QUARTER = 15 * 60_000L
        private const val UP_TO_DATE = "Tu as la dernière version."
        private const val TAG = "Updates"
    }
}
