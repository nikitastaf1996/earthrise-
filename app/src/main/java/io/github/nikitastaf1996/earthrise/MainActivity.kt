package io.github.nikitastaf1996.earthrise

import android.annotation.SuppressLint
import android.app.Activity
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast

/** A viewfinder for the wallpaper: frame the shot, pick the film, set it. */
class MainActivity : Activity(), SurfaceHolder.Callback, SceneThread.Listener {
    private lateinit var scene: SceneThread
    private lateinit var settings: Settings
    private lateinit var controls: View
    private lateinit var reset: View
    private lateinit var note: TextView
    private val calm = Calm(this) { scene.setCalm(it); showNote() }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        settings = Settings.load(Settings.prefs(this))
        scene = SceneThread(this, settings, framing = true, listener = this)

        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        else window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false

        setContentView(R.layout.main)
        controls = findViewById(R.id.controls)
        reset = findViewById(R.id.reset)
        note = findViewById(R.id.note)
        controls.setOnApplyWindowInsetsListener { v, insets -> keepClear(v, insets); insets }

        val view = findViewById<SurfaceView>(R.id.scene)
        view.holder.addCallback(this)
        view.setOnTouchListener { _, event ->
            scene.touch(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (event.eventTime - event.downTime > 120) showControls(false)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> showControls(true)
            }
            true
        }

        findViewById<RadioGroup>(R.id.film).apply {
            check(if (settings.colour) R.id.colour else R.id.black_and_white)
            setOnCheckedChangeListener { _, id -> update(settings.copy(colour = id == R.id.colour)) }
        }
        findViewById<RadioGroup>(R.id.motion).apply {
            check(when (settings.motion) { Motion.DRIFT -> R.id.drift; Motion.ORBIT -> R.id.orbit; Motion.STILL -> R.id.still })
            setOnCheckedChangeListener { _, id ->
                update(settings.copy(motion = when (id) { R.id.orbit -> Motion.ORBIT; R.id.still -> Motion.STILL; else -> Motion.DRIFT }))
                showNote()
            }
        }
        reset.setOnClickListener { scene.goTo(Pose.DEFAULT); onHomeChosen(Pose.DEFAULT) }
        findViewById<Button>(R.id.set).setOnClickListener { setWallpaper() }
        showReset()
    }

    override fun onStart() {
        super.onStart()
        calm.start()
        scene.setVisible(true, calm.now)
        showNote()
    }

    override fun onStop() {
        scene.setVisible(false, calm.now)
        calm.stop()
        super.onStop()
    }

    override fun onDestroy() { scene.release(); super.onDestroy() }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) =
        scene.surfaceChanged(holder.surface, width, height)
    override fun surfaceDestroyed(holder: SurfaceHolder) = scene.surfaceDestroyed()

    override fun onHomeChosen(home: Pose) {
        settings = settings.copy(home = home.copy(angle = home.angle % Camera.TURN))
        settings.save(Settings.prefs(this))
        showReset()
    }

    override fun onFailure(error: Throwable) {
        findViewById<View>(R.id.failure).visibility = View.VISIBLE
        controls.visibility = View.GONE
    }

    private fun update(new: Settings) {
        settings = new
        new.save(Settings.prefs(this))
        scene.apply(new)
    }

    private fun showReset() { reset.visibility = if (settings.home == Pose.DEFAULT) View.INVISIBLE else View.VISIBLE }

    private fun showNote() {
        note.visibility = if (calm.now && settings.motion != Motion.STILL) View.VISIBLE else View.GONE
    }

    private fun showControls(show: Boolean) {
        val alpha = if (show) 1f else 0f
        if (controls.tag != alpha) { controls.tag = alpha; controls.animate().alpha(alpha).setDuration(if (show) 400 else 150) }
    }

    private fun setWallpaper() {
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, EarthriseWallpaper::class.java))
        for (intent in listOf(direct, Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))) {
            try { startActivity(intent); return } catch (_: ActivityNotFoundException) { }
        }
        Toast.makeText(this, R.string.no_picker, Toast.LENGTH_LONG).show()
    }

    @Suppress("DEPRECATION") // the plain getters are all there is before API 30
    private fun keepClear(v: View, insets: WindowInsets) {
        val edge = resources.getDimensionPixelSize(R.dimen.edge)
        if (Build.VERSION.SDK_INT >= 30) {
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(bars.left + edge, v.paddingTop, bars.right + edge, bars.bottom + edge)
        } else {
            v.setPadding(insets.systemWindowInsetLeft + edge, v.paddingTop, insets.systemWindowInsetRight + edge, insets.systemWindowInsetBottom + edge)
        }
    }
}
