package io.github.burnout293.wallpapers.engine

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLUtils
import android.os.Handler
import android.view.Choreographer
import com.bumptech.glide.gifdecoder.GifDecoder
import com.bumptech.glide.gifdecoder.GifHeaderParser
import com.bumptech.glide.gifdecoder.StandardGifDecoder
import io.github.burnout293.wallpapers.R
import io.github.burnout293.wallpapers.data.Adjustments
import io.github.burnout293.wallpapers.data.Images
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Produces the pictures of one wallpaper. Lives entirely on the renderer's thread. */
internal interface Source {
    /** Null until there is something to show. */
    val frame: Frame?

    fun update(adjustments: Adjustments, moving: Boolean, maxFps: Int, audible: Boolean)

    fun onScreenSize(width: Int, height: Int) = Unit

    /** Hidden for a while: give back the video decoder, which other apps may need. */
    fun rest() = Unit

    fun release()
}

internal class ImageSource(file: File) : Source {
    override val frame: Frame?

    init {
        val bitmap = Images.decode(file, min(4096, Textures.maxSize()))
        frame = bitmap?.let {
            Frame(Textures.fromBitmap(it), external = false, it.width, it.height, Frame.FROM_BITMAP)
        }
        bitmap?.recycle()
    }

    override fun update(adjustments: Adjustments, moving: Boolean, maxFps: Int, audible: Boolean) = Unit

    override fun release() = Textures.delete(frame?.texture ?: 0)
}

/** Maps the file instead of reading it: a GIF can weigh tens of megabytes. */
fun openGif(file: File): GifDecoder? = try {
    val data = RandomAccessFile(file, "r").use { it.channel.map(FileChannel.MapMode.READ_ONLY, 0, it.length()) }
    val header = GifHeaderParser().setData(data).parseHeader()
    if (header.numFrames <= 0) null else StandardGifDecoder(PlainBitmaps, header, data.apply { rewind() })
} catch (_: IOException) {
    null
}

private object PlainBitmaps : GifDecoder.BitmapProvider {
    override fun obtain(width: Int, height: Int, config: android.graphics.Bitmap.Config) =
        android.graphics.Bitmap.createBitmap(width, height, config)

    override fun release(bitmap: android.graphics.Bitmap) = bitmap.recycle()
    override fun obtainByteArray(size: Int) = ByteArray(size)
    override fun release(bytes: ByteArray) = Unit
    override fun obtainIntArray(size: Int) = IntArray(size)
    override fun release(array: IntArray) = Unit
}

internal class GifSource(file: File, private val handler: Handler, private val onFrame: () -> Unit) : Source {
    private val decoder = openGif(file)
    private val texture = Textures.create2d()
    private var allocated = false
    private var moving = false
    private var speed = 1f
    private var maxFps = 30
    override var frame: Frame? = null
        private set

    private val step = object : Runnable {
        override fun run() {
            val started = android.os.SystemClock.uptimeMillis()
            advance()
            onFrame()
            val delay = max((decoder?.nextDelay ?: 100) / speed, 1000f / maxFps)
            if (moving) handler.postAtTime(this, started + delay.roundToInt())
        }
    }

    init {
        advance()
    }

    private fun advance() {
        val decoder = decoder ?: return
        decoder.advance()
        val bitmap = decoder.nextFrame ?: return
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        if (allocated) {
            GLUtils.texSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, bitmap)
        } else {
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            allocated = true
            frame = Frame(texture, external = false, bitmap.width, bitmap.height, Frame.FROM_BITMAP)
        }
        bitmap.recycle()
    }

    override fun update(adjustments: Adjustments, moving: Boolean, maxFps: Int, audible: Boolean) {
        speed = adjustments.speed
        this.maxFps = maxFps
        val animated = moving && (decoder?.frameCount ?: 0) > 1
        if (animated == this.moving) return
        this.moving = animated
        handler.removeCallbacks(step)
        if (animated) handler.post(step)
    }

    override fun release() {
        moving = false
        handler.removeCallbacks(step)
        decoder?.clear()
        Textures.delete(texture)
    }
}

/** A scene computed by a fragment shader, below screen resolution, then enlarged. */
internal class SceneSource(
    context: Context,
    private val quad: Quad,
    private val rain: Boolean,
    private val onFrame: () -> Unit,
) : Source, Choreographer.FrameCallback {
    private val scene = Program(VERTEX, context.rawText(if (rain) R.raw.scene_rain else R.raw.scene_aurora))
    private val city = if (rain) Program(VERTEX, context.rawText(R.raw.scene_city)) else null
    private val clock = Choreographer.getInstance()

    private var target: RenderTarget? = null
    private var street: RenderTarget? = null
    private var streetIsStale = true
    private var adjustments: Adjustments? = null
    private var moving = false
    private var maxFps = 30
    private var time = 0.0
    private var lastTick = 0L

    override var frame: Frame? = null
        private set

    override fun onScreenSize(width: Int, height: Int) {
        // Rain needs crisp drops; veils of light do not.
        val scale = min(if (rain) 0.7f else 0.5f, (if (rain) 900f else 720f) / min(width, height))
        val w = (width * scale).roundToInt().coerceAtLeast(1)
        val h = (height * scale).roundToInt().coerceAtLeast(1)
        if (target?.width == w && target?.height == h) return
        target?.release()
        target = RenderTarget(w, h, mipmapped = false, wrap = GLES30.GL_CLAMP_TO_EDGE)
        if (rain) {
            street?.release()
            val longest = 1024f / max(w, h)
            street = RenderTarget(
                (w * longest).roundToInt(), (h * longest).roundToInt(),
                mipmapped = true, wrap = GLES30.GL_MIRRORED_REPEAT,
            )
            streetIsStale = true
        }
        render()
    }

    override fun update(adjustments: Adjustments, moving: Boolean, maxFps: Int, audible: Boolean) {
        val previous = this.adjustments
        this.adjustments = adjustments
        this.maxFps = maxFps
        if (previous?.palette != adjustments.palette) streetIsStale = true
        if (previous?.palette != adjustments.palette || previous.intensity != adjustments.intensity) render()
        if (moving == this.moving) return
        this.moving = moving
        clock.removeFrameCallback(this)
        if (moving) {
            lastTick = System.nanoTime()
            clock.postFrameCallback(this)
        }
    }

    override fun doFrame(now: Long) {
        if (!moving) return
        clock.postFrameCallback(this)
        val elapsed = now - lastTick
        if (elapsed < FrameLimiter.interval(maxFps)) return
        lastTick = now
        val speed = adjustments?.speed ?: 1f
        // Wrapped so that the shaders keep their precision after days of use.
        time = (time + min(elapsed / 1e9, 0.1) * speed) % 7200.0
        render()
        onFrame()
    }

    private fun render() {
        val target = target ?: return
        val adjustments = adjustments ?: return
        val street = street
        if (street != null && city != null && streetIsStale) {
            street.draw { prepare(city, street, adjustments); quad.draw() }
            streetIsStale = false
        }
        target.draw {
            prepare(scene, target, adjustments)
            if (street != null) {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, street.texture)
                GLES30.glUniform1i(scene.at("uStreet"), 0)
            }
            quad.draw()
        }
        frame = Frame(target.texture, external = false, target.width, target.height)
    }

    private fun prepare(program: Program, target: RenderTarget, adjustments: Adjustments) {
        program.use()
        program.set("uResolution", target.width.toFloat(), target.height.toFloat())
        program.set("uTime", time.toFloat())
        program.set("uIntensity", adjustments.intensity)
        program.setColor("uBase", adjustments.palette.base)
        program.setColor("uColorA", adjustments.palette.a)
        program.setColor("uColorB", adjustments.palette.b)
        program.setColor("uColorC", adjustments.palette.c)
    }

    override fun release() {
        clock.removeFrameCallback(this)
        moving = false
        target?.release()
        street?.release()
        scene.release()
        city?.release()
    }

    private companion object {
        const val VERTEX = "#version 300 es\n" +
            "in vec2 aPos; out vec2 vPos;\n" +
            "void main() { vPos = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }"

        fun Context.rawText(id: Int) = resources.openRawResource(id).bufferedReader().use { it.readText() }
    }
}

internal object FrameLimiter {
    /**
     * Shortest time between two pictures, in nanoseconds. A little under the exact value:
     * otherwise a 30 fps video limited to 30 fps would lose a picture at each small delay.
     */
    fun interval(maxFps: Int): Long = (1e9 / maxFps * 0.8).toLong()
}
