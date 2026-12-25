package io.github.burnout293.wallpapers.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.burnout293.wallpapers.R

/** The yellow of trim handles in video editors: marks what is chosen, and nothing else. */
val Marker = Color(0xFFFFC42E)
val Ink = Color(0xFF16202B)

private val Light = lightColorScheme(
    primary = Marker,
    onPrimary = Ink,
    secondary = Ink,
    onSecondary = Color(0xFFF3F5F7),
    secondaryContainer = Color(0xFFDDE3E8),
    onSecondaryContainer = Ink,
    background = Color(0xFFF3F5F7),
    onBackground = Ink,
    surface = Color(0xFFF3F5F7),
    onSurface = Ink,
    onSurfaceVariant = Color(0xFF566370),
    surfaceVariant = Color(0xFFE4E9ED),
    surfaceContainer = Color(0xFFE9EDF0),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFDDE3E8),
    outline = Color(0xFF7B8894),
    outlineVariant = Color(0xFFCDD5DC),
    error = Color(0xFFB3352B),
    onError = Color.White,
    inverseSurface = Ink,
    inverseOnSurface = Color(0xFFF3F5F7),
)

private val Dark = darkColorScheme(
    primary = Marker,
    onPrimary = Ink,
    secondary = Color(0xFFEAF0F5),
    onSecondary = Ink,
    secondaryContainer = Color(0xFF314150),
    onSecondaryContainer = Color(0xFFEAF0F5),
    background = Color(0xFF18222D),
    onBackground = Color(0xFFEAF0F5),
    surface = Color(0xFF18222D),
    onSurface = Color(0xFFEAF0F5),
    onSurfaceVariant = Color(0xFF9DABB8),
    surfaceVariant = Color(0xFF24313E),
    surfaceContainer = Color(0xFF1F2B37),
    surfaceContainerHigh = Color(0xFF24313E),
    surfaceContainerHighest = Color(0xFF314150),
    outline = Color(0xFF7A8997),
    outlineVariant = Color(0xFF364655),
    error = Color(0xFFFF9B8F),
    onError = Ink,
    inverseSurface = Color(0xFFEAF0F5),
    inverseOnSurface = Ink,
)

@OptIn(ExperimentalTextApi::class)
private fun archivo(weight: Int, width: Float) = Font(
    R.font.archivo,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)

/** One typeface, whose width changes like the format of a picture: wide for titles, narrow for captions. */
private val Regular = FontFamily(archivo(400, 100f), archivo(500, 100f), archivo(600, 100f))
private val Wide = FontFamily(archivo(600, 122f))
private val Narrow = FontFamily(archivo(500, 82f))

private val Type = Typography(
    headlineMedium = TextStyle(fontFamily = Wide, fontWeight = FontWeight(600), fontSize = 24.sp, lineHeight = 29.sp),
    titleLarge = TextStyle(fontFamily = Wide, fontWeight = FontWeight(600), fontSize = 19.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontFamily = Regular, fontWeight = FontWeight(600), fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Regular, fontWeight = FontWeight(600), fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Regular, fontWeight = FontWeight(400), fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = Regular, fontWeight = FontWeight(400), fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Regular, fontWeight = FontWeight(400), fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Regular, fontWeight = FontWeight(600), fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Narrow, fontWeight = FontWeight(500), fontSize = 13.sp, lineHeight = 17.sp),
    labelSmall = TextStyle(fontFamily = Narrow, fontWeight = FontWeight(500), fontSize = 12.sp, lineHeight = 15.sp),
)

@Composable
fun WallpapersTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (isSystemInDarkTheme()) Dark else Light,
    typography = Type,
    shapes = Shapes(
        extraSmall = RoundedCornerShape(3.dp),
        small = RoundedCornerShape(6.dp),
        medium = RoundedCornerShape(8.dp),
        large = RoundedCornerShape(12.dp),
        extraLarge = RoundedCornerShape(16.dp),
    ),
    content = content,
)
