package io.github.nikitastaf1996.earthrise

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.Surface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.hypot
import kotlin.math.min

/**
 * Owns the GL context, the camera and the frame clock. The app and the wallpaper each have one.
 *
 * It only draws while a surface is visible, and stops entirely once the picture stops changing.
 * Public methods are called from the main thread.
 */
class SceneThread(context: Context, settings: Settings, private val framing: Boolean, private val listener: Listener) :
    Choreographer.FrameCallback {

    interface Listener {
        /** The person has finished choosing a view (app only). */
        fun onHomeChosen(home: Pose) {}
        fun onFailure(error: Throwable) {}
    }

    private val assets = context.applicationContext.assets
    private val density = context.resources.displayMetrics.density
    private val large = context.resources.configuration.smallestScreenWidthDp >= 600
    private val ui = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("earthrise-gl", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val handler = Handler(thread.looper)

    // Everything below belongs to the GL thread.
    private val camera = Camera(framing).apply { jumpTo(settings) }
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var config: EGLConfig? = null
    private var context3: EGLContext = EGL14.EGL_NO_CONTEXT
    private var window: EGLSurface = EGL14.EGL_NO_SURFACE
    private var surface: Surface? = null
    private var renderer: SceneRenderer? = null
    private var width = 0
    private var height = 0
    private var visible = false
    private var calm = false
    private var failed = false
    private var scheduled = false
    private var born = 0L           // the Earth faces us as in the photograph then, and turns from there
    private var lastFrame = 0L
    private var shown = 0f          // seconds this scene has been on screen
    private var quality = 1f
    private var slowness = 0f
    private var steadyFrames = 0
    private var choosing = false

    fun surfaceChanged(surface: Surface, width: Int, height: Int) = post {
        if (this.surface !== surface) { dropWindow(); this.surface = surface }
        this.width = width; this.height = height
        wake()
    }

    /** Returns only once nothing will touch the surface any more. */
    fun surfaceDestroyed() = await { dropWindow(); surface = null }

    fun setVisible(visible: Boolean, calm: Boolean) = post {
        this.visible = visible; this.calm = calm
        lastFrame = 0
        if (visible) wake()
    }

    fun setCalm(calm: Boolean) = post { this.calm = calm; wake() }
    fun apply(settings: Settings) = post { camera.apply(settings); wake() }
    fun goTo(pose: Pose) = post { camera.goTo(pose); wake() }

    fun release() {
        await { dropWindow(); dropContext() }
        thread.quitSafely()
    }

    private fun post(block: () -> Unit) { handler.post(block) }

    private fun await(block: () -> Unit) {
        val done = CountDownLatch(1)
        if (handler.post { try { block() } finally { done.countDown() } }) done.await(4, TimeUnit.SECONDS)
    }

    // ---- touch ----

    private var x = 0f
    private var y = 0f
    private var spread = 0f
    private var movedAt = 0L

    fun touch(event: MotionEvent) {
        val copy = MotionEvent.obtain(event)
        post { onTouch(copy); copy.recycle(); wake() }
    }

    private fun onTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { camera.press(); x = e.x; y = e.y; movedAt = e.eventTime }
            MotionEvent.ACTION_POINTER_DOWN -> spread = spread(e)
            MotionEvent.ACTION_POINTER_UP -> {
                // Carry on from the finger that stays, without a jump.
                val stays = if (e.actionIndex == 0) 1 else 0
                x = e.getX(stays); y = e.getY(stays); spread = 0f; movedAt = e.eventTime
            }
            MotionEvent.ACTION_MOVE -> if (e.pointerCount > 1) {
                val now = spread(e)
                if (spread > 0f && now > 0f) camera.pinch(now / spread)
                spread = now
            } else {
                camera.drag((e.x - x) / density, (e.y - y) / density, (e.eventTime - movedAt) / 1000f)
                x = e.x; y = e.y; movedAt = e.eventTime
            }
            // Launchers cancel the wallpaper's copy of a swipe as soon as they claim it.
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { camera.release(coast = e.eventTime - movedAt < 90); spread = 0f }
        }
    }

    private fun spread(e: MotionEvent) = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))

    // ---- frame clock ----

    private fun wake() {
        if (scheduled || !visible || failed || surface == null || width == 0) return
        scheduled = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(now: Long) {
        scheduled = false
        if (!visible || failed || surface == null) return
        val interval = if (camera.lively || shown < FADE) SMOOTH else GENTLE
        // Displays run at 60, 90 or 120 Hz; skip refreshes we have no use for.
        if (lastFrame != 0L && now - lastFrame < interval - 3_000_000) { wake(); return }
        try {
            val began = System.nanoTime()
            val fresh = renderer == null
            if (!prepare()) return
            // The first frame bakes the Moon, which takes a moment; do not count that as time passing.
            val elapsed = if (fresh || lastFrame == 0L) 0f else (now - lastFrame) / 1e9f
            lastFrame = if (fresh) System.nanoTime() else now
            camera.step(min(.05f, elapsed), calm)
            shown += min(.5f, elapsed)
            val still = camera.atRest(calm) && shown > FADE
            val fade = min(1f, shown / FADE)
            if (born == 0L) born = now
            val seconds = (now - born) / 1e9
            val scene = renderer!!
            scene.resize(width, height, density, if (still) 1f else quality) // a held picture is worth full detail
            scene.draw(camera, (seconds % EARTH_DAY / EARTH_DAY * Camera.TURN).toFloat(), (seconds % 97).toFloat(), fade * fade)
            swap()
            reportHome()
            if (fresh) Log.d(TAG, "First frame after ${(System.nanoTime() - began) / 1_000_000} ms")
            if (still) { lastFrame = 0; Log.d(TAG, "Settled") } else { adapt(elapsed, interval); wake() }
        } catch (e: Exception) {
            Log.e(TAG, "Cannot draw the scene", e)
            failed = true
            dropWindow(); dropContext()
            ui.post { listener.onFailure(e) }
        }
    }

    private fun reportHome() {
        if (!framing) return
        if (choosing && !camera.choosing) { val home = camera.home; ui.post { listener.onHomeChosen(home) } }
        choosing = camera.choosing
    }

    /** Keep it fluid on weak GPUs: if frames keep arriving late, draw the scene a little coarser. */
    private fun adapt(elapsed: Float, interval: Long) {
        if (elapsed <= 0f || elapsed > .5f) return
        slowness = slowness * .95f + elapsed / (interval / 1e9f) * .05f
        if (++steadyFrames < 60 || slowness < 1.6f || quality <= .55f) return
        quality *= .85f; steadyFrames = 0; slowness = 1f
    }

    // ---- EGL ----

    private fun prepare(): Boolean {
        if (context3 == EGL14.EGL_NO_CONTEXT) createContext()
        if (window == EGL14.EGL_NO_SURFACE) {
            val target = surface?.takeIf { it.isValid } ?: return false
            window = EGL14.eglCreateWindowSurface(display, config, target, intArrayOf(EGL14.EGL_NONE), 0)
            if (window == EGL14.EGL_NO_SURFACE) return false
            if (!EGL14.eglMakeCurrent(display, window, window, context3)) throw GlException("eglMakeCurrent: 0x${EGL14.eglGetError().toString(16)}")
            if (renderer == null) renderer = SceneRenderer(assets, large)
        }
        return true
    }

    private fun createContext() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) throw GlException("eglInitialize")
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        EGL14.eglChooseConfig(
            display,
            intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_NONE,
            ), 0, configs, 0, 1, count, 0,
        )
        config = configs[0] ?: throw GlException("no OpenGL ES 3 config")
        context3 = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        if (context3 == EGL14.EGL_NO_CONTEXT) throw GlException("no OpenGL ES 3 context")
    }

    private fun swap() {
        if (EGL14.eglSwapBuffers(display, window)) return
        val error = EGL14.eglGetError()
        Log.w(TAG, "eglSwapBuffers: 0x${error.toString(16)}")
        dropWindow()
        if (error == EGL14.EGL_CONTEXT_LOST) dropContext()
    }

    private fun dropWindow() {
        if (window == EGL14.EGL_NO_SURFACE) return
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, window)
        window = EGL14.EGL_NO_SURFACE
    }

    private fun dropContext() {
        if (context3 == EGL14.EGL_NO_CONTEXT) return
        EGL14.eglDestroyContext(display, context3)   // takes every texture and buffer with it
        context3 = EGL14.EGL_NO_CONTEXT
        renderer = null
    }

    private companion object {
        const val TAG = "Earthrise"
        const val FADE = 1.8f
        const val SMOOTH = 1_000_000_000L / 60
        const val GENTLE = 1_000_000_000L / 30
        const val EARTH_DAY = 2856.0     // the Earth turns once in about 48 minutes
    }
}
