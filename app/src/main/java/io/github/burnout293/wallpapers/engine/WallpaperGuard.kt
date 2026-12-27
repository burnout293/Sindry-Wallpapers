package io.github.burnout293.wallpapers.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import androidx.core.content.edit
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.WallpapersApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Installing a new version closes the wallpaper, and Android puts its own back when ours takes more than ten
 * seconds to return. Only the user can set it again: this notices the loss, and tells it once.
 * Everything here runs on the main thread.
 */
class WallpaperGuard(
    private val context: Context,
    private val scope: CoroutineScope,
    /** Where our wallpaper is, see [SystemWallpaper.places]. */
    private val places: () -> Int,
    /** When the running version was installed. */
    private val installedAt: () -> Long,
    /** True while a screen of the app is in front of the user. */
    private val visible: () -> Boolean,
    /** Opens Android's page that sets the wallpaper. */
    private val page: () -> PendingIntent,
) {
    private val notes = context.getSharedPreferences("guard", Context.MODE_PRIVATE)
    private val notices = context.getSystemService(NotificationManager::class.java)

    /** Written down as it changes: an update stops the app without a word. */
    private var known: Int
        get() = notes.getInt("places", 0)
        set(value) = notes.edit { putInt("places", value) }

    /** When an update that still has to be looked at was installed, or 0. */
    private var since: Long
        get() = notes.getLong("since", 0)
        set(value) = notes.edit { putLong("since", value) }

    private val _lost = MutableStateFlow(notes.getBoolean("lost", false))

    /** The app has to say that the wallpaper is gone, then call [heard]. */
    val lost: StateFlow<Boolean> = _lost.asStateFlow()

    /** To call when the app starts, before anything else here. */
    fun start() {
        val installed = installedAt()
        if (notes.getLong("installed", installed) != installed && known != 0) since = installed
        notes.edit { putLong("installed", installed) }
        if (since != 0L) {
            val job = JobInfo.Builder(CHECK, ComponentName(context, GuardWork::class.java))
            context.getSystemService(JobScheduler::class.java).schedule(job.setMinimumLatency(PATIENCE).setOverrideDeadline(5 * PATIENCE).build())
        } else {
            scope.launch {
                delay(PATIENCE)
                look()
            }
        }
    }

    /** Our wallpaper was just put somewhere. */
    fun arrived() {
        // Set again since the loss: nothing left to say.
        notices.cancel(NOTICE)
        if (lost.value) heard()
        settle { look() }
    }

    /** Our wallpaper was just closed while the app goes on: the user chose another one. */
    fun left() = settle {
        known = if (since == 0L) places() else known and places()
    }

    /** Android answers with the new place a little after the change. */
    private fun settle(then: () -> Unit) {
        scope.launch {
            delay(3_000)
            then()
        }
    }

    /** Notes where the wallpaper is, unless an update still has to be looked at. */
    fun look() {
        when {
            since == 0L -> known = places()
            System.currentTimeMillis() - since >= PATIENCE -> check()
        }
    }

    /** Some time after an update. */
    fun check() {
        if (since == 0L) return
        val now = places()
        val gone = known and now.inv() != 0
        since = 0
        known = now
        when {
            !gone -> Unit
            notices.areNotificationsEnabled() && !visible() -> tell()
            else -> {
                notes.edit { putBoolean("lost", true) }
                _lost.value = true
            }
        }
    }

    fun heard() {
        notes.edit { remove("lost") }
        _lost.value = false
    }

    private fun tell() {
        notices.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.lost_channel), NotificationManager.IMPORTANCE_LOW))
        val text = context.getString(R.string.lost_notice)
        notices.notify(
            NOTICE,
            Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_image).setContentTitle(context.getString(R.string.lost_title))
                .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(page()).setAutoCancel(true)
                // Android would fold it with the one of the updates, and a touch would then only open the app.
                .setGroup(CHANNEL).build(),
        )
    }

    companion object {
        // After those of the updates.
        const val CHECK = 9003
        const val NOTICE = 9002
        const val CHANNEL = "wallpaper"

        /** Android gives up long before. */
        const val PATIENCE = 60_000L
    }
}

/** Looks at the wallpaper once Android had the time to bring it back. */
class GuardWork : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        (application as WallpapersApp).guard.check()
        return false
    }

    override fun onStopJob(params: JobParameters) = false
}
