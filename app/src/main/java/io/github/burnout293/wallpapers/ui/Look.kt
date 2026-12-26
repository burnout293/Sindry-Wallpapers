package io.github.burnout293.wallpapers.ui

import android.app.WallpaperColors
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.scale
import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.data.LookStyle
import io.github.burnout293.wallpapers.data.Wallpaper

/** Colours of the interface, shared with Sindry Launcher. Text is always light, whatever the theme of the phone. */
@Immutable
data class Look(
    /** Panels lying on the picture; with [glass], the blurred picture shows through [veil] instead. */
    val page: Color,
    val sheet: Color,
    val card: Color,
    val accent: Color,
    val onAccent: Color,
    val dim: Color,
    val rule: Color,
    /** Behind the round buttons laid on the picture, and over the blurred picture. */
    val veil: Color,
    /** Over everything while a sheet is open. */
    val scrim: Color,
    val glass: Boolean = false,
) {
    companion object {
        /** [wallpaper]: main colour of the picture on screen, for [LookStyle.WALLPAPER]. */
        fun of(style: LookStyle, wallpaper: Int?): Look = when (style) {
            LookStyle.GLASS -> Look(
                page = Color(0xFF1A202D), sheet = Color(0xFF1A202D), card = Color.White.copy(alpha = .13f), accent = Color.White, onAccent = Color(0xFF131A24),
                // The launcher veils the home screen less: here a bright video may lie right behind the text.
                dim = Color.White.copy(alpha = .74f), rule = Color.White.copy(alpha = .16f), veil = Color(0xFF080B14).copy(alpha = .68f),
                scrim = Color(0xFF080B14).copy(alpha = .46f), glass = true,
            )
            LookStyle.INK -> Look(
                page = Color(0xFF18222D), sheet = Color(0xFF18222D), card = Color(0xFF24313E), accent = Color(0xFFFFC42E), onAccent = Color(0xFF16202B),
                dim = Color(0xFFA5B2BE), rule = Color(0xFF33424F), veil = Color(0xFF18222D).copy(alpha = .8f), scrim = Color(0xFF0C1219).copy(alpha = .5f),
            )
            LookStyle.WALLPAPER -> {
                val (hue, strength) = tint(wallpaper ?: 0xFF5B6CF0.toInt())
                fun tone(saturation: Float, lightness: Float) = Color.hsl(hue, saturation * strength, lightness)
                Look(
                    page = tone(.36f, .13f), sheet = tone(.36f, .13f), card = tone(.34f, .21f), accent = tone(.78f, .78f), onAccent = tone(.55f, .14f),
                    dim = tone(.24f, .76f), rule = tone(.32f, .29f), veil = tone(.36f, .13f).copy(alpha = .8f), scrim = tone(.4f, .08f).copy(alpha = .5f),
                )
            }
        }

        /** Hue of a colour, and how much of it to use: a grey picture must give a grey interface. */
        fun tint(color: Int): Pair<Float, Float> {
            val r = (color shr 16 and 0xFF) / 255f
            val g = (color shr 8 and 0xFF) / 255f
            val b = (color and 0xFF) / 255f
            val high = maxOf(r, g, b)
            val spread = high - minOf(r, g, b)
            if (spread < .02f) return 220f to 0f
            val hue = 60f * when (high) {
                r -> ((g - b) / spread).mod(6f)
                g -> (b - r) / spread + 2f
                else -> (r - g) / spread + 4f
            }
            return hue to (spread / high * 1.6f).coerceIn(.25f, 1f)
        }
    }
}

val LocalLook = compositionLocalOf { Look.of(LookStyle.GLASS, null) }

/** The colour Android itself would pick from this picture, or the main light of a scene. Reads a file: not on the main thread. */
fun mainColorOf(store: LibraryStore, wallpaper: Wallpaper): Int? {
    if (wallpaper.kind == Kind.SCENE) return wallpaper.adjustments.palette.main
    val options = BitmapFactory.Options().apply { inSampleSize = 4 }
    val thumbnail = BitmapFactory.decodeFile(store.thumbFile(wallpaper.id).path, options) ?: return null
    if (Build.VERSION.SDK_INT >= 27) return WallpaperColors.fromBitmap(thumbnail).primaryColor.toArgb()
    return thumbnail.scale(1, 1).getPixel(0, 0)
}
