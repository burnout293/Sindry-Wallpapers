package io.github.burnout293.wallpapers.ui

import android.content.Context
import android.content.res.Resources
import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.Wallpaper
import java.util.Locale
import kotlin.math.roundToInt

fun formatTime(ms: Long): String {
    val seconds = (ms / 1000f).roundToInt()
    val (hours, minutes) = seconds / 3600 to seconds / 60 % 60
    return if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds % 60)
    else String.format(Locale.ROOT, "%d:%02d", minutes, seconds % 60)
}

/** 1.5 or 1,5, as the phone writes numbers. */
fun formatFactor(value: Float, decimals: Int): String = String.format(Locale.getDefault(), "%.${decimals}f", value)

fun formatSize(context: Context, bytes: Long): String = Formatter.formatShortFileSize(context, bytes)

fun titleOf(resources: Resources, wallpaper: Wallpaper): String = when {
    wallpaper.title.isNotBlank() -> wallpaper.title
    wallpaper.id == Library.RAIN -> resources.getString(R.string.scene_rain)
    else -> resources.getString(R.string.scene_aurora)
}

@Composable
fun titleOf(wallpaper: Wallpaper): String = titleOf(LocalResources.current, wallpaper)

fun listName(resources: Resources, library: Library, listId: String): String = when (listId) {
    Library.FAVORITES -> resources.getString(R.string.list_favorites)
    else -> library.playlist(listId)?.name ?: resources.getString(R.string.list_all)
}

@Composable
fun detailOf(wallpaper: Wallpaper): String = when (wallpaper.kind) {
    Kind.SCENE -> stringResource(R.string.kind_scene)
    Kind.IMAGE -> stringResource(R.string.kind_image, wallpaper.width, wallpaper.height)
    Kind.GIF -> stringResource(R.string.kind_gif, formatTime(wallpaper.durationMs), wallpaper.width, wallpaper.height)
    Kind.VIDEO -> stringResource(R.string.kind_video, formatTime(wallpaper.durationMs), wallpaper.width, wallpaper.height)
}
