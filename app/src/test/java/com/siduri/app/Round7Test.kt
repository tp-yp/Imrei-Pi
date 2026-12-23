package com.siduri.app

import com.siduri.app.data.AutoRule
import com.siduri.app.data.Reminder
import com.siduri.app.reminders.Scheduler
import com.siduri.app.zmanim.Place
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Date

class Round7Test {
    private val jlm = Place("ירושלים", 31.778, 35.235, 754.0, "Asia/Jerusalem", true)
    private fun at(s: String) = Date.from(ZonedDateTime.parse(s).toInstant())

    @Test
    fun omerReminderSkipsShabbatEve() {
        // 15 Nisan 5787 = Thu 2027-04-22; the first count is that evening
        val (t1, d1) = Scheduler.nextOmer(jlm, 21 * 60, at("2027-04-22T12:00+03:00[Asia/Jerusalem]"))!!
        assertEquals(1, d1)
        assertEquals(LocalDate.parse("2027-04-22"), Date(t1).toInstant().atZone(jlm.zone).toLocalDate())
        // Friday evening is Shabbat: the next one is not on 2027-04-23
        val (t2, _) = Scheduler.nextOmer(jlm, 21 * 60, at("2027-04-23T08:00+03:00[Asia/Jerusalem]"))!!
        assertNotEquals(LocalDate.parse("2027-04-23"), Date(t2).toInstant().atZone(jlm.zone).toLocalDate())
        // outside the Omer season there is nothing until it comes
        assertNull(Scheduler.nextOmer(jlm, 21 * 60, at("2027-08-01T12:00+03:00[Asia/Jerusalem]")))
    }

    @Test
    fun hourlyRuleWinsOverAnyTime() {
        val always = AutoRule("a", "svc:shacharit", (1..7).toSet(), 0, 0, anyTime = true, section = "הודו")
        val morning = AutoRule("b", "svc:shacharit", (1..7).toSet(), 6 * 60, 9 * 60, section = "ברוך שאמר")
        val rules = listOf(always, morning)
        assertEquals("b", AutoRule.forPrayer(rules, "svc:shacharit", 2, 7 * 60)?.id)
        assertEquals("a", AutoRule.forPrayer(rules, "svc:shacharit", 2, 12 * 60)?.id)
        assertNull(AutoRule.forPrayer(rules, "svc:mincha", 2, 12 * 60))
        // a rule without hours never opens a prayer by itself
        assertEquals(false, always.matches(2, 7 * 60))
        val back = AutoRule.fromJson(JSONObject(always.copy(brightness = 30).toJson().toString()))
        assertEquals(true, back.anyTime); assertEquals(30, back.brightness)
    }

    @Test
    fun reminderDaysRoundTrip() {
        val r = Reminder("r", "SUNSET", 10, true, setOf(1, 3))
        assertEquals(setOf(1, 3), Reminder.fromJson(JSONObject(r.toJson().toString())).days)
        assertEquals(Reminder.ALL_DAYS, Reminder.fromJson(JSONObject("""{"id":"x","zman":"SUNSET"}""")).days)
        assertNotNull(r)
    }

    @Test
    fun omerTextsFromEngine() {
        val f = java.io.File("build/engine/siddur/data/chunks/omer.js")
        if (!f.exists()) return
        val days = com.siduri.app.reminders.Omer.parse(f.readText())!!
        assertEquals(49, days.length())
        val plain = { k: String -> days.getJSONObject(32).getString(k).replace(Regex("[\u0591-\u05C7]"), "") }
        assert(plain("text_ashkenaz").endsWith("בעמר:")) { plain("text_ashkenaz") }
        assert(plain("text_sfard").endsWith("לעמר:")) { plain("text_sfard") }
    }
}
