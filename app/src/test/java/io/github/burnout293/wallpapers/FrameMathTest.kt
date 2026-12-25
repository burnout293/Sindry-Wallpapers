package io.github.burnout293.wallpapers

import io.github.burnout293.wallpapers.data.Adjustments
import io.github.burnout293.wallpapers.data.Fit
import io.github.burnout293.wallpapers.engine.Affine
import io.github.burnout293.wallpapers.engine.FrameMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Points are (x, y) from 0 to 1, origin at the bottom left, on the screen and in the picture. */
class FrameMathTest {
    private fun Affine.check(x: Float, y: Float, px: Float, py: Float) {
        assertEquals("x of ($x, $y)", px, mapX(x, y), 0.001f)
        assertEquals("y of ($x, $y)", py, mapY(x, y), 0.001f)
    }

    private fun place(pictureWidth: Int, pictureHeight: Int, a: Adjustments = Adjustments()) =
        FrameMath.screenToPicture(1000, 2000, pictureWidth, pictureHeight, a)

    @Test fun `same shape fills the screen exactly`() {
        val place = place(540, 1080)
        place.check(0f, 0f, 0f, 0f)
        place.check(1f, 1f, 1f, 1f)
    }

    @Test fun `a landscape video fills a portrait screen by losing its sides`() {
        // 2:1 picture on a 1:2 screen: a quarter of the width remains, centred.
        val place = place(2000, 1000)
        place.check(0f, 0f, 0.375f, 0f)
        place.check(1f, 1f, 0.625f, 1f)
    }

    @Test fun `containing a landscape video leaves bars above and below`() {
        val place = place(2000, 1000, Adjustments(fit = Fit.CONTAIN))
        assertEquals(0f, place.mapX(0f, 0.5f), 0.001f)
        assertEquals(1f, place.mapX(1f, 0.5f), 0.001f)
        assertTrue("bottom is outside the picture", place.mapY(0.5f, 0f) < -0.5f)
        place.check(0.5f, 0.5f, 0.5f, 0.5f)
    }

    @Test fun `pan reaches the edges of the picture and never goes past them`() {
        place(2000, 1000, Adjustments(panX = -1f)).check(0f, 0f, 0f, 0f)
        place(2000, 1000, Adjustments(panX = 1f)).check(1f, 0f, 1f, 0f)
    }

    @Test fun `a quarter turn is clockwise`() {
        // The top left corner of the picture goes to the top right of the screen.
        val place = place(1080, 540, Adjustments(quarterTurns = 1))
        place.check(1f, 1f, 0f, 1f)
        place.check(0f, 1f, 0f, 0f)
        place.check(0f, 0f, 1f, 0f)
    }

    @Test fun `four quarter turns come back to the start`() {
        assertEquals(place(300, 700), place(300, 700, Adjustments(quarterTurns = 4)))
        place(540, 1080, Adjustments(quarterTurns = 2)).check(0f, 0f, 1f, 1f)
        place(1080, 540, Adjustments(quarterTurns = 3)).check(0f, 0f, 0f, 1f)
    }

    @Test fun `mirror swaps left and right only`() {
        val place = place(540, 1080, Adjustments(mirrored = true))
        place.check(0f, 0f, 1f, 0f)
        place.check(1f, 1f, 0f, 1f)
    }

    @Test fun `zoom shows the centre`() {
        val place = place(540, 1080, Adjustments(zoom = 2f))
        place.check(0f, 0f, 0.25f, 0.25f)
        place.check(1f, 1f, 0.75f, 0.75f)
    }

    @Test fun `the picture follows the finger`() {
        for (start in listOf(Adjustments(zoom = 2f), Adjustments(zoom = 2f, mirrored = true), Adjustments(zoom = 3f, quarterTurns = 1))) {
            val before = place(540, 1080, start)
            val after = place(540, 1080, FrameMath.dragged(start, 0.1f, 0.05f, 1000, 2000, 540, 1080))
            // What was under the finger at (0.4, 0.6) is now 0.1 to the right and 0.05 lower.
            after.check(0.5f, 0.55f, before.mapX(0.4f, 0.6f), before.mapY(0.4f, 0.6f))
        }
    }

    @Test fun `dragging stops at the edge`() {
        val a = FrameMath.dragged(Adjustments(zoom = 2f), 5f, 5f, 1000, 2000, 540, 1080)
        assertEquals(-1f, a.panX)
        assertEquals(1f, a.panY)
    }

    @Test fun `dragging does nothing when the whole picture is already visible`() {
        assertEquals(Adjustments(), FrameMath.dragged(Adjustments(), 0.3f, 0.3f, 1000, 2000, 540, 1080))
    }
}
