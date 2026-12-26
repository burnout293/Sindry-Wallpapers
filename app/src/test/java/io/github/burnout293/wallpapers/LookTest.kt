package io.github.burnout293.wallpapers

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.LookStyle
import io.github.burnout293.wallpapers.data.Palette
import io.github.burnout293.wallpapers.ui.Look
import io.github.burnout293.wallpapers.ui.SoftBlur
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + .05f) / (low + .05f)
    }

    private fun assertReadable(name: String, look: Look, surface: Color) {
        for ((text, on) in listOf(Color.White to surface, look.dim.compositeOver(surface) to surface, Color.White to look.card.compositeOver(surface), look.onAccent to look.accent)) {
            assertTrue("$name: ${contrast(text, on)}", contrast(text, on) >= 4.5f)
        }
    }

    @Test fun `text stays readable on glass over a white video`() {
        val look = Look.of(LookStyle.GLASS, null)
        assertReadable("glass", look, look.veil.compositeOver(Color.White))
        assertReadable("sheet", look, look.sheet)
    }

    @Test fun `text stays readable in the other appearances`() {
        assertReadable("ink", Look.of(LookStyle.INK, null), Look.of(LookStyle.INK, null).page)
        val colors = Palette.entries.flatMap { listOf(it.a, it.b, it.c) } + listOf(0xFFFFFF, 0x000000, 0x808080, 0xFFFF00, 0x0000FF)
        for (color in colors) Look.of(LookStyle.WALLPAPER, color).let { assertReadable(color.toString(16), it, it.page) }
    }

    @Test fun `the dusk gives a pink interface, the other scenes keep their first light`() {
        assertTrue(Look.tint(Palette.CREPUSCULE.main).first in 300f..340f)
        for (palette in Palette.entries - Palette.CREPUSCULE) assertEquals(palette.a, palette.main)
    }

    @Test fun `a library written by 0_1 opens in glass and keeps its settings`() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val settings = json.decodeFromString<Library>("""{"settings":{"maxFps":60,"doubleTap":"PAUSE"}}""").settings
        assertEquals(LookStyle.GLASS, settings.look)
        assertEquals(60, settings.maxFps)
    }
}

class SoftBlurTest {
    @Test fun `a plain picture stays the same`() {
        val blur = SoftBlur(12, 20)
        blur.pixels.fill(0xFF336699.toInt())
        blur.next()
        assertTrue(blur.pixels.all { it == 0xFF336699.toInt() })
    }

    @Test fun `a spark spreads evenly, then fades in without a jump`() {
        val blur = SoftBlur(41, 41)
        fun picture(center: Int) { blur.pixels.fill(0xFF000000.toInt()); blur.pixels[20 * 41 + 20] = center }
        picture(0xFF000000.toInt()); blur.next()
        // White over a whole square, to survive the rounding.
        fun square() { blur.pixels.fill(0xFF000000.toInt()); for (y in 15..25) for (x in 15..25) blur.pixels[y * 41 + x] = -1 }
        square(); blur.next()
        val early = blur.pixels[20 * 41 + 20] and 0xFF
        repeat(20) { square(); blur.next() }
        fun at(x: Int, y: Int) = blur.pixels[y * 41 + x] and 0xFF
        assertTrue(early in 1 until at(20, 20))
        assertEquals(at(12, 20), at(28, 20))
        assertEquals(at(20, 12), at(20, 28))
        assertTrue(at(12, 20) in 1 until at(20, 20))
        square(); assertTrue(blur.next() < 1f)
    }
}
