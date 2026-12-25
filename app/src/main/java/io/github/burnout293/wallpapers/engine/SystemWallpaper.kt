package io.github.burnout293.wallpapers.engine

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build

object SystemWallpaper {
    /** True when Android is currently showing our wallpaper, on the home or the lock screen. */
    fun isInPlace(context: Context): Boolean {
        val manager = WallpaperManager.getInstance(context)
        fun ours(info: android.app.WallpaperInfo?) = info?.packageName == context.packageName
        if (ours(manager.wallpaperInfo)) return true
        return Build.VERSION.SDK_INT >= 34 && ours(manager.getWallpaperInfo(WallpaperManager.FLAG_LOCK))
    }

    /** Only Android may set a live wallpaper: opens its confirmation screen. False if the phone has none. */
    fun askToSet(context: Context): Boolean {
        val service = ComponentName(context, LiveWallpaperService::class.java)
        val attempts = listOf(
            Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, service),
            // Some phones only have the list of live wallpapers.
            Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER),
        )
        return attempts.any {
            try {
                context.startActivity(it)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }
    }
}
