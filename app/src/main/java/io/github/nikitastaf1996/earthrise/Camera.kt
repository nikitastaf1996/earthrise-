package io.github.nikitastaf1996.earthrise

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.round
import kotlin.math.sin

/**
 * Moves the camera: follows the finger, coasts, then does whatever [Motion] asks for.
 *
 * In the app ([framing] = true) a drag chooses the view the wallpaper will use. On the home screen
 * a swipe only looks around, and the camera settles back to the chosen view afterwards.
 */
class Camera(private val framing: Boolean) {
    var angle = 0f; private set
    var lift = 0f; private set
    var zoom = 1f; private set
    var film = 1f; private set
    var home = Pose.DEFAULT; private set

    var motion = Motion.DRIFT
    private var targetAngle = 0f
    private var targetLift = 0f
    private var targetZoom = 1f
    private var targetFilm = 1f
    private var velocity = 0f
    private var held = false
    private var idle = 0f
    private var phase = 0f

    fun jumpTo(settings: Settings) {
        apply(settings)
        goTo(settings.home)
        angle = home.angle; lift = home.lift; zoom = home.zoom; film = targetFilm
    }

    /** Takes new settings and eases towards them. */
    fun apply(settings: Settings) {
        targetFilm = if (settings.colour) 0f else 1f
        if (motion != settings.motion) {
            motion = settings.motion
            home = nearest(home)   // an orbit may have gone round since
            phase = 0f
        }
        if (!framing && nearest(settings.home) != home) goTo(settings.home)
    }

    fun goTo(pose: Pose) {
        home = nearest(pose)
        targetAngle = home.angle; targetLift = home.lift; targetZoom = home.zoom
        velocity = 0f; phase = 0f; idle = 0f
    }

    /** The same view, counted in whichever turn is the short way round from here. */
    private fun nearest(pose: Pose) = pose.copy(angle = pose.angle + round((angle - pose.angle) / TURN) * TURN)

    fun press() { held = true; velocity = 0f; idle = 0f }

    /** [dx], [dy] in dp. */
    fun drag(dx: Float, dy: Float, seconds: Float) {
        val turn = -dx * RADIANS_PER_DP * if (framing) 1f else .5f
        targetAngle += turn
        velocity = (velocity * .6f + turn / maxOf(.008f, seconds) * .4f).coerceIn(-.7f, .7f)
        if (framing) targetLift = (targetLift + dy * .0016f).coerceIn(Pose.MIN_LIFT, Pose.MAX_LIFT)
        idle = 0f
        rebase()
    }

    fun pinch(factor: Float) {
        if (!framing) return
        targetZoom = (targetZoom * factor).coerceIn(Pose.MIN_ZOOM, Pose.MAX_ZOOM)
        velocity = 0f; idle = 0f
        rebase()
    }

    fun release(coast: Boolean) { held = false; idle = 0f; if (!coast) velocity = 0f }

    private fun rebase() {
        phase = 0f
        if (framing) home = Pose(targetAngle, targetLift, targetZoom)
    }

    /** Advances by [dt] seconds. [calm] suppresses self-propelled movement. */
    fun step(dt: Float, calm: Boolean) {
        if (!held) {
            idle += dt
            if (velocity != 0f) {
                targetAngle += velocity * dt
                velocity *= exp(-dt * 2.6f)
                if (abs(velocity) < .002f) velocity = 0f
                rebase()
            }
            val ramp = ((idle - 2.5f) / 3f).coerceIn(0f, 1f)
            val mode = if (calm) Motion.STILL else motion
            when (mode) {
                Motion.ORBIT -> {
                    targetAngle += ORBIT_SPEED * dt * ramp
                    // Stay near zero so float precision does not wear away over days.
                    if (targetAngle > 2 * TURN) { targetAngle -= TURN; angle -= TURN }
                }
                Motion.DRIFT -> {
                    phase = (phase + dt * ramp * DRIFT_SPEED / DRIFT_REACH) % TURN
                    settle(home.angle + DRIFT_REACH * sin(phase), dt * ramp)
                }
                Motion.STILL -> settle(home.angle, dt * ramp)
            }
        }
        val e = 1f - exp(-dt * 7f)
        angle += (targetAngle - angle) * e
        lift += (targetLift - lift) * e
        zoom += (targetZoom - zoom) * e
        film += (targetFilm - film) * (1f - exp(-dt * 3f))
        if (abs(targetFilm - film) < .002f) film = targetFilm
    }

    private fun settle(goal: Float, dt: Float) {
        targetAngle += (goal - targetAngle) * (1f - exp(-dt * .9f))
    }

    /** True once nothing on screen would change if we stopped drawing. */
    fun atRest(calm: Boolean): Boolean = !choosing && film == targetFilm &&
        (calm || motion == Motion.STILL) && abs(targetAngle - home.angle) < REST && abs(targetAngle - angle) < REST &&
        abs(targetLift - lift) < REST && abs(targetZoom - zoom) < REST

    /** True while the finger, or the throw it gave, is still choosing a view. */
    val choosing: Boolean get() = held || velocity != 0f

    /** Fast movement gets the full frame rate; a slow drift does not need it. */
    val lively: Boolean
        get() = choosing || motion == Motion.ORBIT || abs(targetAngle - angle) > .004f ||
            abs(targetLift - lift) > .002f || abs(targetZoom - zoom) > .004f

    companion object {
        const val TURN = (2 * PI).toFloat()
        private const val RADIANS_PER_DP = 1.5f / 700f
        private const val ORBIT_SPEED = .02f      // a full lap in about five minutes
        private const val DRIFT_SPEED = .004f     // calm enough to sit behind icons
        private const val DRIFT_REACH = .05f
        private const val REST = 2e-4f
    }
}
