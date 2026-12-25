package io.github.burnout293.wallpapers.engine

import kotlin.math.hypot

/**
 * Finds double taps on the home screen.
 *
 * Launchers tell the wallpaper about a tap on an empty spot, but not all of them do. Raw
 * touches always come, including those made on icons. So raw touches are used only until
 * the launcher has shown that it announces its taps.
 */
class DoubleTapDetector(private val slopPx: Float, private val onDoubleTap: () -> Unit) {
    private var launcherAnnouncesTaps = false
    private var lastTime = Long.MIN_VALUE / 2
    private var lastX = 0f
    private var lastY = 0f
    private var downTime = 0L
    private var downX = 0f
    private var downY = 0f

    fun onLauncherTap(time: Long, x: Float, y: Float) {
        if (!launcherAnnouncesTaps) {
            // The touch of this very tap has already been counted: start afresh.
            launcherAnnouncesTaps = true
            lastTime = Long.MIN_VALUE / 2
        }
        tap(time, x, y)
    }

    fun onTouchDown(time: Long, x: Float, y: Float) {
        downTime = time
        downX = x
        downY = y
    }

    fun onTouchUp(time: Long, x: Float, y: Float) {
        if (launcherAnnouncesTaps) return
        if (time - downTime > TAP_MAX_MS || hypot(x - downX, y - downY) > slopPx) return
        tap(time, x, y)
    }

    private fun tap(time: Long, x: Float, y: Float) {
        if (time - lastTime <= DOUBLE_TAP_MS && hypot(x - lastX, y - lastY) <= slopPx * 4) {
            lastTime = Long.MIN_VALUE / 2
            onDoubleTap()
        } else {
            lastTime = time
            lastX = x
            lastY = y
        }
    }

    private companion object {
        const val TAP_MAX_MS = 220L
        const val DOUBLE_TAP_MS = 320L
    }
}
