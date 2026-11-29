package com.ngstudio.crowdrush.engine

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.view.View
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10

/** Multisampled config chooser (4x MSAA when available; Mali resolves it almost for free). */
private class MsaaChooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val EGL_OPENGL_ES3_BIT = 0x40
        fun attempt(samples: Int): EGLConfig? {
            val attrs = mutableListOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
            )
            if (samples > 0) attrs += listOf(EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, samples)
            attrs += EGL10.EGL_NONE
            val arr = attrs.toIntArray()
            val num = IntArray(1)
            egl.eglChooseConfig(display, arr, null, 0, num)
            if (num[0] <= 0) return null
            val configs = arrayOfNulls<EGLConfig>(num[0])
            egl.eglChooseConfig(display, arr, configs, num[0], num)
            return configs.firstOrNull()
        }
        return attempt(4) ?: attempt(2) ?: attempt(0) ?: error("No GLES3 config")
    }
}

/** Classic renderer: our own GLES 3 engine on a [GLSurfaceView]. */
@SuppressLint("ViewConstructor")
class GlHost(context: Context, private val engine: RushEngine) : GLSurfaceView(context), RenderHost {
    override val view: View get() = this

    private val renderer = object : Renderer {
        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            glClearColor(0.1f, 0.05f, 0.24f, 1f)
            engine.onContextCreated()
        }

        override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
            engine.onSurfaceSize(w, h)
            glViewport(0, 0, w, h)
        }

        override fun onDrawFrame(gl: GL10?) {
            glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
            engine.renderFrame()
        }
    }

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(MsaaChooser())
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun requestRender() = super.requestRender()
    override fun setContinuous(on: Boolean) { renderMode = if (on) RENDERMODE_CONTINUOUSLY else RENDERMODE_WHEN_DIRTY }
    override fun onHostPause() = onPause()
    override fun onHostResume() = onResume()
}
