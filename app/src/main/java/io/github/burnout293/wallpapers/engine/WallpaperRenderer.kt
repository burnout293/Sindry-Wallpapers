package io.github.burnout293.wallpapers.engine

import android.content.Context
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.util.Log
import android.view.Surface
import io.github.burnout293.wallpapers.data.Kind
import io.github.burnout293.wallpapers.data.Library
import io.github.burnout293.wallpapers.data.LibraryStore
import io.github.burnout293.wallpapers.data.Wallpaper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** What the renderer must be doing. It works out by itself how to get there. */
data class RenderOrder(
    val wallpaper: Wallpaper?,
    val visible: Boolean,
    val moving: Boolean,
    val maxFps: Int,
    val audible: Boolean,
)

/**
 * Draws a wallpaper on a surface, on its own thread. The app's preview and the real
 * wallpaper use this same class, so the preview shows exactly what the home screen will.
 *
 * All methods can be called from any thread.
 */
class WallpaperRenderer(
    private val context: Context,
    private val store: LibraryStore,
    private val onUnplayable: (wallpaperId: String) -> Unit = {},
) {
    private val thread = HandlerThread("wallpaper-gl", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val handler = Handler(thread.looper)

    private var gl: Gl? = null
    private var surface: Surface? = null
    private var window: EGLSurface? = null
    private var width = 0
    private var height = 0

    private var order: RenderOrder? = null
    private var source: Source? = null
    private var sourceId: String? = null
    private var recoveries = 0

    private class Gl {
        val egl = Egl()
        val quad = Quad()
        val compositor = Compositor()

        fun release() {
            compositor.release()
            egl.release()
        }
    }

    private val rest = Runnable { source?.rest() }

    fun submit(order: RenderOrder) = post { follow(order) }

    /** Call again with the same surface when its size changes. */
    fun attach(surface: Surface, width: Int, height: Int) = post {
        closeWindow()
        this.surface = surface
        this.width = width
        this.height = height
        recoveries = 0
        openWindow()
        source?.onScreenSize(width, height)
        draw()
    }

    /** Returns once the surface is no longer in use: Android destroys it right after. */
    fun detach() {
        val done = CountDownLatch(1)
        val posted = handler.post {
            closeWindow()
            surface = null
            done.countDown()
        }
        if (posted) done.await(3, TimeUnit.SECONDS)
    }

    fun redraw() = post { draw() }

    fun release() {
        handler.post {
            closeSource()
            closeWindow()
            gl?.release()
            gl = null
            thread.quitSafely()
        }
    }

    private fun post(action: () -> Unit) {
        handler.post {
            try {
                action()
            } catch (e: GlException) {
                recover(e.message)
            }
        }
    }

    private fun follow(next: RenderOrder) {
        order = next
        handler.removeCallbacks(rest)
        if (next.wallpaper?.id != sourceId) {
            closeSource()
            // Nothing to load for a wallpaper nobody looks at.
            if (next.visible) openSource(next.wallpaper)
        }
        val wallpaper = next.wallpaper ?: return draw()
        source?.update(wallpaper.adjustments, next.moving && next.visible, next.maxFps, next.audible)
        if (next.visible) draw() else handler.postDelayed(rest, REST_AFTER_MS)
    }

    private fun openSource(wallpaper: Wallpaper?) {
        if (wallpaper == null) return
        val gl = ensureGl() ?: return
        val file = store.mediaFile(wallpaper)
        val opened = when (wallpaper.kind) {
            Kind.VIDEO -> VideoSource(
                context, file, store.thumbFile(wallpaper.id), wallpaper.width, wallpaper.height, handler, ::draw,
                onFailure = { onUnplayable(wallpaper.id) },
            )
            Kind.GIF -> GifSource(file, handler, ::draw)
            Kind.IMAGE -> ImageSource(file)
            Kind.SCENE -> SceneSource(context, gl.quad, rain = wallpaper.id == Library.RAIN, ::draw)
        }
        source = opened
        sourceId = wallpaper.id
        if (width > 0 && height > 0) opened.onScreenSize(width, height)
    }

    private fun closeSource() {
        source?.release()
        source = null
        sourceId = null
    }

    private fun ensureGl(): Gl? = gl ?: try {
        Gl().also { gl = it }
    } catch (e: GlException) {
        Log.e(TAG, "OpenGL unavailable", e)
        null
    }

    private fun openWindow() {
        val surface = surface?.takeIf { it.isValid } ?: return
        window = ensureGl()?.egl?.createWindow(surface)
    }

    private fun closeWindow() {
        window?.let { gl?.egl?.destroyWindow(it) }
        window = null
    }

    private fun draw() {
        val gl = gl ?: return
        val window = window ?: return
        if (!gl.egl.use(window)) return recover("eglMakeCurrent")
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        val frame = source?.frame
        val adjustments = order?.wallpaper?.adjustments
        if (frame != null && adjustments != null) gl.compositor.draw(gl.quad, frame, adjustments, width, height)
        if (gl.egl.swap(window)) recoveries = 0 else recover("eglSwapBuffers")
    }

    /** The graphics driver can drop everything at any time: rebuild from scratch, a few times at most. */
    private fun recover(reason: String?) {
        Log.w(TAG, "Graphics context lost: $reason")
        closeSource()
        closeWindow()
        gl?.release()
        gl = null
        if (++recoveries > MAX_RECOVERIES) return
        handler.postDelayed({
            post {
                openWindow()
                order?.let(::follow)
            }
        }, 300L * recoveries)
    }

    private companion object {
        const val TAG = "WallpaperRenderer"
        const val REST_AFTER_MS = 8_000L
        const val MAX_RECOVERIES = 4
    }
}
