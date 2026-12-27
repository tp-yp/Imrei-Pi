package com.siduri.app

import com.siduri.app.data.AppSettings
import com.siduri.app.prayer.DayModel
import com.siduri.app.prayer.Prayers
import com.siduri.app.prayer.SpecialToday
import com.siduri.app.prayer.orderedPrayers
import com.siduri.app.reminders.Scheduler
import com.siduri.app.zmanim.Place
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.util.Date

class Round10Test {
    private val jlm = Place("ירושלים", 31.778, 35.235, 754.0, "Asia/Jerusalem", true)
    private fun at(s: String) = Date.from(ZonedDateTime.parse(s).toInstant())
    private val s = AppSettings()

    @Test
    fun bundledTextsInHomeList() {
        val day = DayModel.compute(s, at("2026-12-29T10:00+02:00[Asia/Jerusalem]"))
        val ids = orderedPrayers(s, day).map { it.id }
        for (p in Prayers.texts) assertTrue(p.id, p.id in ids)
    }

    @Test
    fun specialToday() {
        val chanukah = SpecialToday.lines(s, DayModel.compute(s, at("2026-12-08T09:00+02:00[Asia/Jerusalem]")))
        assertTrue(chanukah.toString(), "על הניסים" in chanukah && "חצי הלל" !in chanukah && "הלל שלם" in chanukah && "אין תחנון" in chanukah)
        val plain = SpecialToday.lines(s, DayModel.compute(s, at("2026-12-29T09:00+02:00[Asia/Jerusalem]")))
        assertTrue(plain.toString(), "אין תחנון" !in plain && "על הניסים" !in plain)
        println("plain: $plain chanukah: $chanukah")
    }

    @Test
    fun levanaReminder() {
        val now = at("2026-12-27T12:00+02:00[Asia/Jerusalem]")
        val t = Scheduler.nextLevana(jlm, 20 * 60, 3, now)
        assertNotNull(t)
        val d = Date(t!!).toInstant().atZone(jlm.zone)
        println("levana reminder: $d")
        val open = SpecialToday.levanaOpen(jlm, Date(t), 3)
        assertNotNull("reminder inside the window", open)
        assertTrue(d.dayOfWeek != java.time.DayOfWeek.FRIDAY)
        assertTrue("within the last days", open!!.time - t < 4L * 86_400_000)
    }
}
