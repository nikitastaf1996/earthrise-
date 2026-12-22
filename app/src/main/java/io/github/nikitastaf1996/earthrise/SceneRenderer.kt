package io.github.nikitastaf1996.earthrise

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES11Ext
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.opengl.Matrix
import android.util.Log
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Draws the scene. Everything here must run on the thread that owns the GL context. */
class SceneRenderer(private val assets: AssetManager, private val large: Boolean) {
    private val quad = Grid(1, 1, -1f, 1f, -1f)
    private val moonGrid = if (large) Grid(640, 440, -1f, 1f) else Grid(420, 300, -1f, 1f)
    private val cliffGrid = if (large) Grid(1100, 220, -1f, 1f) else Grid(640, 130, -1f, 1f)
    private val globe = Grid(160, 100, 0f, 1f)
    private val stars = Vec4s(starField(1700), perInstance = false)

    private val moon = Program(assets, "moon.vert", "moon.frag")
    private val cliff = Program(assets, "cliff.vert", "cliff.frag")
    private val earth = Program(assets, "earth.vert", "earth.frag")
    private val air = Program(assets, "earth.vert", "air.frag")
    private val starProgram = Program(assets, "stars.vert", "stars.frag")
    private val down = Program(assets, "quad.vert", "down.frag")
    private val blur = Program(assets, "quad.vert", "blur.frag")
    private val darkroom = Program(assets, "quad.vert", "darkroom.frag")

    private val anisotropy: Float = if (glGetString(GL_EXTENSIONS)?.contains("GL_EXT_texture_filter_anisotropic") == true) {
        FloatArray(1).also { glGetFloatv(GLES11Ext.GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT, it, 0) }[0].coerceIn(1f, 16f)
    } else 1f
    private val regolith = bakeRegolith(if (large) 2048 else 1024)
    private val rock = bakeRock(1024)
    private val dayMap = loadDay()
    private val cloudMap = loadClouds()

    private var width = 0
    private var height = 0
    private var density = 1f
    private var pixelScale = 1f
    private var main: Target? = null
    private var glowA: Target? = null
    private var glowB: Target? = null

    private val view = FloatArray(16)
    private val projection = FloatArray(16)
    private val viewProjection = FloatArray(16)
    private val scratch = FloatArray(16)
    private val model = FloatArray(16)
    private val identity = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private val eye = FloatArray(3)

    /** [quality] scales the scene resolution; the darkroom pass always runs at full resolution. */
    fun resize(width: Int, height: Int, density: Float, quality: Float) {
        this.width = width; this.height = height; this.density = density
        pixelScale = min(density, 2f) * quality
        val w = max(2, (width / density * pixelScale).toInt())
        val h = max(2, (height / density * pixelScale).toInt())
        if (main?.width == w && main?.height == h) return
        listOf(main, glowA, glowB).forEach { it?.delete() }
        main = try {
            Target(w, h, samples = 4, depth = true)
        } catch (e: GlException) {
            Log.w(TAG, "No multisampled half-float target, drawing without antialiasing", e)
            Target(w, h, depth = true)
        }
        glowA = Target(max(2, w / 4), max(2, h / 4))
        glowB = Target(max(2, w / 4), max(2, h / 4))
    }

    /** [spin] is how far the Earth has turned, in radians; [time] in seconds drives the grain. */
    fun draw(camera: Camera, spin: Float, time: Float, fade: Float) {
        val main = main ?: return
        val glowA = glowA ?: return
        val glowB = glowB ?: return
        val aspect = width.toFloat() / height
        val cosA = cos(camera.angle)
        val halfFov = tan(FOV / 2) / camera.zoom

        eye[0] = sin(camera.angle) * DISTANCE; eye[1] = camera.lift; eye[2] = cosA * DISTANCE
        Matrix.setLookAtM(scratch, 0, eye[0], eye[1], eye[2], 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.setRotateM(model, 0, -degrees(ROLL), 0f, 0f, 1f)
        Matrix.multiplyMM(view, 0, model, 0, scratch, 0)
        Matrix.frustumM(projection, 0, -halfFov * aspect * NEAR, halfFov * aspect * NEAR, -halfFov * NEAR, halfFov * NEAR, NEAR, FAR)
        projection[8] -= if (aspect < 1) OFFSET_X * aspect else OFFSET_X / aspect
        projection[9] -= OFFSET_Y
        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0)

        main.bind()
        glDisable(GL_BLEND); glDisable(GL_CULL_FACE); glEnable(GL_DEPTH_TEST); glDepthMask(true)
        glClearColor(0f, 0f, 0f, 1f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)

        glEnable(GL_CULL_FACE)
        Matrix.setRotateM(model, 0, 180f + degrees(.42f), 0f, 0f, 1f)
        Matrix.rotateM(model, 0, LATITUDE, 1f, 0f, 0f)
        Matrix.rotateM(model, 0, -LONGITUDE - 90f + degrees(spin), 0f, 1f, 0f)
        earth.use()
        earth.set("uViewProj", viewProjection); earth.set("uModel", model); earth.set("uRadius", 1f)
        earth.set("uSun", EARTH_SUN); earth.set("uCam", eye)
        earth.texture("tDay", 0, dayMap); earth.texture("tCl", 1, cloudMap)
        glCullFace(GL_BACK); globe.draw()
        glDisable(GL_CULL_FACE)

        if (eye[2] > -13f) {
            ground(moon)
            moon.set("uYaw", camera.angle + PI.toFloat())
            moon.set("uSpread", min(1.45f, atan(halfFov * (aspect + .35f)) + .16f))
            moon.set("uNear", max(.25f, (EYE_HEIGHT + camera.lift) * .9f))
            moonGrid.draw()
        }
        if (abs(eye[2]) < 15f) { ground(cliff); cliffGrid.draw() }

        glEnable(GL_BLEND); glBlendFunc(GL_ONE, GL_ONE); glDepthMask(false)
        glEnable(GL_CULL_FACE); glCullFace(GL_FRONT)
        air.use()
        air.set("uViewProj", viewProjection); air.set("uModel", identity); air.set("uRadius", 1.028f)
        air.set("uSun", EARTH_SUN); air.set("uCam", eye)
        globe.draw()
        glDisable(GL_CULL_FACE)
        // Too faint for the film while the Moon is glaring; out they come over the abyss.
        val starlight = .55f * smoothstep(.08f, .6f, -cosA)
        if (starlight > 0f) {
            starProgram.use()
            starProgram.set("uViewProj", viewProjection); starProgram.set("uCam", eye)
            starProgram.set("uPx", pixelScale); starProgram.set("uA", starlight)
            stars.draw()
        }
        main.resolve()

        glDisable(GL_BLEND); glDisable(GL_DEPTH_TEST)
        down.use()
        down.texture("t", 0, main.texture); down.set("uStep", 1f / main.width, 1f / main.height)
        glowA.bind(); quad.draw()
        blur.use()
        for (i in 0..1) {
            val reach = 1f + i * 1.5f
            blur.texture("t", 0, glowA.texture); blur.set("uStep", reach / glowA.width, 0f)
            glowB.bind(); quad.draw()
            blur.texture("t", 0, glowB.texture); blur.set("uStep", 0f, reach / glowA.height)
            glowA.bind(); quad.draw()
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glViewport(0, 0, width, height)
        darkroom.use()
        darkroom.texture("t", 0, main.texture); darkroom.texture("tb", 1, glowA.texture)
        darkroom.set("uT", time); darkroom.set("uFilm", camera.film); darkroom.set("uFade", fade)
        darkroom.set("uAsp", aspect); darkroom.set("uPx", max(1f, density))
        quad.draw()
    }

    private fun ground(p: Program) {
        p.use()
        p.set("uViewProj", viewProjection); p.set("uCam", eye); p.set("uSun", MOON_SUN)
        p.set("uK", CURVATURE); p.set("uH", EYE_HEIGHT); p.set("uOff", 30.31f, 43.52f)
        p.texture("tReg", 0, regolith); p.texture("tRock", 1, rock)
    }

    // ---- things made once ----

    private fun bakeRegolith(n: Int): Int {
        val tile = Target(n, n, tile = true)
        tile.bind()
        glDisable(GL_DEPTH_TEST); glDisable(GL_CULL_FACE); glDisable(GL_BLEND)
        Program(assets, "quad.vert", "regolith_base.frag").apply { use(); set("uN", n.toFloat()) }
        quad.draw()
        glEnable(GL_BLEND); glBlendFunc(GL_ONE, GL_ONE)
        Program(assets, "crater.vert", "crater.frag").use()
        Vec4s(craters(n), perInstance = true).draw()
        glDisable(GL_BLEND)
        return finish(tile)
    }

    private fun bakeRock(n: Int): Int {
        val tile = Target(n, n, tile = true)
        tile.bind()
        Program(assets, "quad.vert", "rock.frag").apply { use(); set("uN", n.toFloat()) }
        quad.draw()
        return finish(tile)
    }

    private fun finish(tile: Target): Int { tile.mipmaps(); sharpen(); return tile.keepTexture() }

    private fun sharpen() {
        if (anisotropy > 1f) glTexParameterf(GL_TEXTURE_2D, GLES11Ext.GL_TEXTURE_MAX_ANISOTROPY_EXT, anisotropy)
    }

    /** The maps are 4096 wide. The Earth's disc on a phone is a few hundred pixels, so half of that is plenty. */
    private fun decode(name: String): Bitmap {
        val options = BitmapFactory.Options().apply { inSampleSize = if (large) 1 else 2; inScaled = false }
        return assets.open("textures/$name").use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw GlException("cannot decode $name")
    }

    private fun loadDay(): Int {
        val bitmap = decode("earth.webp")
        val id = newTexture(GL_REPEAT, GL_CLAMP_TO_EDGE, GL_LINEAR_MIPMAP_LINEAR)
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)
        bitmap.recycle()
        glGenerateMipmap(GL_TEXTURE_2D); sharpen()
        return id
    }

    private fun loadClouds(): Int { // one channel is all the shader reads
        val bitmap = decode("clouds.webp")
        val w = bitmap.width
        val h = bitmap.height
        val bytes = ByteBuffer.allocateDirect(w * h)
        val row = IntArray(w)
        for (y in 0 until h) {
            bitmap.getPixels(row, 0, w, 0, y, w, 1)
            for (p in row) bytes.put((p shr 16).toByte())
        }
        bitmap.recycle(); bytes.rewind()
        val id = newTexture(GL_REPEAT, GL_CLAMP_TO_EDGE, GL_LINEAR_MIPMAP_LINEAR)
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, w, h, 0, GL_RED, GL_UNSIGNED_BYTE, bytes)
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4)
        glGenerateMipmap(GL_TEXTURE_2D); sharpen()
        return id
    }

    companion object {
        private const val TAG = "Earthrise"

        // Measured off the photograph (1254 px square frame). Earth's radius is 1.
        private const val FOV = (40 * PI / 180).toFloat()
        private const val DISTANCE = 18.55f
        private const val EYE_HEIGHT = .32f
        private const val CURVATURE = .05f
        private const val ROLL = .119f            // the horizon falls 6.8° to the right
        private const val OFFSET_X = .134f        // Earth sits slightly right of and below centre
        private const val OFFSET_Y = -.03f
        private const val NEAR = .05f
        private const val FAR = 900f

        // Like the Apollo 8 frame, south is up: Antarctica near the top, the South Atlantic facing us.
        private const val LATITUDE = -24f
        private const val LONGITUDE = -28f
        private val EARTH_SUN = unit(.13f, .86f, .47f)
        private val MOON_SUN = unit(-.56f, .66f, .42f)

        private fun unit(x: Float, y: Float, z: Float): FloatArray {
            val l = sqrt(x * x + y * y + z * z)
            return floatArrayOf(x / l, y / l, z / l)
        }

        private fun degrees(radians: Float) = (radians * 180 / PI).toFloat()

        private fun smoothstep(a: Float, b: Float, x: Float): Float {
            val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3 - 2 * t)
        }

        /** The same craters in the same places as the original: (x, y, radius, freshness), repeated across the seams. */
        internal fun craters(n: Int): FloatArray {
            var seed = 7L
            fun random(): Double { seed = (seed * 1664525 + 1013904223) and 0xFFFFFFFFL; return seed / 4294967296.0 }
            val smallest = 1.7 / n
            val count = floor(.040 / (smallest * smallest)).toInt()
            val out = ArrayList<Float>(count * 5)
            repeat(count) {
                val r = min(.040, smallest / sqrt(1 - random() * .9995))
                val x = random()
                val y = random()
                val fresh = if (random() > .955) 1.0 else .10 + .45 * random().pow(2)
                val e = r * 3.2
                for (ox in -1..1) for (oy in -1..1) {
                    val px = x + ox
                    val py = y + oy
                    if (px + e < 0 || px - e > 1 || py + e < 0 || py - e > 1) continue
                    out += px.toFloat(); out += py.toFloat(); out += r.toFloat(); out += fresh.toFloat()
                }
            }
            return out.toFloatArray()
        }

        internal fun starField(n: Int): FloatArray {
            var q = 3L
            fun random(): Double { q = q * 16807 % 2147483647; return q / 2147483647.0 }
            val out = FloatArray(n * 4)
            for (i in 0 until n) {
                val u = random() * 2 - 1
                val a = random() * 6.2832
                val r = sqrt(1 - u * u)
                out[i * 4] = (r * cos(a) * 400).toFloat()
                out[i * 4 + 1] = (u * 400).toFloat()
                out[i * 4 + 2] = (r * sin(a) * 400).toFloat()
                out[i * 4 + 3] = min(1.0, .05 / (random() + .02).pow(.75)).toFloat()
            }
            return out
        }
    }
}
