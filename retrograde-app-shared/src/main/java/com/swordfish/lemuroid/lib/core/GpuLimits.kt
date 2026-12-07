package com.swordfish.lemuroid.lib.core

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import timber.log.Timber

/**
 * What this phone's graphics chip can draw into, asked once with a small hidden OpenGL ES context.
 * Settings that grow the picture (a resolution scale) only offer the steps that fit.
 */
object GpuLimits {
    /** Used when the chip cannot be asked: every OpenGL ES 3 chip holds at least this. */
    private const val SAFE_SIZE = 4096

    @Volatile
    private var cached: Int? = null

    /** The widest texture and render target the chip takes, in pixels. */
    fun maxTextureSize(): Int {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val asked =
                runCatching { query() }
                    .onFailure { Timber.w(it, "Could not ask the GPU its limits") }
                    .getOrNull()
            val size = asked?.takeIf { it > 0 } ?: SAFE_SIZE
            cached = size
            return size
        }
    }

    private fun query(): Int {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize failed" }

        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        val configAttributes =
            intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE,
                EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE,
                EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE,
            )
        check(EGL14.eglChooseConfig(display, configAttributes, 0, configs, 0, 1, count, 0) && count[0] > 0) {
            "No EGL config"
        }
        val config = configs[0]

        val context =
            EGL14.eglCreateContext(
                display,
                config,
                EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
                0,
            )
        val surface =
            EGL14.eglCreatePbufferSurface(
                display,
                config,
                intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE),
                0,
            )
        try {
            check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent failed" }
            val texture = IntArray(1)
            val renderbuffer = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, texture, 0)
            GLES20.glGetIntegerv(GLES20.GL_MAX_RENDERBUFFER_SIZE, renderbuffer, 0)
            val size = minOf(texture[0], renderbuffer[0].takeIf { it > 0 } ?: texture[0])
            Timber.i("GPU limits: texture ${texture[0]}, renderbuffer ${renderbuffer[0]}")
            return size
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, context)
        }
    }
}
