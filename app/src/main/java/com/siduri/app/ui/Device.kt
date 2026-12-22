package com.siduri.app.ui

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import com.siduri.app.data.Prefs

/** What the phone has: a touch screen, a keypad, or both. */
object Device {
    fun touch(ctx: Context): Boolean = ctx.resources.configuration.touchscreen != Configuration.TOUCHSCREEN_NOTOUCH &&
        ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)

    fun keypad(ctx: Context): Boolean = ctx.resources.configuration.let {
        it.keyboard == Configuration.KEYBOARD_12KEY || it.navigation == Configuration.NAVIGATION_DPAD
    }

    /**
     * What the menu of a prayer shows: "sections" (the list at once) or "menu" (sections and auto
     * scroll). Without touch always the sections, because 0 starts the scrolling there. With
     * touch as chosen in the settings; until then the menu, or the sections if there is a keypad.
     */
    fun prayerMenu(ctx: Context, p: Prefs): String = when {
        !touch(ctx) -> "sections"
        p.prayerMenu.isNotEmpty() -> p.prayerMenu
        keypad(ctx) -> "sections"
        else -> "menu"
    }
}
