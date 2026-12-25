package io.github.burnout293.wallpapers.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.burnout293.wallpapers.R

@OptIn(ExperimentalTextApi::class)
private fun archivo(weight: Int, width: Float) = Font(
    R.font.archivo, weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)

/** One typeface whose width changes with its part, as in Sindry Launcher: wide for titles. */
object Type {
    private val regular = FontFamily(archivo(400, 100f), archivo(500, 100f), archivo(600, 100f))
    private val wide = FontFamily(archivo(640, 113f))
    private val onPicture = Shadow(Color.Black.copy(alpha = .4f), Offset(0f, 2f), 8f)

    val title = TextStyle(Color.White, 26.sp, FontWeight(640), fontFamily = wide, lineHeight = 30.sp)
    val heading = TextStyle(Color.White, 20.sp, FontWeight(640), fontFamily = wide, lineHeight = 25.sp)
    val section = TextStyle(Color.White, 17.6.sp, FontWeight(600), fontFamily = regular, lineHeight = 22.sp)
    val strong = TextStyle(Color.White, 16.sp, FontWeight(600), fontFamily = regular, lineHeight = 21.sp)
    val body = TextStyle(Color.White, 16.sp, FontWeight(400), fontFamily = regular, lineHeight = 22.sp)
    val label = TextStyle(Color.White, 15.sp, FontWeight(600), fontFamily = regular, lineHeight = 20.sp)
    val smallStrong = TextStyle(Color.White, 14.sp, FontWeight(600), fontFamily = regular, lineHeight = 19.sp)
    val small = TextStyle(Color.White, 14.sp, FontWeight(400), fontFamily = regular, lineHeight = 19.sp)
    val caption = TextStyle(Color.White, 12.sp, FontWeight(500), fontFamily = regular, lineHeight = 15.sp)
    val titleOnPicture = title.copy(shadow = onPicture)
    val smallOnPicture = small.copy(shadow = onPicture)
}

@Composable
fun WallpapersTheme(look: Look, content: @Composable () -> Unit) = CompositionLocalProvider(LocalLook provides look) {
    MaterialTheme(darkColorScheme(primary = look.accent, onPrimary = look.onAccent, surface = look.sheet), content = content)
}
