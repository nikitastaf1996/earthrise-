package io.github.nikitastaf1996.earthrise

import android.annotation.TargetApi
import android.app.WallpaperColors
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Build
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder

class EarthriseWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = SceneEngine()

    private inner class SceneEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener, SceneThread.Listener {
        private val prefs = Settings.prefs(this@EarthriseWallpaper)
        private var settings = Settings.load(prefs)
        private val scene = SceneThread(this@EarthriseWallpaper, settings, framing = false, listener = this)
        private val calm = Calm(this@EarthriseWallpaper) { scene.setCalm(it) }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setTouchEventsEnabled(true)
            setOffsetNotificationsEnabled(false)
            prefs.registerOnSharedPreferenceChangeListener(this)
            calm.start()
        }

        override fun onDestroy() {
            prefs.unregisterOnSharedPreferenceChangeListener(this)
            calm.stop()
            scene.release()
            super.onDestroy()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) =
            scene.surfaceChanged(holder.surface, width, height)

        override fun onSurfaceDestroyed(holder: SurfaceHolder) = scene.surfaceDestroyed()
        override fun onVisibilityChanged(visible: Boolean) = scene.setVisible(visible, calm.now)
        override fun onTouchEvent(event: MotionEvent) = scene.touch(event)

        override fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?) {
            val before = settings
            settings = Settings.load(prefs)
            if (settings == before) return
            scene.apply(settings)
            if (settings.colour != before.colour && Build.VERSION.SDK_INT >= 27) notifyColorsChanged()
        }

        /** Themed icons and the clock take their tint from this: silver for the film, ocean for colour. */
        @TargetApi(27)
        override fun onComputeColors(): WallpaperColors {
            val primary = Color.valueOf(if (settings.colour) 0xFF2F5F9E.toInt() else 0xFF8A8C8E.toInt())
            val black = Color.valueOf(Color.BLACK)
            val dust = Color.valueOf(if (settings.colour) 0xFF8C8478.toInt() else 0xFF5A5B5D.toInt())
            return if (Build.VERSION.SDK_INT >= 31) WallpaperColors(primary, black, dust, WallpaperColors.HINT_SUPPORTS_DARK_THEME)
            else WallpaperColors(primary, black, dust)
        }
    }
}
