package com.siduri.app.prayer

import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import com.kosherjava.zmanim.hebrewcalendar.TefilaRules
import com.siduri.app.data.AppSettings
import com.siduri.app.zmanim.Place
import com.siduri.app.zmanim.ZmanimCalc
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** "מה מיוחד היום": the additions and changes for the prayer that is said now. */
object SpecialToday {
    private val rules = TefilaRules()

    fun lines(settings: AppSettings, day: DayModel, now: Date = Date()): List<String> {
        if (day.restDay) return emptyList()
        val cur = day.current
        val date = day.dateFor(Prayers.byId(cur)!!)
        val jc = ZmanimCalc.jewishCalendar(date, day.place.israel)
        val before = ZmanimCalc.jewishCalendar(date.minusDays(30), day.place.israel)
        val edot = settings.nusach == "edot_mizrach"
        val out = mutableListOf<String>()
        if (rules.isYaalehVeyavoRecited(jc)) out += "יעלה ויבוא"
        if (rules.isAlHanissimRecited(jc)) out += "על הניסים"
        if (jc.isAseresYemeiTeshuva) out += "המלך הקדוש, זכרנו לחיים"
        if (cur != "svc:maariv") {
            if (jc.isTaanis && jc.yomTovIndex != JewishCalendar.YOM_KIPPUR) out += "עננו"
            if (cur == "svc:shacharit") {
                if (rules.isHallelShalemRecited(jc)) out += "הלל שלם"
                else if (rules.isHallelRecited(jc)) out += "חצי הלל"
            }
            val tachanun = if (cur == "svc:shacharit") rules.isTachanunRecitedShacharis(jc) else rules.isTachanunRecitedMincha(jc)
            if (!tachanun) out += "אין תחנון"
        }
        // the first 30 days after a seasonal change, when it is easy to slip
        if (rules.isMashivHaruachRecited(jc) && !rules.isMashivHaruachRecited(before)) out += "משיב הרוח ומוריד הגשם"
        if (rules.isMoridHatalRecited(jc) && !rules.isMoridHatalRecited(before) && (day.place.israel || settings.nusach != "ashkenaz")) out += "מוריד הטל"
        if (rules.isVeseinTalUmatarRecited(jc) && !rules.isVeseinTalUmatarRecited(before)) out += if (edot) "ברך עלינו" else "ותן טל ומטר"
        if (rules.isVeseinBerachaRecited(jc) && !rules.isVeseinBerachaRecited(before)) out += if (edot) "ברכנו" else "ותן ברכה"
        levanaOpen(day.place, now, settings.levanaFrom)?.let { sof -> out += "קידוש לבנה עד " + whenText(sof, day.place) }
        return out.distinct()
    }

    /** Which seasonal changes are in their first 30 days on [date]: "mashiv" and "bracha" -> "winter" / "summer". */
    fun season(date: java.time.LocalDate, israel: Boolean): Map<String, String> {
        val jc = ZmanimCalc.jewishCalendar(date, israel)
        val before = ZmanimCalc.jewishCalendar(date.minusDays(30), israel)
        val out = mutableMapOf<String, String>()
        if (rules.isMashivHaruachRecited(jc) && !rules.isMashivHaruachRecited(before)) out["mashiv"] = "winter"
        if (rules.isMoridHatalRecited(jc) && !rules.isMoridHatalRecited(before)) out["mashiv"] = "summer"
        if (rules.isVeseinTalUmatarRecited(jc) && !rules.isVeseinTalUmatarRecited(before)) out["bracha"] = "winter"
        if (rules.isVeseinBerachaRecited(jc) && !rules.isVeseinBerachaRecited(before)) out["bracha"] = "summer"
        return out
    }

    /** The end of the time for קידוש לבנה, if it can be said now (from 3 or 7 days after the molad). */
    fun levanaOpen(place: Place, now: Date, from: Int): Date? {
        val today = com.siduri.app.zmanim.todayAt(place, now)
        for (d in listOf(today, today.minusDays(15))) {
            val (start, sof) = levanaWindow(d, place.israel, from) ?: continue
            if (now.after(start) && now.before(sof)) return sof
        }
        return null
    }

    fun levanaWindow(date: java.time.LocalDate, israel: Boolean, from: Int): Pair<Date, Date>? {
        val jc = ZmanimCalc.jewishCalendar(date, israel)
        val start = (if (from == 7) jc.tchilasZmanKidushLevana7Days else jc.tchilasZmanKidushLevana3Days) ?: return null
        val sof = jc.sofZmanKidushLevana15Days ?: return null
        return start to sof
    }

    private val DAYS = listOf("א'", "ב'", "ג'", "ד'", "ה'", "ו'", "שבת")
    fun whenText(t: Date, place: Place): String {
        val tz = TimeZone.getTimeZone(place.tz)
        val cal = java.util.Calendar.getInstance(tz).apply { time = t }
        val dow = cal.get(java.util.Calendar.DAY_OF_WEEK) - 1
        val hhmm = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }.format(t)
        return (if (dow == 6) "שבת" else "יום " + DAYS[dow]) + " " + hhmm
    }
}
