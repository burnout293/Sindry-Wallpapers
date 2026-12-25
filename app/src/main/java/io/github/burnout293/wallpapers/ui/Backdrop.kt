package io.github.burnout293.wallpapers.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The picture of the studio, blurred, to lay glass on it.
 *
 * Android only blurs what is behind a window, not what plays inside it. A tiny copy of the preview, blurred and
 * then stretched, looks the same, costs next to nothing, and works on every phone, even while it saves energy.
 */
@Stable
class Backdrop {
    var image by mutableStateOf<ImageBitmap?>(null)
        private set

    /** Whether some glass is on screen: without any, nothing is copied. */
    var wanted = false
        set(value) {
            field = value
            if (value) view?.let(::onFrame)
        }

    private var view: TextureView? = null
    private var last = 0L
    private var waiting = false
    private var shot: Bitmap? = null
    private var blur: SoftBlur? = null
    // One is written while the other may still be on its way to the screen.
    private var pages = emptyArray<Bitmap>()
    private var turn = 0

    /** The preview has just changed. */
    fun onFrame(source: TextureView) {
        view = source
        if (!wanted || waiting) return
        waiting = true
        source.postDelayed({
            waiting = false
            if (wanted && source.isAvailable && source.width > 0 && source.height > 0) take(source)
        }, (last + PERIOD_MS - SystemClock.uptimeMillis()).coerceIn(0, PERIOD_MS))
    }

    private fun take(source: TextureView) {
        last = SystemClock.uptimeMillis()
        val ratio = SHORT_EDGE / min(source.width, source.height).toFloat()
        val width = (source.width * ratio).roundToInt()
        val height = (source.height * ratio).roundToInt().coerceAtMost(SHORT_EDGE * 6)
        val copy = shot?.takeIf { it.width == width && it.height == height } ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            shot = it
            blur = SoftBlur(width, height)
            pages = Array(2) { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) }
        }
        source.getBitmap(copy)
        val soft = blur ?: return
        copy.getPixels(soft.pixels, 0, width, 0, 0, width, height)
        val moved = soft.next()
        turn = 1 - turn
        pages[turn].setPixels(soft.pixels, 0, width, 0, 0, width, height)
        image = pages[turn].asImageBitmap()
        // A still picture sends no other frame: go on until the glass has caught up with it.
        if (moved > 1f) onFrame(source)
    }

    private companion object {
        const val SHORT_EDGE = 72
        const val PERIOD_MS = 66L
    }
}

/** Blurs a small picture, and eases from each one to the next so that drops and sparks do not make the glass flicker. */
class SoftBlur(private val width: Int, private val height: Int) {
    /** The picture to blur, then the result: 0xAARRGGBB. */
    val pixels = IntArray(width * height)
    private val shown = Array(3) { FloatArray(width * height) }
    private var fresh = FloatArray(width * height)
    private var spare = FloatArray(width * height)
    private var first = true

    /** Returns the largest change, on a scale of 255. */
    fun next(): Float {
        var moved = 0f
        for (channel in 0..2) {
            val shift = 16 - 8 * channel
            for (i in pixels.indices) fresh[i] = (pixels[i] shr shift and 0xFF).toFloat()
            repeat(3) {
                pass(fresh, spare, width, height, 1, width)
                pass(spare, fresh, height, width, width, 1)
            }
            val old = shown[channel]
            for (i in old.indices) {
                val step = (fresh[i] - old[i]) * if (first) 1f else EASE
                old[i] += step
                moved = max(moved, abs(step))
            }
        }
        first = false
        for (i in pixels.indices) {
            pixels[i] = 0xFF shl 24 or (shown[0][i].roundToInt() shl 16) or (shown[1][i].roundToInt() shl 8) or shown[2][i].roundToInt()
        }
        return moved
    }

    /** Averages each point with its neighbours along a line; the edges are repeated outside. */
    private fun pass(from: FloatArray, to: FloatArray, length: Int, lines: Int, step: Int, jump: Int) {
        for (line in 0 until lines) {
            val start = line * jump
            fun at(i: Int) = from[start + i.coerceIn(0, length - 1) * step]
            var sum = 0f
            for (i in -RADIUS..RADIUS) sum += at(i)
            for (i in 0 until length) {
                to[start + i * step] = sum / (2 * RADIUS + 1)
                sum += at(i + RADIUS + 1) - at(i - RADIUS)
            }
        }
    }

    private companion object {
        const val RADIUS = 3
        const val EASE = .4f
    }
}

/** Glass over the picture, or [plain] in the other appearances and until the first picture. */
@Composable
fun Modifier.glass(backdrop: Backdrop, plain: Color): Modifier {
    val look = LocalLook.current
    if (!look.glass) return background(plain)
    var place by remember { mutableStateOf(Rect.Zero) }
    return onGloballyPositioned {
        val root = it.findRootCoordinates().size
        val origin = it.positionInRoot()
        place = Rect(-origin.x, -origin.y, root.width - origin.x, root.height - origin.y)
    }.drawBehind {
        val image = backdrop.image
        if (image == null) {
            drawRect(plain)
            return@drawBehind
        }
        clipRect {
            drawImage(
                image,
                dstOffset = IntOffset(place.left.roundToInt(), place.top.roundToInt()),
                dstSize = IntSize(place.width.roundToInt(), place.height.roundToInt()),
            )
        }
        drawRect(look.veil)
    }
}
