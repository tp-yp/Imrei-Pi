package com.siduri.lite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.GregorianCalendar
import java.util.TimeZone

class DayTest {
    private val jlm = Place.of("jerusalem")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0) =
        GregorianCalendar(TimeZone.getTimeZone("Asia/Jerusalem")).apply { clear(); set(y, m - 1, d, h, min) }.time
    private fun model(y: Int, m: Int, d: Int, h: Int, nusach: String = "edot_mizrach") = DayModel(jlm, at(y, m, d, h), nusach, "fourteenth")

    @Test fun weekdayMorning() {
        val m = model(2026, 12, 16, 8)   // Wednesday
        assertEquals("shacharit", m.current)
        assertEquals(listOf("shacharit", "mincha", "maariv"), m.services())
        assertFalse(m.restDay)
    }

    @Test fun fridayNightMaarivIsHidden() {
        val m = model(2026, 12, 18, 11)  // Friday morning: tonight's maariv is Shabbat's
        assertEquals(listOf("shacharit", "mincha"), m.services())
    }

    @Test fun shabbatShowsNothing() {
        assertTrue(model(2026, 12, 19, 10).restDay)
        assertTrue(model(2026, 12, 19, 10).services().isEmpty())
        assertTrue(model(2026, 12, 18, 20).restDay)  // Friday after sunset
    }

    @Test fun motzaeiShabbat() {
        val m = model(2026, 12, 19, 21)
        assertFalse(m.restDay)
        assertEquals("maariv", m.current)
        assertEquals("maariv", m.services().first())
    }

    @Test fun yomTovAndCholHamoed() {
        assertTrue(model(2027, 4, 22, 10).restDay)    // first day of Pesach 5787
        assertFalse(model(2027, 4, 25, 10).restDay)   // Chol HaMoed (Sunday)
    }

    @Test fun chanukahExtra() {
        assertTrue(model(2026, 12, 7, 10).seasonal().contains("hadlakat_ner_chanukah"))
    }

    @Test fun ymd() {
        assertEquals("2027-01-01", Ymd(2026, 12, 31).plusDays(1).toString())
        assertEquals(java.util.Calendar.SATURDAY, Ymd(2026, 12, 19).dow)
    }
}
