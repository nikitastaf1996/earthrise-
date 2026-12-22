package io.github.nikitastaf1996.earthrise

import android.content.Context
import android.content.SharedPreferences

/** Where the camera stands: [angle] around the Earth in radians, [lift] above eye height, [zoom]. */
data class Pose(val angle: Float = 0f, val lift: Float = 0f, val zoom: Float = 1f) {
    companion object {
        val DEFAULT = Pose()
        const val MIN_LIFT = -.09f
        const val MAX_LIFT = .34f
        const val MIN_ZOOM = .8f
        const val MAX_ZOOM = 1.9f
    }
}

enum class Motion { DRIFT, ORBIT, STILL }

data class Settings(
    val colour: Boolean = false,
    val motion: Motion = Motion.DRIFT,
    val home: Pose = Pose.DEFAULT,
) {
    fun save(prefs: SharedPreferences) = prefs.edit()
        .putBoolean("colour", colour)
        .putString("motion", motion.name)
        .putFloat("angle", home.angle)
        .putFloat("lift", home.lift)
        .putFloat("zoom", home.zoom)
        .apply()

    companion object {
        fun prefs(context: Context): SharedPreferences =
            context.getSharedPreferences("earthrise", Context.MODE_PRIVATE)

        fun load(prefs: SharedPreferences) = Settings(
            colour = prefs.getBoolean("colour", false),
            motion = Motion.entries.find { it.name == prefs.getString("motion", null) } ?: Motion.DRIFT,
            home = Pose(
                prefs.getFloat("angle", 0f),
                prefs.getFloat("lift", 0f).coerceIn(Pose.MIN_LIFT, Pose.MAX_LIFT),
                prefs.getFloat("zoom", 1f).coerceIn(Pose.MIN_ZOOM, Pose.MAX_ZOOM),
            ),
        )
    }
}
