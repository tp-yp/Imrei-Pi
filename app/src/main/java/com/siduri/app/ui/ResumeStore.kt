package com.siduri.app.ui

import android.content.Context
import com.siduri.app.prayer.Prayer
import com.siduri.app.prayer.Tehillim
import java.time.LocalDate

/**
 * "המשך מהמקום שעצרת": the last place in each prayer, as a fraction of its length.
 * A daily service (and the day's Tehillim) resumes only on the same day and within 3 hours,
 * since its text changes from day to day; a fixed text resumes any time within 60 days.
 * Reaching the end clears the place, so the next time starts from the top.
 */
object ResumeStore {
    private const val PREFS = "resume"
    private const val DAILY_MS = 3 * 3_600_000L
    private const val FIXED_MS = 60 * 86_400_000L

    private fun daily(p: Prayer) = p.isService || p.id == Tehillim.ID_DAILY

    fun put(context: Context, prayer: Prayer, date: LocalDate, ratio: Double) {
        val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (ratio < 0 || ratio < 0.01) e.remove(prayer.id) else e.putString(prayer.id, "$ratio|${System.currentTimeMillis()}|$date")
        e.apply()
    }

    fun get(context: Context, prayer: Prayer, date: LocalDate, now: Long = System.currentTimeMillis()): Double {
        val v = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(prayer.id, null) ?: return 0.0
        val parts = v.split('|')
        val ratio = parts.getOrNull(0)?.toDoubleOrNull() ?: return 0.0
        val at = parts.getOrNull(1)?.toLongOrNull() ?: return 0.0
        val ok = if (daily(prayer)) parts.getOrNull(2) == date.toString() && now - at < DAILY_MS else now - at < FIXED_MS
        return if (ok) ratio else 0.0
    }
}
