package com.siduri.app.ui

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings

/**
 * Puts the phone on vibrate / silent while a prayer is open and in front, and puts back the
 * ringer mode it had. If the user changed the mode meanwhile, theirs is kept.
 * The mode to restore is kept on disk too, so it is put back even if the app was closed by the system.
 */
object QuietMode {
    private const val PREFS = "quiet"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Silent (and on some phones also vibrate) needs "Do Not Disturb" access from Android 7 on. */
    fun needsAccess(c: Context, mode: String): Boolean {
        if (mode == "off" || Build.VERSION.SDK_INT < 24) return false
        val nm = c.getSystemService(NotificationManager::class.java) ?: return false
        return !nm.isNotificationPolicyAccessGranted
    }

    fun accessIntent(): Intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)

    fun enter(c: Context, mode: String) {
        if (mode == "off") return
        val am = c.getSystemService(AudioManager::class.java) ?: return
        val target = if (mode == "silent") AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_VIBRATE
        val p = prefs(c)
        if (!p.contains("orig")) {
            if (am.ringerMode == target) return            // already so: nothing to change or put back
            p.edit().putInt("orig", am.ringerMode).putInt("set", target).apply()
        }
        runCatching { am.ringerMode = target }.onFailure { p.edit().clear().apply() }
    }

    fun leave(c: Context) {
        val p = prefs(c)
        if (!p.contains("orig")) return
        val am = c.getSystemService(AudioManager::class.java)
        if (am != null && am.ringerMode == p.getInt("set", -1)) runCatching { am.ringerMode = p.getInt("orig", AudioManager.RINGER_MODE_NORMAL) }
        p.edit().clear().apply()
    }
}
