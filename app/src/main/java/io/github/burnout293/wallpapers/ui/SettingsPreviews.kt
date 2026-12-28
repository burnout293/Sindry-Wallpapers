package io.github.burnout293.wallpapers.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.LookStyle
import io.github.burnout293.wallpapers.data.TileConfig
import io.github.burnout293.wallpapers.tiles.drawable
import io.github.burnout293.wallpapers.tiles.shownName

// Drawn for the eye only: the screen reader gets the names of the choices.

/** The previews are drawn as if the screen were 120 wide. */
private const val WIDE = 120f
private const val HIGH = 216f
private val CORNERS = RoundedCornerShape(12.dp)

@Composable
private fun Phone(modifier: Modifier = Modifier, draw: DrawScope.() -> Unit) =
    Canvas(modifier.fillMaxWidth().aspectRatio(WIDE / HIGH).clip(CORNERS).border(1.dp, LocalLook.current.rule, CORNERS)) {
        scale(size.width / WIDE, Offset.Zero) { draw() }
    }

/** The studio in small, as [style] would show it. */
@Composable
fun LookPreview(style: LookStyle, mainColor: Int?) {
    val look = remember(style, mainColor) { Look.of(style, mainColor) }
    Phone {
        waves(mainColor)
        listOf(76f, 92f, 108f).forEach { drawCircle(look.veil, 6f, Offset(it, 13f)) }
        bar(8f, 122f, 54f, 6f, Color.White)
        // The panel, with the main button, the other one, and the wallpapers.
        drawRect(if (look.glass) look.veil else look.page, Offset(0f, 138f), Size(WIDE, HIGH - 138f))
        bar(8f, 146f, 68f, 17f, look.accent, 4f)
        bar(22f, 153f, 40f, 3f, look.onAccent)
        bar(80f, 146f, 32f, 17f, look.card, 4f)
        bar(87f, 153f, 18f, 3f, Color.White)
        bar(8f, 171f, 27f, 38f, look.accent, 5f)
        listOf(11f, 41f, 68f, 95f).forEachIndexed { i, x -> bar(x, 174f, if (i == 0) 21f else 23f, 32f, if (i == 0) look.sheet else look.card, 3f) }
    }
}

private fun DrawScope.bar(x: Float, y: Float, wide: Float, high: Float, color: Color, round: Float = high / 2) =
    drawRoundRect(color, Offset(x, y), Size(wide, high), CornerRadius(round))

/** Waves in the main colour of the wallpaper chosen. */
private fun DrawScope.waves(mainColor: Int?) {
    val (hue, strength) = Look.tint(mainColor ?: 0xFF5B6CF0.toInt())
    fun tone(turn: Float, light: Float) = Color.hsl((hue + turn).mod(360f), .5f * strength, light)
    fun wave(color: Color, y: Float) = drawPath(
        Path().apply {
            moveTo(0f, y)
            cubicTo(24f, y - 22f, 42f, y + 18f, 66f, y)
            cubicTo(86f, y - 16f, 102f, y - 14f, WIDE, y - 4f)
            lineTo(WIDE, HIGH)
            lineTo(0f, HIGH)
            close()
        },
        color,
    )
    drawRect(tone(0f, .56f), size = Size(WIDE, HIGH))
    wave(tone(24f, .46f), 74f)
    wave(tone(-24f, .38f), 118f)
    wave(tone(0f, .24f), 164f)
}

/** The same wallpaper on the home screen and on the lock screen. */
@Composable
fun ScreensPreview(mainColor: Int?) = Row(
    Modifier.widthIn(max = 340.dp).fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 16.dp).clearAndSetSemantics { },
    horizontalArrangement = Arrangement.spacedBy(18.dp),
) {
    @Composable
    fun Screen(name: Int, clockAt: Float, clockHigh: Float, draw: DrawScope.() -> Unit) = Column(
        Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Phone {
            waves(mainColor)
            clock(clockAt, clockHigh)
            draw()
        }
        Explanation(stringResource(name))
    }
    Screen(R.string.lock_home, 30f, 15f) {
        repeat(4) { column -> repeat(2) { row -> drawCircle(Color.White, 6.5f, Offset(21f + column * 26f, 158f + row * 34f)) } }
    }
    Screen(R.string.lock_lock, 44f, 24f) {
        listOf(22f, 98f).forEach { drawCircle(Color.White.copy(alpha = .35f), 8f, Offset(it, 196f)) }
        bar(42f, 206f, 36f, 2.5f, Color.White)
    }
}

/** 12:30 in seven strokes a digit: a text would follow the size chosen in Android, and leave the drawing. */
private fun DrawScope.clock(top: Float, high: Float) {
    val wide = high * .52f
    val gap = high * .3f
    val thick = high * .13f
    val total = wide * 4 + gap * 4
    // Top, upper left, upper right, middle, lower left, lower right, bottom.
    val one = "..#..#."
    val two = "#.###.#"
    val three = "#.##.##"
    val zero = "###.###"
    fun digit(x: Float, on: String) {
        val half = high / 2
        val lines = listOf(
            Offset(0f, 0f) to Offset(wide, 0f), Offset(0f, 0f) to Offset(0f, half), Offset(wide, 0f) to Offset(wide, half),
            Offset(0f, half) to Offset(wide, half), Offset(0f, half) to Offset(0f, high), Offset(wide, half) to Offset(wide, high), Offset(0f, high) to Offset(wide, high),
        )
        lines.forEachIndexed { i, (from, to) ->
            if (on[i] == '#') drawLine(Color.White, from + Offset(x, top), to + Offset(x, top), thick, StrokeCap.Round)
        }
    }
    // The strokes of the one are on the right of its place.
    var x = (WIDE - total - wide) / 2
    listOf(one, two, null, three, zero).forEach { on ->
        if (on == null) {
            listOf(.3f, .7f).forEach { drawCircle(Color.White, thick * .6f, Offset(x, top + high * it)) }
            x += gap
        } else {
            digit(x, on)
            x += wide + gap
        }
    }
}

/** The panel of Android, with [tiles] among those of the phone; dashed while they are not added. Its words stay whole even with the largest text. */
@Composable
fun PanelPreview(tiles: List<Pair<TileConfig, Boolean>>) {
    val density = LocalDensity.current
    val resources = LocalResources.current
    val look = LocalLook.current
    val plain = Color(0xFF8D98A8)
    val all = buildList<@Composable (Modifier) -> Unit> {
        add { PanelTile(R.drawable.ic_wifi, stringResource(R.string.panel_wifi), plain, it.background(Color(0xFF232A36), PANEL_TILE)) }
        add { PanelTile(R.drawable.ic_bluetooth, stringResource(R.string.panel_bluetooth), plain, it.background(Color(0xFF232A36), PANEL_TILE)) }
        tiles.forEach { (tile, added) ->
            add {
                PanelTile(
                    tile.drawable, tile.shownName(resources), if (added) look.onAccent else Color.White,
                    if (added) it.background(look.accent, PANEL_TILE) else it.drawBehind {
                        val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                        drawRoundRect(look.dim, cornerRadius = CornerRadius(28.dp.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = dashes))
                    },
                )
            }
        }
        if (tiles.size % 2 == 1) add { PanelTile(R.drawable.ic_torch, stringResource(R.string.panel_torch), plain, it.background(Color(0xFF232A36), PANEL_TILE)) }
    }
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f))) {
        Column(
            Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp).background(Color(0xFF0B0F17), RoundedCornerShape(18.dp)).padding(14.dp).clearAndSetSemantics { },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            all.chunked(2).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { line.forEach { tile -> Box(Modifier.weight(1f)) { tile(Modifier.fillMaxWidth()) } } }
            }
        }
    }
}

private val PANEL_TILE = RoundedCornerShape(28.dp)

@Composable
private fun PanelTile(@DrawableRes glyph: Int, name: String, ink: Color, modifier: Modifier) = Row(
    modifier.heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Glyph(glyph, null, size = 20.dp, tint = ink)
    Text(name, style = Type.small, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
}
