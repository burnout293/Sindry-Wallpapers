package io.github.burnout293.wallpapers.engine

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLUtils
import android.view.Surface

class GlException(message: String) : RuntimeException(message)

/** One OpenGL ES 3 context, current on the thread that created it. */
internal class Egl {
    private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val context: EGLContext

    /** Keeps the context usable while there is no window. */
    private val idle: EGLSurface

    init {
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) throw GlException("eglInitialize")
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        val wanted = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE,
        )
        EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, count, 0)
        config = configs[0] ?: throw GlException("No OpenGL ES 3 configuration")
        context = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0,
        )
        if (context == EGL14.EGL_NO_CONTEXT) throw GlException("eglCreateContext ${EGL14.eglGetError()}")
        idle = EGL14.eglCreatePbufferSurface(
            display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0,
        )
        useIdle()
    }

    fun createWindow(surface: Surface): EGLSurface? {
        val window = try {
            EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        } catch (_: IllegalArgumentException) {
            null // The surface was destroyed before we got to it.
        }
        return window?.takeIf { it != EGL14.EGL_NO_SURFACE }
    }

    fun destroyWindow(window: EGLSurface) {
        useIdle()
        EGL14.eglDestroySurface(display, window)
    }

    fun use(window: EGLSurface): Boolean = EGL14.eglMakeCurrent(display, window, window, context)

    fun useIdle(): Boolean = EGL14.eglMakeCurrent(display, idle, idle, context)

    fun swap(window: EGLSurface): Boolean = EGL14.eglSwapBuffers(display, window)

    fun release() {
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, idle)
        EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread()
        // The display is shared with the rest of the process: do not terminate it.
    }
}

internal class Program(vertex: String, fragment: String) {
    val id: Int = GLES30.glCreateProgram()
    private val locations = HashMap<String, Int>()

    init {
        val shaders = listOf(compile(GLES30.GL_VERTEX_SHADER, vertex), compile(GLES30.GL_FRAGMENT_SHADER, fragment))
        shaders.forEach { GLES30.glAttachShader(id, it) }
        GLES30.glBindAttribLocation(id, 0, "aPos")
        GLES30.glLinkProgram(id)
        val status = IntArray(1)
        GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) throw GlException("Link: ${GLES30.glGetProgramInfoLog(id)}")
        shaders.forEach { GLES30.glDeleteShader(it) }
    }

    fun use() = GLES30.glUseProgram(id)

    /** Uniforms the compiler removed get -1, which OpenGL ignores. */
    fun at(name: String): Int = locations.getOrPut(name) { GLES30.glGetUniformLocation(id, name) }

    fun set(name: String, value: Float) = GLES30.glUniform1f(at(name), value)
    fun set(name: String, x: Float, y: Float) = GLES30.glUniform2f(at(name), x, y)
    fun set(name: String, x: Float, y: Float, z: Float) = GLES30.glUniform3f(at(name), x, y, z)
    fun setColor(name: String, rgb: Int) =
        set(name, (rgb shr 16 and 0xFF) / 255f, (rgb shr 8 and 0xFF) / 255f, (rgb and 0xFF) / 255f)

    fun release() = GLES30.glDeleteProgram(id)

    private fun compile(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) throw GlException("Shader: ${GLES30.glGetShaderInfoLog(shader)}")
        return shader
    }
}

/** A rectangle that covers the whole target, as a triangle strip. */
internal class Quad {
    private val buffer = IntArray(1)

    init {
        val corners = java.nio.ByteBuffer.allocateDirect(32).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer()
        corners.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0)
        GLES30.glGenBuffers(1, buffer, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffer[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 32, corners, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, 0)
    }

    fun draw() = GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
}

internal object Textures {
    fun createExternal(): Int = create(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_LINEAR, GLES30.GL_CLAMP_TO_EDGE)

    fun create2d(mipmapped: Boolean = false, wrap: Int = GLES30.GL_CLAMP_TO_EDGE): Int =
        create(GLES30.GL_TEXTURE_2D, if (mipmapped) GLES30.GL_LINEAR_MIPMAP_LINEAR else GLES30.GL_LINEAR, wrap)

    fun fromBitmap(bitmap: Bitmap): Int {
        val texture = create2d(mipmapped = true)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        return texture
    }

    fun delete(texture: Int) {
        if (texture != 0) GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
    }

    fun maxSize(): Int = IntArray(1).also { GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, it, 0) }[0]

    private fun create(target: Int, minFilter: Int, wrap: Int): Int {
        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glBindTexture(target, id[0])
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_MIN_FILTER, minFilter)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_T, wrap)
        return id[0]
    }
}

/** A texture one can draw into. */
internal class RenderTarget(val width: Int, val height: Int, private val mipmapped: Boolean, wrap: Int) {
    val texture = Textures.create2d(mipmapped, wrap)
    private val framebuffer = IntArray(1)

    init {
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, width, height, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null,
        )
        GLES30.glGenFramebuffers(1, framebuffer, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer[0])
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texture, 0,
        )
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    fun draw(block: () -> Unit) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer[0])
        GLES30.glViewport(0, 0, width, height)
        block()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        if (mipmapped) {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        }
    }

    fun release() {
        GLES30.glDeleteFramebuffers(1, framebuffer, 0)
        Textures.delete(texture)
    }
}
