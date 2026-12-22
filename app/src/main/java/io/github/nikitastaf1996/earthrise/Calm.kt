package io.github.nikitastaf1996.earthrise

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager

/** Battery saver and "remove animations" both ask for a picture that does not move by itself. */
class Calm(private val context: Context, private val onChange: (Boolean) -> Unit) {
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = onChange(now)
    }

    val now: Boolean
        get() = context.getSystemService(PowerManager::class.java).isPowerSaveMode || !ValueAnimator.areAnimatorsEnabled()

    fun start() { context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)) }
    fun stop() = context.unregisterReceiver(receiver)
}
