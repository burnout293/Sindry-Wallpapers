package io.github.burnout293.wallpapers.engine

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.ViewConfiguration
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import io.github.burnout293.wallpapers.WallpapersApp
import io.github.burnout293.wallpapers.data.DoubleTap
import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.Wallpaper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The wallpaper as Android runs it: one engine per place it is shown (home, lock, system preview). */
class LiveWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = LiveEngine()

    private data class Presence(val visible: Boolean = false, val locked: Boolean = false, val musicPlaying: Boolean = false)

    @OptIn(ExperimentalCoroutinesApi::class)
    private inner class LiveEngine : Engine() {
        private val scope = MainScope()
        private val store = (application as WallpapersApp).store
        private val renderer = WallpaperRenderer(this@LiveWallpaperService, store)

        private val presence = MutableStateFlow(Presence())
        // Android's own preview always moves.
        private val pausedByUser get() = if (isPreview) flowOf(false) else store.paused
        private var hiddenSince = 0L

        private val taps = DoubleTapDetector(
            ViewConfiguration.get(this@LiveWallpaperService).scaledTouchSlop * 2f,
            ::onDoubleTap,
        )

        private val unlockReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                presence.value = presence.value.copy(locked = false)
            }
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            if (!isPreview) (application as WallpapersApp).guard.arrived()
            ContextCompat.registerReceiver(
                this@LiveWallpaperService, unlockReceiver,
                IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED,
            )

            // The battery is watched only while the wallpaper is on screen.
            val battery = presence.map { it.visible }.distinctUntilChanged()
                .flatMapLatest { if (it) batteryFlow(this@LiveWallpaperService) else emptyFlow() }
                .onStart { emit(Battery()) }

            scope.launch {
                combine(store.library, presence, battery, pausedByUser) { library, presence, battery, paused ->
                    val pace = paceFor(library.settings, battery)
                    RenderOrder(
                        wallpaper = library.active,
                        visible = presence.visible,
                        moving = pace.moving && !paused,
                        maxFps = pace.maxFps,
                        // No sound over the user's music, nor on a locked phone.
                        audible = !presence.locked && !presence.musicPlaying,
                    )
                }.distinctUntilChanged().collect(renderer::submit)
            }
            scope.launch {
                store.library.map { it.settings.doubleTap }.distinctUntilChanged()
                    .collect { setTouchEventsEnabled(it != DoubleTap.NOTHING) }
            }
            scope.launch {
                store.library.map { library -> library.active?.let { it.id to it.adjustments.palette } }
                    .distinctUntilChanged()
                    .collect { if (Build.VERSION.SDK_INT >= 27) notifyColorsChanged() }
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            val now = SystemClock.elapsedRealtime()
            presence.value = if (visible) {
                Presence(
                    visible = true,
                    locked = getSystemService<KeyguardManager>()?.isKeyguardLocked == true,
                    // Just after being hidden, the sound heard could still be our own.
                    musicPlaying = if (now - hiddenSince < 2_000) {
                        presence.value.musicPlaying
                    } else {
                        getSystemService<AudioManager>()?.isMusicActive == true
                    },
                )
            } else {
                hiddenSince = now
                presence.value.copy(visible = false)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            renderer.attach(holder.surface, width, height)
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) = renderer.redraw()

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            renderer.detach()
            super.onSurfaceDestroyed(holder)
        }

        override fun onTouchEvent(event: MotionEvent) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> taps.onTouchDown(event.eventTime, event.rawX, event.rawY)
                MotionEvent.ACTION_UP -> taps.onTouchUp(event.eventTime, event.rawX, event.rawY)
            }
        }

        override fun onCommand(action: String?, x: Int, y: Int, z: Int, extras: Bundle?, resultRequested: Boolean): Bundle? {
            if (action == WallpaperManager.COMMAND_TAP) {
                taps.onLauncherTap(SystemClock.uptimeMillis(), x.toFloat(), y.toFloat())
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private fun onDoubleTap() {
            if (isPreview || presence.value.locked) return
            when (store.library.value.settings.doubleTap) {
                DoubleTap.NEXT -> store.activateNext()
                DoubleTap.PAUSE -> store.paused.update { !it }
                DoubleTap.NOTHING -> Unit
            }
        }

        /** Lets Android match its own colours (Material You) to the wallpaper. */
        @RequiresApi(27)
        override fun onComputeColors(): WallpaperColors? = store.library.value.active?.let(::colorsOf)

        @RequiresApi(27)
        private fun colorsOf(wallpaper: Wallpaper): WallpaperColors? {
            if (wallpaper.kind == Kind.SCENE) {
                val palette = wallpaper.adjustments.palette
                fun color(rgb: Int) = Color.valueOf(rgb or 0xFF000000.toInt())
                return WallpaperColors(color(palette.a), color(palette.b), color(palette.base))
            }
            val options = BitmapFactory.Options().apply { inSampleSize = 4 }
            val thumbnail = BitmapFactory.decodeFile(store.thumbFile(wallpaper.id).path, options) ?: return null
            return WallpaperColors.fromBitmap(thumbnail)
        }

        override fun onDestroy() {
            if (!isPreview) (application as WallpapersApp).guard.left()
            unregisterReceiver(unlockReceiver)
            scope.cancel()
            renderer.release()
            super.onDestroy()
        }
    }
}
