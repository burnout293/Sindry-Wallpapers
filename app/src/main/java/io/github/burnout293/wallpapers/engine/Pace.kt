package io.github.burnout293.wallpapers.engine

import io.github.burnout293.wallpapers.data.LowBatteryAction
import io.github.burnout293.wallpapers.data.Settings

data class Battery(val percent: Int = 100, val charging: Boolean = false, val saver: Boolean = false)

/** How a wallpaper should run right now. */
data class Pace(val moving: Boolean, val maxFps: Int)

const val SLOW_FPS = Settings.ECO_FPS

fun paceFor(settings: Settings, battery: Battery): Pace {
    val low = battery.saver || (!battery.charging && battery.percent <= settings.lowBatteryPercent)
    return when {
        !low || settings.lowBatteryAction == LowBatteryAction.IGNORE -> Pace(true, settings.maxFps)
        settings.lowBatteryAction == LowBatteryAction.SLOW -> Pace(true, minOf(SLOW_FPS, settings.maxFps))
        else -> Pace(false, settings.maxFps)
    }
}
