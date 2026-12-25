package io.github.burnout293.wallpapers.engine

import io.github.burnout293.wallpapers.data.Adjustments
import io.github.burnout293.wallpapers.data.Fit

/** x' = a*x + c*y + tx ; y' = b*x + d*y + ty. */
data class Affine(val a: Float, val b: Float, val c: Float, val d: Float, val tx: Float, val ty: Float) {
    fun mapX(x: Float, y: Float) = a * x + c * y + tx
    fun mapY(x: Float, y: Float) = b * x + d * y + ty

    /** Column-major 3x3, as OpenGL expects it. */
    fun toMat3() = floatArrayOf(a, b, 0f, c, d, 0f, tx, ty, 1f)
}

/**
 * Where each point of the screen looks into the picture. Both spaces go from 0 to 1 with
 * the origin at the bottom left; outside 0..1, the picture is over and the screen is black.
 */
object FrameMath {
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 4f

    fun screenToPicture(
        screenWidth: Int,
        screenHeight: Int,
        pictureWidth: Int,
        pictureHeight: Int,
        adjustments: Adjustments,
    ): Affine {
        val (sx, sy) = visiblePart(screenWidth, screenHeight, pictureWidth, pictureHeight, adjustments)
        // In the picture as displayed, that is once turned and mirrored.
        val left = (1f - sx) / 2f * (1f + adjustments.panX)
        val bottom = (1f - sy) / 2f * (1f + adjustments.panY)
        val scaleX = if (adjustments.mirrored) -sx else sx
        val startX = if (adjustments.mirrored) 1f - left else left
        // u = scaleX*x + startX ; v = sy*y + bottom, then undo the quarter turns (clockwise).
        return when (adjustments.quarterTurns.mod(4)) {
            0 -> Affine(scaleX, 0f, 0f, sy, startX, bottom)
            1 -> Affine(0f, scaleX, -sy, 0f, 1f - bottom, startX)
            2 -> Affine(-scaleX, 0f, 0f, -sy, 1f - startX, 1f - bottom)
            else -> Affine(0f, -scaleX, sy, 0f, bottom, 1f - startX)
        }
    }

    /** Fraction of the picture seen across the width and the height of the screen (over 1: black bars). */
    fun visiblePart(
        screenWidth: Int,
        screenHeight: Int,
        pictureWidth: Int,
        pictureHeight: Int,
        adjustments: Adjustments,
    ): Pair<Float, Float> {
        val turned = adjustments.quarterTurns.mod(2) == 1
        val width = (if (turned) pictureHeight else pictureWidth).coerceAtLeast(1)
        val height = (if (turned) pictureWidth else pictureHeight).coerceAtLeast(1)
        val picture = width / height.toFloat()
        val screen = screenWidth.coerceAtLeast(1) / screenHeight.coerceAtLeast(1).toFloat()
        val wide = picture > screen
        val zoom = adjustments.zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        return if (wide == (adjustments.fit == Fit.FILL)) {
            screen / picture / zoom to 1f / zoom
        } else {
            1f / zoom to picture / screen / zoom
        }
    }

    /** Moves the picture with the finger: [dx], [dy] are fractions of the screen, y downwards. */
    fun dragged(
        adjustments: Adjustments,
        dx: Float,
        dy: Float,
        screenWidth: Int,
        screenHeight: Int,
        pictureWidth: Int,
        pictureHeight: Int,
    ): Adjustments {
        val (sx, sy) = visiblePart(screenWidth, screenHeight, pictureWidth, pictureHeight, adjustments)
        return adjustments.copy(
            panX = panAfter(adjustments.panX, -dx, sx),
            panY = panAfter(adjustments.panY, dy, sy),
        )
    }

    private fun panAfter(pan: Float, shift: Float, part: Float): Float {
        val room = (1f - part) / 2f
        if (kotlin.math.abs(room) < 0.002f) return pan
        return (pan + shift * part / room).coerceIn(-1f, 1f)
    }
}
