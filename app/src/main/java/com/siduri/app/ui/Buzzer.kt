package com.siduri.app.ui

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** The repeating vibration of שמירת ערנות. */
class Buzzer(context: Context) {
    private val vib: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
    private var on = false
    private val pattern = longArrayOf(0, 600, 300)

    fun start() {
        val v = vib ?: return
        on = true
        runCatching {
            // as an alarm: also when touch vibration is off in the phone's settings
            if (Build.VERSION.SDK_INT >= 33) v.vibrate(VibrationEffect.createWaveform(pattern, 0), VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            else if (Build.VERSION.SDK_INT >= 26) @Suppress("DEPRECATION") v.vibrate(VibrationEffect.createWaveform(pattern, 0),
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build())
            else @Suppress("DEPRECATION") v.vibrate(pattern, 0)
        }
    }

    fun stop() {
        if (on) runCatching { vib?.cancel() }
        on = false
    }
}
