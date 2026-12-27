package io.github.burnout293.wallpapers

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import io.github.burnout293.wallpapers.data.Importer
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.engine.SystemWallpaper
import io.github.burnout293.wallpapers.engine.WallpaperGuard
import io.github.burnout293.wallpapers.tiles.Route
import io.github.burnout293.wallpapers.tiles.TileSlots
import io.github.burnout293.wallpapers.update.UpdateHost
import io.github.burnout293.wallpapers.update.UpdateSetup
import io.github.burnout293.wallpapers.update.Updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class WallpapersApp : Application(), UpdateHost {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var store: LibraryStore
        private set
    lateinit var importer: Importer
        private set
    lateinit var tileSlots: TileSlots
        private set

    override lateinit var updates: Updates
        private set

    lateinit var guard: WallpaperGuard
        private set

    /** Screens of the app in front of the user. */
    private var shown = 0
    private var leftAt = 0L

    /** The panel that cuts a video is open. */
    var trimming = false

    override fun onCreate() {
        super.onCreate()
        store = LibraryStore(this, scope)
        importer = Importer(this, store, scope)
        tileSlots = TileSlots(this)
        scope.launch { store.library.map { it.settings.tiles }.distinctUntilChanged().collect(tileSlots::follow) }
        registerActivityLifecycleCallbacks(Screens())
        val main = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        fun pageOf(route: Route) = PendingIntent.getActivity(this, route.ordinal, MainActivity.intentFor(this, route), PendingIntent.FLAG_IMMUTABLE)
        guard = WallpaperGuard(
            this, main, { SystemWallpaper.places(this) }, { packageManager.getPackageInfo(packageName, 0).lastUpdateTime }, { shown > 0 }, { pageOf(Route.SET_WALLPAPER) },
        )
        guard.start()
        updates = Updates(
            this, main,
            UpdateSetup(
                getString(R.string.app_name), BuildConfig.VERSION_NAME, "burnout293/Sindry-Wallpapers", { "sindry-wallpapers-$it.apk" }, R.drawable.ic_image,
                visible = { shown > 0 }, busy = ::busy,
                page = { pageOf(Route.UPDATES) },
            ),
        )
        updates.start()
    }

    /** Installing closes the wallpaper for a moment: only while nobody looks, and never in the middle of something. */
    private fun busy(): Boolean {
        val cutting = trimming && (shown > 0 || SystemClock.elapsedRealtime() - leftAt < CUT_LEFT_OPEN)
        return getSystemService(PowerManager::class.java).isInteractive || importer.jobs.value.isNotEmpty() || cutting
    }

    private inner class Screens : ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            shown++
            guard.look()
        }

        override fun onActivityStopped(activity: Activity) {
            shown--
            leftAt = SystemClock.elapsedRealtime()
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private companion object {
        /** The wallpaper keeps the app alive for weeks: a panel forgotten open must not hold updates for ever. */
        const val CUT_LEFT_OPEN = 3_600_000L
    }
}
