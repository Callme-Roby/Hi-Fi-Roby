package app.socle.visual

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.TextureView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Le visuel chrome. Il se dessine sur son propre fil, à sa propre définition :
 * si le téléphone peine, c'est la définition du visuel qui baisse, jamais la fluidité de l'interface.
 * Il ne réagit pas au son et ne change pas en pause.
 */
class ChromeView(context: Context, private val onFailure: () -> Unit) : TextureView(context), TextureView.SurfaceTextureListener {
    /** Douze valeurs, voir [Palette]. */
    @Volatile var colors: FloatArray = FloatArray(12) { .5f }
    @Volatile var seed = 0f
    @Volatile private var visible = true
    private var loop: Loop? = null

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) {
        loop = Loop(s, w).also { it.start() }
    }

    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) { loop?.side = w }

    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean {
        // Le fil termine son image, ferme OpenGL, puis libère lui-même la surface.
        loop?.running = false
        loop = null
        return false
    }

    override fun onSurfaceTextureUpdated(s: SurfaceTexture) = Unit

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        visible = isVisible
    }

    private inner class Loop(val texture: SurfaceTexture, @Volatile var side: Int) : Thread("Visuel") {
        @Volatile var running = true
        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var egl: EGLContext = EGL14.EGL_NO_CONTEXT
        private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var config: EGLConfig? = null
        // Gardé ici : OpenGL lit cette mémoire à chaque image.
        private val quad = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)); position(0) }
        private val density = resources.displayMetrics.density

        // « Supprimer les animations » dans Android : une image fixe suffit.
        private val calm = Settings.Global.getFloat(
            context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
        ) == 0f

        override fun run() {
            try {
                open()
                draw()
            } catch (e: Exception) {
                Log.e("Socle", "Visuel impossible", e)
                post(onFailure)
            } finally {
                close()
                texture.release()
            }
        }

        private fun draw() {
            val program = program()
            val uR = GLES20.glGetUniformLocation(program, "R")
            val uT = GLES20.glGetUniformLocation(program, "t")
            val uS = GLES20.glGetUniformLocation(program, "sd")
            val uC = GLES20.glGetUniformLocation(program, "c")
            var shown = colors.copyOf()
            var clock = 0.0
            var last = SystemClock.elapsedRealtime()
            var px = 0
            // Départ léger, puis la définition monte si le téléphone suit : elle ne bloque donc jamais l'interface au début.
            var scale = START_SCALE
            var ceiling = 1f
            var slow = 0
            var quick = 0
            var fresh = 0 // images dessinées depuis le dernier changement de définition
            while (running) {
                val start = SystemClock.elapsedRealtime()
                if (!visible) { last = start; sleep(150); continue }
                val want = min(760f, side / density * min(2f, density)).times(scale).roundToInt().coerceAtLeast(16)
                if (want != px) { px = want; fresh = 0; resize(px) }
                val dt = min(.05, (start - last) / 1000.0); last = start
                if (!calm) clock += dt * .55
                val goal = colors
                for (i in shown.indices) shown[i] += (goal[i] - shown[i]) * if (calm) 1f else .1f
                GLES20.glViewport(0, 0, px, px)
                GLES20.glUniform2f(uR, px.toFloat(), px.toFloat())
                GLES20.glUniform1f(uT, (8 + backAndForth(clock)).toFloat())
                GLES20.glUniform1f(uS, seed)
                GLES20.glUniform3fv(uC, 4, shown, 0)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
                GLES20.glFinish()
                val cost = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1)
                if (!EGL14.eglSwapBuffers(display, surface)) return
                // Les deux premières images coûtent plus cher (préparation) : on ne les compte pas.
                if (++fresh > 2) {
                    slow = if (cost > FRAME_MS) slow + 1 else maxOf(0, slow - 1)
                    quick = if (cost < FRAME_MS / 3) quick + 1 else 0
                }
                if (scale > MIN_SCALE && (slow > 12 || slow > 0 && cost > 3 * FRAME_MS)) {
                    // Le coût suit la surface : on vise la définition qui tient dans le temps d'une image, et on n'y remonte plus.
                    ceiling = scale * .9f
                    scale = maxOf(MIN_SCALE, scale * sqrt(.6f * FRAME_MS / cost).coerceIn(.3f, .85f)); slow = 0; quick = 0
                } else if (quick > 4 && scale < ceiling) {
                    scale = min(ceiling, scale * 1.4f); quick = 0
                }
                // Toujours au moins autant de repos que de dessin : l'interface a besoin de la même puce graphique.
                val rest = maxOf((if (calm) 1000 else FRAME_MS) - (SystemClock.elapsedRealtime() - start), min(cost, 500))
                if (rest > 0) sleep(rest)
            }
        }

        /** Le temps va puis revient : après des heures, des nombres trop grands feraient trembler l'image. */
        private fun backAndForth(t: Double): Double {
            val m = t % (2 * SPAN)
            return if (m < SPAN) m else 2 * SPAN - m
        }

        private fun open() {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val v = IntArray(2)
            check(EGL14.eglInitialize(display, v, 0, v, 1)) { "eglInitialize" }
            val found = arrayOfNulls<EGLConfig>(1)
            val n = IntArray(1)
            EGL14.eglChooseConfig(
                display,
                intArrayOf(
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE,
                ), 0, found, 0, 1, n, 0,
            )
            config = checkNotNull(found[0]) { "eglChooseConfig" }
            egl = EGL14.eglCreateContext(
                display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
            )
            check(egl != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
            resize(16)
        }

        private fun resize(px: Int) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            texture.setDefaultBufferSize(px, px)
            surface = EGL14.eglCreateWindowSurface(display, config, texture, intArrayOf(EGL14.EGL_NONE), 0)
            check(surface != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface" }
            check(EGL14.eglMakeCurrent(display, surface, surface, egl)) { "eglMakeCurrent" }
        }

        private fun program(): Int {
            fun shader(type: Int, src: String): Int {
                val s = GLES20.glCreateShader(type)
                GLES20.glShaderSource(s, src)
                GLES20.glCompileShader(s)
                val ok = IntArray(1)
                GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
                check(ok[0] != 0) { "shader : ${GLES20.glGetShaderInfoLog(s)}" }
                return s
            }
            val p = GLES20.glCreateProgram()
            GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, ChromeShader.VERTEX))
            GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, ChromeShader.FRAGMENT))
            GLES20.glLinkProgram(p)
            val ok = IntArray(1)
            GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
            check(ok[0] != 0) { "programme : ${GLES20.glGetProgramInfoLog(p)}" }
            GLES20.glUseProgram(p)
            val at = GLES20.glGetAttribLocation(p, "p")
            GLES20.glEnableVertexAttribArray(at)
            GLES20.glVertexAttribPointer(at, 2, GLES20.GL_FLOAT, false, 0, quad)
            return p
        }

        private fun close() {
            if (display == EGL14.EGL_NO_DISPLAY) return
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (egl != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, egl)
            EGL14.eglReleaseThread()
        }
    }

    private companion object {
        /** 30 images par seconde : le mouvement est lent, et le téléphone chauffe moins sur une soirée. */
        const val FRAME_MS = 33L
        const val MIN_SCALE = .15f
        const val START_SCALE = .3f
        const val SPAN = 1200.0
    }
}
