package io.github.nikitastaf1996.earthrise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CameraTest {
    private fun camera(framing: Boolean, motion: Motion, home: Pose = Pose.DEFAULT) =
        Camera(framing).apply { jumpTo(Settings(motion = motion, home = home)) }

    private fun Camera.run(seconds: Float, calm: Boolean = false, each: () -> Unit = {}) =
        repeat((seconds * 60).toInt()) { step(1 / 60f, calm); each() }

    private fun Camera.swipe(dx: Float) {
        press(); repeat(10) { drag(dx / 10, 0f, .016f); step(.016f, false) }; release(coast = true)
    }

    @Test fun `still scene comes to rest`() {
        val c = camera(false, Motion.STILL)
        assertTrue(c.atRest(false))
        c.swipe(-300f)
        assertFalse(c.atRest(false))
        c.run(30f)
        assertTrue(c.atRest(false))
        assertEquals(0f, c.angle, 1e-3f)
    }

    @Test fun `drift stays near the chosen view`() {
        val c = camera(false, Motion.DRIFT, Pose(1f, .1f, 1.2f))
        var reach = 0f
        c.run(200f) { reach = maxOf(reach, abs(c.angle - 1f)) }
        assertTrue("$reach", reach in .03f..0.06f)
        assertFalse(c.atRest(false))
    }

    @Test fun `home screen swipe looks around and returns`() {
        val c = camera(false, Motion.DRIFT)
        c.swipe(-300f)
        assertTrue(c.angle > .1f)
        assertEquals(Pose.DEFAULT, c.home)
        c.run(30f)
        assertTrue(abs(c.angle) < .06f)
    }

    @Test fun `dragging in the app chooses the view`() {
        val c = camera(true, Motion.STILL)
        c.swipe(-300f)
        c.run(10f)
        assertFalse(c.choosing)
        assertTrue(c.home.angle > .5f)
        assertEquals(c.home.angle, c.angle, 1e-3f)
        c.apply(Settings(colour = true, motion = Motion.STILL)) // changing film must not undo it
        c.run(5f)
        assertTrue(c.angle > .5f)
        assertEquals(0f, c.film, 0f)
    }

    @Test fun `leaving an orbit does not unwind it`() {
        val c = camera(false, Motion.ORBIT)
        c.run(290f)
        val angle = c.angle
        assertTrue(angle > 5f)
        c.apply(Settings(motion = Motion.STILL))
        c.run(20f)
        assertTrue(c.atRest(false))
        assertEquals(Camera.TURN, c.angle, 1e-3f)
    }

    @Test fun `battery saver stops self-propelled motion`() {
        for (motion in Motion.entries) {
            val c = camera(false, motion)
            c.run(20f, calm = true)
            assertEquals(0f, c.angle, 0f)
            assertTrue(c.atRest(true))
        }
    }
}
