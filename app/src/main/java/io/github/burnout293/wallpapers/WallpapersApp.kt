package io.github.burnout293.wallpapers

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import io.github.burnout293.wallpapers.data.Importer
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.engine.SystemWallpaper
import io.github.burnout293.wallpapers.engine.WallpaperGuard
import io.github.burnout293.wallpapers.link.Crashes
import io.github.burnout293.wallpapers.link.Hub
import io.github.burnout293.wallpapers.tiles.Route
import io.github.burnout293.wallpapers.tiles.TileSlots
import io.github.burnout293.wallpapers.update.UpdateHost
import io.github.burnout293.wallpapers.update.UpdateSetup
import io.github.burnout293.wallpapers.update.Updates
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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

    lateinit var backups: Backups
        private set
    lateinit var sharedLook: SharedLook
        private set

    /** Screens of the app in front of the user. Also read by Sindry Core, on a thread of its own. */
    @Volatile private var shown = 0
    @Volatile private var leftAt = 0L

    /** The panel that cuts a video is open. */
    @Volatile var trimming = false

    override fun onCreate() {
        super.onCreate()
        Crashes.watch(this, BuildConfig.VERSION_NAME)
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
                relays = { Hub.relays(this) }, relayed = { Hub.relayed(this) },
            ),
        )
        updates.start()
        backups = Backups(store, updates)
        sharedLook = SharedLook(this, main)
        sharedLook.ask()
        ready.countDown()
    }

    private val ready = CountDownLatch(1)

    /** Waits for [onCreate], from another thread. */
    fun awaitReady() = check(ready.await(READY, TimeUnit.SECONDS)) { "Not started yet" }

    /** Installing closes the wallpaper for a moment: only while nobody looks, and never in the middle of something. */
    private fun busy() = getSystemService(PowerManager::class.java).isInteractive || cut() != null

    /** What closing the app would cut. */
    private fun cut() = when {
        importer.jobs.value.isNotEmpty() -> "un import est en cours"
        trimming && (shown > 0 || SystemClock.elapsedRealtime() - leftAt < CUT_LEFT_OPEN) -> "une découpe est ouverte"
        else -> null
    }

    /** Why Sindry Core must not install a new version now, read after "Pas maintenant : ". It looks at the screen itself. */
    fun doing() = cut() ?: if (shown > 0) "l’appli est ouverte" else null

    /** The state of the app for Sindry Core. No title of a wallpaper nor of a list: it is made to be copied. */
    fun describe(): List<String> {
        val library = store.library.value
        return listOf(
            "Fond animé : " + if (SystemWallpaper.isInPlace(this)) "en place" else "pas en place",
            "Fonds : ${library.wallpapers.size}, dont ${library.members(Library.FAVORITES).size} en favoris",
            "Fluidité : ${library.settings.maxFps} images/s",
        )
    }

    private inner class Screens : ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            shown++
            guard.look()
            updates.askRelay()
            sharedLook.ask()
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

        /** In seconds: less than what Core waits for an answer. */
        const val READY = 3L
    }
}
